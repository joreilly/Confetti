package dev.johnoreilly.confetti.livery

import androidx.compose.ui.graphics.ImageBitmap
import ee.schimke.composeai.rcplayer.compose.RcImageLoader
import ee.schimke.composeai.rcplayer.protocol.RcBitmapData
import ee.schimke.livery.client.BindResult
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.ContractBinder
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.FileBlobStore
import ee.schimke.livery.client.FileKeyValueStore
import ee.schimke.livery.client.JavaCrypto
import ee.schimke.livery.client.KtorFetcher
import ee.schimke.livery.client.LoadedTemplate
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.client.TrustedKey
import ee.schimke.livery.compose.LiveryTypefaceLoader
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.render.RenderSpec
import ee.schimke.livery.render.TemplateRenderer
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8

/**
 * Draws a session's link preview picture (`confetti/session-link@1`) with the design an app would
 * pick for its conference, from the published catalogs.
 *
 * [version] names a picture by everything that goes into it, so an address with the version in it
 * can be cached for good: a new room or a new design is another version.
 */
class LinkImages(
    /** Where the catalogs are served: `<templatesUrl>/<series>/manifest.json`. */
    templatesUrl: String,
    /** The downloaded catalogs. */
    storeDir: File,
    trust: TrustPolicy = publishedTrust(),
    fetcher: Fetcher = KtorFetcher(),
    /** How long a request waits for the catalogs to be downloaded or checked for changes. */
    private val refreshTimeout: Duration = 2.seconds,
    private val photo: suspend (url: String) -> ImageBitmap? = PhotoLoader()::load,
) {
    /** [complete]: with every photo the session has. One that didn't load may the next time. */
    class Picture(val version: String, val png: ByteArray, val complete: Boolean)

    private class Plan(val template: LoadedTemplate, val catalog: TemplateRepository, val card: SessionLinkCard) {
        val version = "$RENDERER ${template.entry.sha256} ${card.toJson()}".encodeUtf8().sha256().hex().take(20)
    }

    private val catalogs = (ConferenceSeries.ALL + ConferenceSeries.BASE).associateWith { series ->
        TemplateRepository(
            source = StaticSource("${templatesUrl.trimEnd('/')}/$series/", id = "confetti-$series"),
            fetcher = fetcher,
            crypto = JavaCrypto,
            trust = trust,
            blobs = FileBlobStore(File(storeDir, "$series/blobs")),
            kv = FileKeyValueStore(File(storeDir, series)),
            clock = Clock { System.currentTimeMillis() },
            targets = listOf(PLAYER),
        )
    }

    // A refresh outlives the request that gave up waiting for it, so the next one finds it done.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One picture at a time: a drawing takes tens of megabytes, and a crowd usually wants the same one. */
    private val drawing = Mutex()
    private val drawn = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ByteArray>) = size > KEPT
    }

    /** The version of the picture [draw] would draw now, or null where there is no design to draw it with. */
    suspend fun version(conference: String, session: String, card: SessionLinkCard): String? = plan(conference, session, card)?.version

    suspend fun draw(conference: String, session: String, card: SessionLinkCard): Picture? {
        val plan = plan(conference, session, card) ?: return null
        return drawing.withLock {
            drawn[plan.version]?.let { return@withLock Picture(plan.version, it, complete = true) }
            val photos = photos(plan.card)
            val shown = plan.card.copy(photoUrls = plan.card.photoUrls.filter { photos[it] != null })
            val png = png(plan, shown, photos)
            val complete = shown.photoUrls.size == plan.card.photoUrls.size
            if (complete) drawn[plan.version] = png
            Picture(plan.version, png, complete)
        }
    }

    /**
     * What a web page about [conference] is styled with, as the apps' own screens are: its series'
     * theme packs and typeface. Null for a conference on the base catalog, whose colours are its
     * own data and not a catalog's, and where the catalog can't be had.
     */
    suspend fun look(conference: String): ConferenceLook? {
        val series = ConferenceSeries.catalogFor(conference, catalogs.keys)
        if (series == ConferenceSeries.BASE) return null
        val catalog = refreshed(series)
        suspend fun colors(dark: Boolean) = catalog.theme(ConferenceSeries.themePack(series, dark))?.let(ConferenceLook.Colors::of)
        return ConferenceLook(
            light = colors(dark = false) ?: return null,
            dark = colors(dark = true) ?: return null,
            fonts = fontAssets(catalog, series, conference).map { (sha256, face) -> ConferenceLook.Font(sha256, face.weight, face.italic) },
        )
    }

    /** A font file [look] names, or null for anything that isn't one of [conference]'s. */
    suspend fun font(conference: String, sha256: String): ByteArray? {
        val series = ConferenceSeries.catalogFor(conference, catalogs.keys)
        val catalog = refreshed(series)
        if (fontAssets(catalog, series, conference).none { it.first == sha256 }) return null
        return catalog.asset(sha256)?.toByteArray()
    }

    /** The faces of the series' typeface: those its link design ships. */
    private suspend fun fontAssets(catalog: TemplateRepository, series: String, conference: String) =
        catalog.resolve(query(series, conference))?.assets.orEmpty()
            .mapNotNull { asset -> asset.font?.let { asset.sha256 to it } }
            .let { fonts -> fonts.filter { it.second.family == fonts.first().second.family } }

    private suspend fun refreshed(series: String): TemplateRepository {
        val catalog = catalogs.getValue(series)
        val refresh = scope.async { catalog.refresh() }
        withTimeoutOrNull(refreshTimeout) { refresh.await() }
        return catalog
    }

    private fun query(series: String, conference: String, specific: Map<String, String> = emptyMap()) = TemplateQuery(
        SessionLinkContract.ref, PLAYER,
        widthDp = SessionLinkContract.WIDTH_DP, heightDp = SessionLinkContract.HEIGHT_DP,
        tags = mapOf(ConferenceSeries.TAG to series) + specific, facts = ConferenceSeries.facts(conference),
    )

    private suspend fun plan(conference: String, session: String, card: SessionLinkCard): Plan? {
        val series = ConferenceSeries.catalogFor(conference, catalogs.keys)
        val catalog = refreshed(series)
        // A design made for this session first, then its conference's, then everyone's.
        val queries = listOf(mapOf("session" to session), emptyMap()).map { query(series, conference, it) }
        // Only the photos it can show count: the rest are neither fetched nor part of the version.
        val shown = card.copy(photoUrls = card.photoUrls.filter { it.startsWith("https://") }.take(SessionLinkContract.photos.size))
        return catalog.resolveFirst(queries)?.value?.let { Plan(it, catalog, shown) }
    }

    private suspend fun photos(card: SessionLinkCard): Map<String, ImageBitmap?> = coroutineScope {
        card.photoUrls.distinct().map { url -> async { url to withTimeoutOrNull(PHOTO_TIMEOUT) { photo(url) } } }.awaitAll().toMap()
    }

    private suspend fun png(plan: Plan, card: SessionLinkCard, photos: Map<String, ImageBitmap?>): ByteArray {
        val contract = checkNotNull(plan.template.contract) { "${SessionLinkContract.ref} is not in the catalog" }
        val bindings = when (val bound = ContractBinder.bind(contract, card.toJson())) {
            is BindResult.Ok -> bound.bindings
            is BindResult.Invalid -> error("${contract.ref}: ${bound.problems.joinToString { "${it.name}: ${it.message}" }}")
        }
        val typefaces = LiveryTypefaceLoader.forTemplate(plan.template, plan.catalog)
        return withContext(Dispatchers.Default) {
            TemplateRenderer.png(plan.template.bytes, bindings, SPEC, Photos(card.photoUrls.map(photos::get)), typefaces).toByteArray()
        }
    }

    /** The document's `photo<n>`, already fetched, so they are in the first frame. */
    private class Photos(private val images: List<ImageBitmap?>) : RcImageLoader {
        override fun cached(bitmap: RcBitmapData): ImageBitmap? =
            bitmap.data.decodeToString().substringAfterLast("photo", "").toIntOrNull()?.let(images::getOrNull)

        override suspend fun load(bitmap: RcBitmapData): ImageBitmap? = cached(bitmap)
    }

    companion object {
        /** The channel the Livery templates workflow publishes from main. */
        const val PUBLISHED = "https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/catalogs"

        /** Part of every version: change it when the same design and session would draw differently. */
        private const val RENDERER = "1"
        private const val KEPT = 64
        private val PHOTO_TIMEOUT = 5.seconds
        private val SPEC = RenderSpec(SessionLinkContract.WIDTH_DP, SessionLinkContract.HEIGHT_DP, SessionLinkContract.DENSITY)
        private val PLAYER = PlayerCapabilities(Surfaces.SNAPSHOT, maxRcApiLevel = 7, profiles = setOf("androidx"), themes = setOf("baked:light"))

        /** Only catalogs signed by the Livery templates workflow, as in the apps' release builds. */
        private fun publishedTrust(): TrustPolicy {
            val key = LinkImages::class.java.getResource("/livery/confetti.pub")!!.readText().trim().decodeBase64()!!
            return TrustPolicy.Signed(listOf(TrustedKey("confetti", key)))
        }
    }
}
