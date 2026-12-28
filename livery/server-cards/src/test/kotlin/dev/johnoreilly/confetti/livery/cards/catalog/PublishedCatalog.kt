package dev.johnoreilly.confetti.livery.cards.catalog

import ee.schimke.livery.capture.CapturedTemplate
import ee.schimke.livery.capture.CatalogSource
import ee.schimke.livery.capture.cmp.LiveryCapture
import ee.schimke.livery.capture.cmp.LiveryValues
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.client.TrustedKey
import ee.schimke.livery.protocol.ContractDef
import ee.schimke.livery.protocol.Design
import ee.schimke.livery.protocol.InstallPolicy
import ee.schimke.livery.protocol.ManifestSignature
import ee.schimke.livery.protocol.Projection
import ee.schimke.livery.protocol.SizeRange
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import ee.schimke.livery.publisher.CatalogBuilder
import ee.schimke.livery.publisher.Layout
import ee.schimke.livery.publisher.Signing
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** One card of the catalog: what it says, how a server's value becomes that, and how it looks. */
class CatalogCard(val contract: ContractDef, val projection: Projection, private val capture: suspend (Target) -> CapturedTemplate) {
    private val target = Target(Surfaces.IN_APP, 7, listOf("androidx"), size = SizeRange(minWidthDp = 280, maxWidthDp = 600))
    val template: CapturedTemplate by lazy { runBlocking { capture(target) } }

    companion object {
        val Poll = CatalogCard(PollContract, PollProjection) { target -> LiveryCapture.capture(target, 360, 480) { PollCard(LiveryValues(PollContract.toContract())) } }
        val Rating = CatalogCard(RatingContract, RatingProjection) { target -> LiveryCapture.capture(target, 360, 200) { RatingCard(LiveryValues(RatingContract.toContract())) } }
    }
}

/** A catalog on the web, as `livery build` and `livery sign` would leave it there, which can be published again. */
class PublishedCatalog(vararg cards: CatalogCard) : Fetcher {
    private val key = Signing.generate()
    private var serial = 0L

    @Volatile
    private var files: Map<String, ByteString> = emptyMap()
    val fetches = AtomicInteger()

    /** All an app has of this: whose signature to trust. */
    val trust = TrustPolicy.Signed(listOf(TrustedKey(KEY_ID, key.publicRawBase64.decodeBase64()!!)))

    init {
        publish(*cards)
    }

    fun publish(vararg cards: CatalogCard, signedWith: String = key.privatePkcs8Base64) {
        val dir = Files.createTempDirectory("cards").toFile()
        val built = try {
            CatalogSource(dir).apply {
                writeCatalog("confetti-cards")
                for (card in cards) {
                    val contract = card.contract.toContract()
                    val name = contract.id.substringAfterLast('/')
                    writeContract(contract)
                    writeDesign(Design(name, contract.ref, contract.title ?: name, install = InstallPolicy.Always), mapOf("in-app" to card.template))
                    dir.resolve("projections").apply { mkdirs() }.resolve("$name.json").writeText(Json.encodeToString(Projection.serializer(), card.projection))
                }
            }
            CatalogBuilder().build(FileSystem.SYSTEM, dir.toOkioPath(), Layout.Static, serial = ++serial)
        } finally {
            dir.deleteRecursively()
        }
        val signature = Json.encodeToString(ManifestSignature.serializer(), Signing.sign(built.manifestBytes, signedWith, KEY_ID))
        files = built.files + ("manifest.json" to built.manifestBytes) + ("manifest.sig.json" to signature.encodeUtf8())
    }

    override suspend fun get(url: String, etag: String?): FetchResult {
        fetches.incrementAndGet()
        val bytes = files[url.removePrefix(ADDRESS)] ?: return FetchResult.Failed(404, "no $url")
        val tag = bytes.sha256().hex()
        return if (tag == etag) FetchResult.NotModified else FetchResult.Ok(bytes, tag)
    }

    companion object {
        const val ADDRESS = "https://catalog.invalid/"
        private const val KEY_ID = "cards-test"
    }
}
