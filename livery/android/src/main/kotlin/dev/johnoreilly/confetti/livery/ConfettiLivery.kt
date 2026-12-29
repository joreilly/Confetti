package dev.johnoreilly.confetti.livery

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ee.schimke.livery.protocol.PlayerCapabilities
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.livery.LiveryAnalyticsEvent
import dev.johnoreilly.confetti.ui.livery.LiveryEvents
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.livery.client.AnalyticsSink
import ee.schimke.livery.compose.CardFailurePolicy
import ee.schimke.livery.client.AndroidBundled
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.FileBlobStore
import ee.schimke.livery.client.FileKeyValueStore
import ee.schimke.livery.client.ImageResolver
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import ee.schimke.livery.client.JavaCrypto
import ee.schimke.livery.client.KtorFetcher
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.PlacementServer
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.client.TrustedKey
import ee.schimke.livery.client.liveryDefaults
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * What the agenda, session and speaker screens draw with in the app: per conference,
 * the arm of the sdui experiment Firebase assigned (see [FirebaseSduiArms]). The Livery side,
 * repositories, bundled catalogs, refreshes and all, is built only when the first conference in
 * the livery arm draws, so a user whose conferences are all native never loads it.
 */
fun confettiComponents(
    context: Context,
    okHttp: OkHttpClient,
    analytics: AnalyticsLogger,
    /** Where each series' catalog is served (`<url>/<series>/manifest.json`); empty: bundled only. */
    templatesUrl: String = "",
    arms: SduiArms = FirebaseSduiArms(),
    /**
     * Where a pull request's catalog for a series is served, with `{pr}` and `{series}` (see
     * [pullRequestCatalogUrl]); empty: no pull request previews.
     */
    pullRequestTemplatesUrl: String = "",
    publishedStyling: (() -> LiveryStyling)? = null,
    /** How a conference's server is asked for an optional place's card: see [LiveryStyling]. */
    placementServer: (conference: String) -> PlacementServer = { PlacementServer { null } },
): SduiComponents {
    val tracking = SduiTracking(analytics)
    return SduiComponents(
        arms = DevOptionArms(arms),
        native = TrackedNativeComponents(tracking, SduiExperiment.NATIVE),
        livery = {
            val httpClient by lazy { liveryHttpClient(okHttp) }
            val published = LiveryComponents(
                styling = publishedStyling?.invoke() ?: confettiLiveryStyling(context, httpClient, analytics, templatesUrl, placementServer = placementServer),
                native = TrackedNativeComponents(tracking, SduiExperiment.LIVERY),
            )
            if (pullRequestTemplatesUrl.isEmpty()) published
            else PreviewSwitchingComponents(published, forPullRequest = { pr ->
                LiveryComponents(
                    styling = confettiLiveryStyling(
                        context, httpClient, analytics,
                        sourceUrl = { series -> pullRequestCatalogUrl(pullRequestTemplatesUrl, pr, series) },
                        refresh = true,
                        // A pull request's catalogs are built by the review workflow, unsigned.
                        trust = TrustPolicy.AllowUnsigned,
                        // Throwaway: in the cache, apart from the published catalogs' stores.
                        storeDir = { series -> File(context.applicationContext.cacheDir, "livery-pr/$pr/$series") },
                        placementServer = placementServer,
                    ),
                    native = TrackedNativeComponents(tracking, SduiExperiment.LIVERY),
                )
            })
        },
        fellBack = TrackedNativeComponents(tracking, SduiExperiment.LIVERY, fellBack = true),
    )
}

/**
 * The arm from Firebase Remote Config's `livery_enabled`, the same for every conference: `true`
 * draws [SduiExperiment.LIVERY], anything else [SduiExperiment.NATIVE], where Livery is never
 * built (no repository, no bundled catalog, no player). What a conference looks like under Livery
 * is the server templates' business: change or remove a series' designs there. To measure it, run
 * a Firebase A/B Testing experiment on `livery_enabled`; every slot's events carry `exp_sdui`.
 *
 * With no value (no fetch has activated yet, an unreadable value, or no Firebase) it is
 * [enabledByDefault]: the apps pass `true`, so they draw Livery from the first launch, before
 * any fetch. Setting `livery_enabled` to `false` is the kill switch, from the next launch.
 *
 * Read once per process and kept, so a background fetch never swaps the UI under the user; the
 * next launch draws what it activated (Remote Config activates a fetch on the next read, and the
 * app fetches at every launch).
 */
class FirebaseSduiArms(
    private val forced: String? = null,
    private val config: RemoteValues = FirebaseRemoteValues,
    /** Whether Livery draws while Remote Config has no `livery_enabled` value. */
    private val enabledByDefault: Boolean = true,
) : SduiArms {
    /** Read once: a switch that flips mid-session applies from the next launch. */
    private val enabled: Boolean by lazy { config[KILL_SWITCH]?.toBooleanStrictOrNull() ?: enabledByDefault }

    /**
     * Whether Livery draws in this process: the switch, or a forced arm. Also what decides
     * surfaces that aren't per conference, such as which of a watch's widgets the picker offers.
     */
    val liveryEnabled: Boolean get() = forced?.let { it == SduiExperiment.LIVERY } ?: enabled

    override fun arm(series: String): String =
        if (liveryEnabled) SduiExperiment.LIVERY else SduiExperiment.NATIVE

    /** Where the switches come from: Firebase Remote Config in the app, a map in tests. */
    fun interface RemoteValues {
        /** The value of [key], or null when it has none. */
        operator fun get(key: String): String?
    }

    /**
     * Firebase Remote Config, with the shaders' default (not [KILL_SWITCH]'s, which is the app's
     * [enabledByDefault]), fetched and activated on first use.
     */
    object FirebaseRemoteValues : RemoteValues {
        private val remoteConfig by lazy {
            runCatching {
                Firebase.remoteConfig.apply {
                    setDefaultsAsync(mapOf(SHADERS_SWITCH to "true"))
                    fetchAndActivate()
                }
            }.getOrNull()
        }

        override fun get(key: String): String? =
            runCatching { remoteConfig?.getString(key) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    companion object {
        /** Remote Config's switch for Livery: `true` draws it, `false` turns it off everywhere. */
        const val KILL_SWITCH = "livery_enabled"

        /** Remote Config's switch for AGSL shaders: `false` serves every design's shader-free template. */
        const val SHADERS_SWITCH = "livery_shaders"
    }
}

/**
 * Whether Livery may draw templates with an AGSL shader here (the KotlinConf header experiment's
 * `shader` arm): Android 13+, the first with RuntimeShader, unless Remote Config's
 * [FirebaseSduiArms.SHADERS_SWITCH] is `false`. Otherwise the player says it has no shaders and
 * Livery serves the design's fallback template, so a shader that misbehaves on some devices can be
 * turned off without turning Livery off. Read once, when the styling is built.
 */
fun shadersSupported(
    sdkInt: Int = Build.VERSION.SDK_INT,
    config: FirebaseSduiArms.RemoteValues = FirebaseSduiArms.FirebaseRemoteValues,
): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU &&
    config[FirebaseSduiArms.SHADERS_SWITCH]?.toBooleanStrictOrNull() != false

/**
 * Livery's Ktor client on the app's own [OkHttpClient] (its connection pool, cache, interceptors
 * and any proxy or pinning the app sets), with Livery's settings: no automatic redirects, since
 * Livery checks each hop itself, and its timeouts.
 */
fun liveryHttpClient(okHttp: OkHttpClient): HttpClient = HttpClient(OkHttp) {
    engine { preconfigured = okHttp }
    liveryDefaults()
}

/**
 * Livery on Android: one catalog per conference series, each
 *
 * - bundled into the APK's assets at `livery/<series>/` by the build (see build.gradle.kts), so it
 *   draws offline and on first launch;
 * - refreshed from `<templatesUrl>/<series>/` when the app gives one. Anything downloaded has a
 *   higher serial than the bundled copy and wins.
 *
 * What a download must be signed with is [trust]: in release, the Livery templates workflow's key
 * (see [templatesTrust]); debug builds also take unsigned channels.
 */
fun confettiLiveryStyling(
    context: Context,
    httpClient: HttpClient,
    analytics: AnalyticsLogger = AnalyticsLogger.None,
    templatesUrl: String = "",
    /** Where each series' catalog is served: by default `<templatesUrl>/<series>/`. */
    sourceUrl: (series: String) -> String = { "${templatesUrl.trimEnd('/')}/$it/" },
    clock: Clock = Clock { System.currentTimeMillis() },
    refresh: Boolean = templatesUrl.isNotEmpty(),
    /** Which downloaded manifests to accept; nothing downloads without a [templatesUrl]. */
    trust: TrustPolicy = if (templatesUrl.isNotEmpty()) templatesTrust() else TrustPolicy.Signed(emptyList()),
    shaders: Boolean = shadersSupported(),
    /**
     * Other players the app draws these catalogs in beside its own screens (a watch's widgets), so
     * a refreshed catalog downloads their templates too.
     */
    extraTargets: List<PlayerCapabilities> = emptyList(),
    /**
     * The app's own images, by the key after `app:` in an image value, at the size the document
     * draws them (a watch's speaker photos, small enough for a widget). Null for a key it hasn't.
     */
    appImages: suspend (key: String, widthPx: Int, heightPx: Int) -> ByteString? = { _, _, _ -> null },
    /** Where a series' downloaded catalog is kept (its manifest, and `blobs/`); null: the app's own stores. */
    storeDir: ((series: String) -> File)? = null,
    /** What a card does when its player can't draw it: see [cardFailurePolicy]. */
    failurePolicy: CardFailurePolicy = cardFailurePolicy(),
    /** How a conference's server is asked for an optional place's card: see [LiveryStyling]. */
    placementServer: (conference: String) -> PlacementServer = { PlacementServer { null } },
): LiveryStyling {
    val capabilities = LiveryStyling.inApp(shaders)
    val app = context.applicationContext
    // Each wrapped for the developer option that slows Livery's I/O (ConfettiLiveryDevOptions); off, they only pass through.
    val fetcher = DevDelayedFetcher(KtorFetcher(httpClient))
    // A catalog per series this build bundles (catalogs/<series>, built into :livery's assets),
    // the base one included: a series without one draws the base catalog's designs.
    val catalogs = (ConferenceSeries.ALL + ConferenceSeries.BASE)
        .filter { AndroidBundled.fromAssets(app, "livery/$it") != null }
        .associateWith { series ->
        TemplateRepository(
            source = StaticSource(sourceUrl(series), id = "confetti-$series"),
            fetcher = fetcher,
            crypto = JavaCrypto,
            trust = trust,
            // Separate stores per catalog: one conference's cache never evicts another's.
            blobs = DevDelayedBlobStore(FileBlobStore(storeDir?.let { File(it(series), "blobs") } ?: File(app.cacheDir, "livery/$series/blobs"))),
            kv = FileKeyValueStore(storeDir?.let { it(series) } ?: File(app.filesDir, "livery/$series")),
            clock = clock,
            targets = listOf(capabilities) + extraTargets,
            bundled = AndroidBundled.fromAssets(app, "livery/$series")?.devDelayed(),
            // A template the crash guard kept off after it took the app down draws again once the
            // app updates (a fix may be in it), as well as when the catalog changes it.
            appVersion = appVersion(app).toString(),
        )
    }
    return LiveryStyling(
        catalogs = catalogs,
        clock = clock,
        platform = "android",
        locale = Locale.getDefault().toLanguageTag(),
        appVersion = appVersion(app),
        bucketingId = bucketingId(app),
        deviceFacts = mapOf(ConferenceSeries.FORM_FACT to formFactor(app)),
        events = LiveryEvents.analytics(AnalyticsSink { name, params -> analytics.logEvent(LiveryAnalyticsEvent(name, params)) }),
        // Speaker photos come from the conference data's own hosts (sessionize.com redirects to
        // cdn.sessionize.com; subdomains match). A catalog image proxy would replace this list.
        images = { repository ->
            ImageResolver(
                repository, fetcher, JavaCrypto,
                directHosts = setOf("sessionize.com", "storage.googleapis.com", "githubusercontent.com"),
                // The app's own images, and Now & Next's clear stand-in for a session with no photo.
                app = { key, w, h ->
                    if ("app:$key" == NowNextContract.NO_PHOTO) ClearPixel
                    else { ConfettiLiveryDevOptions.beforeBackgroundWork(); appImages(key, w, h) }
                },
            )
        },
        refresh = refresh,
        capabilities = capabilities,
        failurePolicy = failurePolicy,
        placementServer = placementServer,
        stores = { series -> FileKeyValueStore(File(storeDir?.invoke(series) ?: File(app.filesDir, "livery/$series"), "slots")) },
    ).also { releaseWarmGuardsInBackground(it) }
}

/**
 * Drops [styling]'s crash-guard markers written ahead of a card that hasn't drawn
 * ([LiveryStyling.releaseWarmGuards]) whenever the app leaves the foreground: a process ended
 * there, swiped away just after a session's header was readied, then blocks no design that never
 * drew. Where there's no process lifecycle (a unit test without one), nothing.
 */
private fun releaseWarmGuardsInBackground(styling: LiveryStyling) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val observer = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            scope.launch { styling.releaseWarmGuards() }
        }
    }
    // Lifecycle observers are added on the main thread; the styling may be built off it (Koin).
    Handler(Looper.getMainLooper()).post {
        runCatching { ProcessLifecycleOwner.get().lifecycle.addObserver(observer) }
    }
}

/**
 * What a card does when its player reports it can't draw its document (past its operation budget,
 * a value it can't use). Release: [CardFailurePolicy.Fallback], so the slot draws Confetti's own
 * composable rather than crashing the app; debug: [CardFailurePolicy.Warning], so a broken design
 * shows itself to whoever tests it. Either way Livery reports one `livery_error` per template.
 */
fun cardFailurePolicy(debug: Boolean = BuildConfig.DEBUG): CardFailurePolicy =
    if (debug) CardFailurePolicy.Warning() else CardFailurePolicy.Fallback

/**
 * What this build accepts from the templates channel. Release: only manifests signed by the
 * Livery templates workflow's key (`livery/android/signing/<key id>.pub`, whose private half is the
 * repository's LIVERY_SIGNING_KEY secret); with no key in the build, nothing, and release then has
 * no templates URL either. Debug: anything over https from its channel, signed or not.
 */
fun templatesTrust(
    signed: Boolean = BuildConfig.TEMPLATES_SIGNED,
    keyId: String = BuildConfig.TEMPLATES_KEY_ID,
    publicKey: String = BuildConfig.TEMPLATES_PUBLIC_KEY,
): TrustPolicy = if (!signed) TrustPolicy.AllowUnsigned else TrustPolicy.Signed(
    listOfNotNull(publicKey.decodeBase64()?.takeIf { it.size > 0 }?.let { TrustedKey(keyId, it) }),
)

/** A 1×1 transparent PNG. */
private val ClearPixel = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII=".decodeBase64()!!

@Suppress("DEPRECATION")
private fun appVersion(context: Context): Long =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }.getOrDefault(0L)

/** A random id for sticky rollouts, scoped to this install: never the account. */
private fun bucketingId(context: Context): String {
    val file = File(context.filesDir, "livery/bucketing-id")
    return file.takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().also { file.parentFile?.mkdirs(); file.writeText(it) }
}

/**
 * The device's form factor, as Livery's `form` fact ([ConferenceSeries.FORM_FACT]): what a design's
 * audience can target. A tablet is a screen at least 600dp on its shortest side, as Android's own
 * resources split them.
 */
fun formFactor(context: Context): String {
    val pm = context.packageManager
    return when {
        pm.hasSystemFeature(PackageManager.FEATURE_WATCH) -> ConferenceSeries.WATCH
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) -> ConferenceSeries.TV
        pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) -> ConferenceSeries.CAR
        context.resources.configuration.smallestScreenWidthDp >= 600 -> ConferenceSeries.TABLET
        else -> ConferenceSeries.PHONE
    }
}
