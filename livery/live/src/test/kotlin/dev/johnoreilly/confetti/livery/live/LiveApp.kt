package dev.johnoreilly.confetti.livery.live

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.livery.capture.CatalogSource
import ee.schimke.livery.client.ActionRouter
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.JavaCrypto
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.MemoryKeyValueStore
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.live.LiveContract
import ee.schimke.livery.live.LiveContractDef
import ee.schimke.livery.live.LiveData
import ee.schimke.livery.live.LivePlayer
import ee.schimke.livery.live.LiveSlot
import ee.schimke.livery.live.LiveTemplates
import ee.schimke.livery.live.LiveValues
import ee.schimke.livery.protocol.Design
import ee.schimke.livery.protocol.InstallPolicy
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import ee.schimke.livery.publisher.CatalogBuilder
import ee.schimke.livery.publisher.Layout
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** What an app sets up once: a catalog with the live design, and a Livery host that can play it. */
class LiveApp<T : Any>(
    private val contract: LiveContractDef<T>,
    /** What each action does with the id of the row it is about. */
    vararg actions: Pair<String, suspend (id: String) -> Unit>,
    private val design: @Composable @RemoteComposable (LiveValues<T>) -> Unit,
) {
    private val clock = Clock { System.currentTimeMillis() }
    private val caps = PlayerCapabilities(Surfaces.IN_APP, maxRcApiLevel = 7, profiles = setOf("androidx", LiveContract.PROFILE))
    private val built = catalog()
    private val repository = TemplateRepository(
        StaticSource("https://catalog.invalid/"),
        Fetcher { _, _ -> FetchResult.Failed(503, "offline") },
        JavaCrypto,
        TrustPolicy.AllowUnsigned,
        MemoryBlobStore(),
        MemoryKeyValueStore(),
        clock,
        listOf(caps),
        TemplateRepository.Bundled(built.manifest) { sha -> built.files.entries.firstOrNull { it.key.contains(sha) }?.value },
    )
    private val planner = SlotPlanner(repository, { }, clock)
    private val host = LiveryHost(
        repository,
        ActionRouter(
            actions.associate { (kind, act) -> kind to { _, _, args -> act(args.getValue("id")) } },
            { false }, { }, clock,
        ),
        { }, clock, player = LivePlayer(),
    )

    @Composable
    fun Slot(data: LiveData) = LiveSlot(data, TemplateQuery(contract.ref, caps), planner, host)

    private fun catalog(): CatalogBuilder.Output {
        val dir = java.nio.file.Files.createTempDirectory("live").toFile()
        val target = Target(Surfaces.IN_APP, 7, listOf("androidx", LiveContract.PROFILE))
        val template = runBlocking { LiveTemplates.capture(contract, target, 412, 900) { design(it) } }
        CatalogSource(dir).apply {
            writeCatalog("confetti-live")
            writeContract(contract)
            writeDesign(
                Design(DESIGN, contract.ref, contract.live.contract.title ?: "Live", install = InstallPolicy.Always, tags = mapOf(LiveContract.TAG)),
                mapOf("in-app" to template),
            )
        }
        return LiveTemplates.catalogBuilder().build(FileSystem.SYSTEM, dir.toOkioPath(), Layout.Static, serial = 1).also { dir.deleteRecursively() }
    }

    private companion object {
        const val DESIGN = "live"
    }
}
