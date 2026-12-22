package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.BlobStore
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.RedirectingFetcher
import ee.schimke.livery.client.TemplateRepository
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import okio.ByteString

/**
 * Development only: slows Livery's background I/O so that a frame waiting on it can be seen. With a delay set, each
 * read Confetti hands Livery waits that long first: a template or asset from the cache or the bundled catalog, a network
 * fetch, and an app image. Nothing on the main thread or during composition waits, so a design drawn from memory still
 * appears on its first frame; what visibly flashes is a path that waited.
 *
 * Set from the app's developer options ("Slow Livery loading"). Livery's own `LiveryDevOptions.backgroundDelay`
 * replaces this once Confetti is on a Livery release that has it; that also delays preparing a document for the
 * screen, which happens inside Livery and is not delayed here.
 */
object ConfettiLiveryDevOptions {
    /** What the developer option sets: long enough to see, short enough to use the app. */
    val SLOW: Duration = 750.milliseconds

    @Volatile
    var backgroundDelay: Duration = Duration.ZERO

    /**
     * The developer setting over Remote Config's `livery_enabled`: `true` draws Livery for every
     * conference, `false` Confetti's own components, null what Remote Config says. Snapshot state,
     * so open screens switch at once (see [DevOptionArms]).
     */
    var armOverride: Boolean? by mutableStateOf(null)

    /**
     * A pull request whose catalogs Livery draws instead of the published ones (see
     * [PreviewSwitchingComponents]); null for the published ones. The app sets it for an hour at a
     * time and clears it when the hour is up. A preview also draws Livery whatever the arm.
     */
    var previewPullRequest: Int? by mutableStateOf(null)

    /**
     * Forces a seasonal variant/theme on regardless of the calendar (e.g. `"halloween"`,
     * `"winter"`), or null to follow the catalog's season schedules.
     */
    var forcedSeason: String? by mutableStateOf(null)

    internal suspend fun beforeBackgroundWork() {
        val wait = backgroundDelay
        if (wait > Duration.ZERO) delay(wait)
    }
}

/** [inner], waiting [ConfettiLiveryDevOptions.backgroundDelay] before each fetch. */
internal class DevDelayedFetcher(private val inner: RedirectingFetcher) : RedirectingFetcher {
    override suspend fun get(url: String, etag: String?): FetchResult {
        ConfettiLiveryDevOptions.beforeBackgroundWork()
        return inner.get(url, etag)
    }

    override suspend fun get(url: String, etag: String?, maxBytes: Long, allowRedirect: (to: String) -> Boolean): FetchResult {
        ConfettiLiveryDevOptions.beforeBackgroundWork()
        return inner.get(url, etag, maxBytes, allowRedirect)
    }
}

/** [inner], waiting before each read; writes and listing are bookkeeping and never wait. */
internal class DevDelayedBlobStore(private val inner: BlobStore) : BlobStore by inner {
    override suspend fun get(sha256: String): ByteString? {
        ConfettiLiveryDevOptions.beforeBackgroundWork()
        return inner.get(sha256)
    }
}

/** This bundled catalog, waiting before each template or asset it reads; its manifest is read as before. */
internal fun TemplateRepository.Bundled.devDelayed(): TemplateRepository.Bundled {
    val bundled = this
    return TemplateRepository.Bundled({ bundled.manifest }) { sha256 ->
        ConfettiLiveryDevOptions.beforeBackgroundWork()
        bundled.read(sha256)
    }
}

/**
 * [inner], under the developer settings: Livery while a pull request is previewed or the override
 * is on, Confetti's own while it is off, otherwise [inner] (Remote Config).
 */
class DevOptionArms(private val inner: SduiArms) : SduiArms {
    override fun arm(series: String): String? = when {
        ConfettiLiveryDevOptions.previewPullRequest != null -> SduiExperiment.LIVERY
        ConfettiLiveryDevOptions.armOverride == true -> SduiExperiment.LIVERY
        ConfettiLiveryDevOptions.armOverride == false -> SduiExperiment.NATIVE
        else -> inner.arm(series)
    }
}
