import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ScheduleCard
import dev.johnoreilly.confetti.livery.ScheduleCardContract
import dev.johnoreilly.confetti.livery.ScheduleSpeaker
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import ee.schimke.livery.client.ActionRouter
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.EventSink
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.KtorFetcher
import ee.schimke.livery.client.ManifestVerifier
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.MemoryKeyValueStore
import ee.schimke.livery.client.RedirectingFetcher
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.client.TrustedKey
import ee.schimke.livery.client.Verification
import ee.schimke.livery.client.WebCrypto
import ee.schimke.livery.client.resolveUrl
import ee.schimke.livery.compose.CardFailurePolicy
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.compose.LiveryResources
import ee.schimke.livery.compose.LiverySlot
import ee.schimke.livery.compose.material3.toLiveryTheme
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.ManifestSignature
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.time.Clock as SystemClock

/**
 * What the web app draws with: Confetti's own components, the assistant's cards
 * ([A2uiChatComponents]), and the schedule grid's sessions in the conference's Livery design
 * (`confetti/schedule-card@1`), played inside the app's canvas by the same Compose player the
 * Android app uses. The grid itself (rooms, times, scrolling) stays Confetti's.
 */
class WebComponents : A2uiChatComponents() {
    private val catalogs = mutableMapOf<String, WebCatalog>()

    private fun catalog(conference: String): WebCatalog {
        val series = ConferenceSeries.of(conference) ?: ConferenceSeries.BASE
        return catalogs.getOrPut(series) { WebCatalog(series) }
    }

    @Composable
    override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) {
        val catalog = remember(card.conference) { catalog(card.conference) }
        val opened by produceState<Opened?>(catalog.openedNow, catalog) { value = Opened(catalog.open()) }
        Box(modifier) {
            val state = opened
            when {
                state == null -> Late { NativeCard(card) }
                state.slots == null -> NativeCard(card)
                else -> ScheduleSlot(state.slots, card) { NativeCard(card) }
            }
        }
    }

    @Composable
    private fun NativeCard(card: ScheduleCardModel) = super.ScheduleCard(card, Modifier.fillMaxSize())
}

/** [content] after [LATE_MS]: the design usually comes sooner, and then no card changes its looks on screen. */
@Composable
private fun Late(content: @Composable () -> Unit) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(LATE_MS); late = true }
    if (late) content()
}

private const val LATE_MS = 1_000L

@Composable
private fun ScheduleSlot(slots: WebSlots, card: ScheduleCardModel, native: @Composable () -> Unit) {
    val current by rememberUpdatedState(card)
    val host = remember(slots) {
        slots.host(
            open = { current.sessionSelected(current.session.id) },
            openSpeaker = { id -> current.speakerSelected(id) },
        )
    }
    val json = remember(card.session, card.isBookmarked, card.trackColor) { card.toScheduleCard().toJson() }
    val scheme = MaterialTheme.colorScheme
    val colors = remember(slots, scheme) { slots.colors(dark = scheme.surface.luminance() < 0.5f) ?: scheme.toLiveryTheme() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The design has a template per height: a talk's, a short talk's and a lightning talk's.
        val size = card.rememberSettledSize(DpSize(maxWidth, maxHeight))
        val query = remember(slots, card.conference, size) {
            slots.query(card.conference, size.width.value.toInt(), size.height.value.toInt())
        }
        LiverySlot(
            key = Triple(json, colors, query),
            host = host,
            modifier = Modifier.fillMaxSize(),
            slotId = ScheduleCardContract.ref,
            identity = card.session.id,
            planNow = { slots.planner.forAppDataNow(query, json, colors) },
            fallback = { reason -> if (reason == null) Late(native) else native() },
        ) { slots.planner.forAppData(query, json, colors) }
    }
}

private fun ScheduleCardModel.toScheduleCard() = ScheduleCard(
    title = session.title,
    speakers = session.speakers.map { it.sessionSpeakerDetails }.map { ScheduleSpeaker(it.id, it.name, it.avatarUrl()) },
    bookmarked = isBookmarked,
    trackArgb = trackColor?.toArgb(),
)

/** A catalog that has been asked for: [slots] is null where it can't be had (offline, an older browser). */
private class Opened(val slots: WebSlots?)

/** One series' published catalog, opened once for the page's life. */
private class WebCatalog(private val series: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var opening: Deferred<WebSlots?>? = null

    /** What [open] found, once it has. */
    var openedNow: Opened? = null
        private set

    suspend fun open(): WebSlots? = (opening ?: scope.async {
        val slots = try {
            openCatalog(series)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("Confetti: the $series designs can't be read, so the app draws its own cards: $e")
            null
        }
        slots.also { openedNow = Opened(it) }
    }.also { opening = it }).await()
}

/**
 * Reads the series' signed manifest, and none of its designs yet. An app's repository downloads the
 * whole catalog before it draws any of it, one file at a time; a visitor to a web page would wait
 * for designs no page draws. So the verified manifest is given to the repository as its built-in
 * catalog, whose files are read as they are needed: here, from the same channel.
 */
private suspend fun openCatalog(series: String): WebSlots? {
    val source = StaticSource("$CATALOGS_URL/$series/", id = "confetti-$series")
    val fetcher = SafeFetcher(KtorFetcher())
    val bytes = (fetcher.get(source.manifestUrl, null) as? FetchResult.Ok)?.bytes ?: return null
    val signature = (fetcher.get(source.signatureUrl, null) as? FetchResult.Ok)?.bytes
        ?.let { TemplateRepository.DefaultJson.decodeFromString(ManifestSignature.serializer(), it.utf8()) }
    val trust = TrustPolicy.Signed(listOf(TrustedKey(KEY_ID, PUBLIC_KEY.decodeBase64()!!)))
    val verified = ManifestVerifier(WebCrypto, trust).verify(bytes, signature) {
        TemplateRepository.DefaultJson.decodeFromString(Manifest.serializer(), it.utf8())
    }
    val manifest = when (verified) {
        is Verification.Accepted -> verified.manifest
        is Verification.Rejected -> error(verified.reason)
    }
    // What a repository's own download checks too.
    val clock = Clock { SystemClock.System.now().toEpochMilliseconds() }
    check(clock.nowEpochMs() < manifest.expiresAtEpochMs) { "expired" }
    check(manifest.minClient <= TemplateRepository.PROTOCOL_LEVEL) { "needs client level ${manifest.minClient}" }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val reads = mutableMapOf<String, Deferred<ByteString?>>()
    // Once per file, however many cards ask at the same time; a failed read is tried again.
    suspend fun read(sha256: String): ByteString? {
        val file = manifest.asset(sha256)?.let { manifest.assetBase + it.fileName } ?: "${manifest.blobBase}$sha256.rc"
        val read = reads.getOrPut(sha256) {
            scope.async {
                (fetcher.get(resolveUrl(source.manifestUrl, file), null) as? FetchResult.Ok)?.bytes
                    ?.takeIf { it.sha256().hex() == sha256 }
            }
        }
        return read.await().also { if (it == null) reads.remove(sha256) }
    }

    val repository = TemplateRepository(
        source = source,
        fetcher = fetcher,
        crypto = WebCrypto,
        trust = trust,
        blobs = MemoryBlobStore(),
        kv = MemoryKeyValueStore(),
        clock = clock,
        targets = listOf(WebPlayer),
        bundled = TemplateRepository.Bundled(manifest, ::read),
    )
    // The speakers' photos: the backend's copies, as the rest of the web app draws.
    val images = ImageResolver(repository, SmallPhotos(fetcher), WebCrypto, directHosts = setOf("confetti-app.dev"))
    val packs = listOf(false, true).associateWith { dark -> repository.theme(ConferenceSeries.themePack(series, dark)) }
    return WebSlots(series, repository, images, clock, packs)
}

/**
 * [fetcher], with a request the browser refuses (offline, blocked) as a failed download. Ktor throws
 * those as an `Error`, which KtorFetcher doesn't catch, and it would take the whole grid down.
 */
private class SafeFetcher(private val fetcher: RedirectingFetcher) : RedirectingFetcher {
    override suspend fun get(url: String, etag: String?): FetchResult = safely { fetcher.get(url, etag) }

    override suspend fun get(url: String, etag: String?, maxBytes: Long, allowRedirect: (to: String) -> Boolean): FetchResult =
        safely { fetcher.get(url, etag, maxBytes, allowRedirect) }

    private inline fun safely(get: () -> FetchResult): FetchResult = try {
        get()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        FetchResult.Failed(status = null, message = e.toString())
    }
}

/**
 * The photos [fetcher] downloads, made small. The backend's are 400 pixels across and a card draws
 * them at 24dp, but the player scales a picture in one step, which leaves it jagged at that size.
 */
private class SmallPhotos(private val fetcher: RedirectingFetcher) : RedirectingFetcher, Fetcher by fetcher {
    override suspend fun get(url: String, etag: String?, maxBytes: Long, allowRedirect: (to: String) -> Boolean): FetchResult =
        when (val result = fetcher.get(url, etag, maxBytes, allowRedirect)) {
            is FetchResult.Ok -> result.copy(bytes = small(result.bytes) ?: result.bytes)
            else -> result
        }

    /** Null where it is small already, or can't be read here: the player then draws, or refuses, the original. */
    private fun small(bytes: ByteString): ByteString? = try {
        val photo = Image.makeFromEncoded(bytes.toByteArray())
        val scale = PHOTO_PX / minOf(photo.width, photo.height)
        if (scale >= 1f) null
        else {
            val size = Rect.makeWH(photo.width * scale, photo.height * scale)
            val surface = Surface.makeRasterN32Premul(size.width.toInt(), size.height.toInt())
            surface.canvas.drawImageRect(photo, Rect.makeWH(photo.width.toFloat(), photo.height.toFloat()), size, PhotoSampling, null, true)
            surface.makeImageSnapshot().encodeToData()?.bytes?.toByteString()
        }
    } catch (e: Throwable) {
        null
    }

    private companion object {
        /** The largest photo a design draws, at three pixels per dp. */
        const val PHOTO_PX = 72f
        val PhotoSampling = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
    }
}

/** What the slots of one series share: its catalog, and the documents, fonts and photos already read. */
private class WebSlots(
    private val series: String,
    private val repository: TemplateRepository,
    private val images: ImageResolver,
    private val clock: Clock,
    private val packs: Map<Boolean, Bindings?>,
) {
    // Nothing is measured on the web app yet.
    private val events = EventSink { }
    private val resources = LiveryResources(repository, images)
    val planner = SlotPlanner(repository, events, clock)

    /** The series' own colours; null for the base catalog, whose designs take the conference's. */
    fun colors(dark: Boolean): Bindings? = if (series == ConferenceSeries.BASE) null else packs[dark]

    fun query(conference: String, widthDp: Int, heightDp: Int) = TemplateQuery(
        ScheduleCardContract.ref, WebPlayer, widthDp = widthDp, heightDp = heightDp,
        tags = mapOf(ConferenceSeries.TAG to series), minor = ScheduleCardContract.minor,
        facts = ConferenceSeries.facts(conference),
    )

    fun host(open: () -> Unit, openSpeaker: (id: String) -> Unit) = LiveryHost(
        repository = repository,
        actions = ActionRouter(
            handlers = mapOf(
                ScheduleCardContract.open.kind to { _, _, _ -> open() },
                ScheduleCardContract.openSpeaker.kind to { _, _, args -> args["id"]?.let(openSpeaker) },
            ),
            urlAllowlist = { false },
            events = events,
            clock = clock,
        ),
        events = events,
        clock = clock,
        images = images,
        resources = resources,
        // A card that can't be drawn is Confetti's own.
        failurePolicy = CardFailurePolicy.Fallback,
    )
}

/** The Compose player in the browser, as the Android app describes its own (LiveryStyling.InApp). */
private val WebPlayer = PlayerCapabilities(Surfaces.IN_APP, maxRcApiLevel = 7, profiles = setOf("androidx"), features = setOf("particles"))
