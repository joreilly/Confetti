package dev.johnoreilly.confetti.ui.livery

import androidx.a2ui.compose.runtime.A2uiComponentReference
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiComponentState
import androidx.a2ui.compose.runtime.A2uiMessageParser
import androidx.a2ui.compose.runtime.observeA2uiComponentState
import androidx.a2ui.compose.ui.A2uiCatalog
import androidx.a2ui.compose.ui.A2uiComponent
import androidx.a2ui.compose.ui.A2uiMessageProcessor
import androidx.a2ui.compose.ui.catalog.A2uiBasicCatalogV1
import androidx.a2ui.compose.ui.toJsonSchemaString
import androidx.a2ui.model.protocol.A2uiExecutionContext
import androidx.a2ui.model.processor.A2uiMessageProcessor
import androidx.a2ui.model.processor.processInput
import androidx.a2ui.model.protocol.A2uiClientErrorMessage
import androidx.a2ui.model.protocol.A2uiClientEventMessage
import androidx.a2ui.model.protocol.A2uiClientToServerMessage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.a2ui.A2uiSurface
import androidx.compose.material3.a2ui.catalog.A2uiAudioPlayerRenderer
import androidx.compose.material3.a2ui.catalog.A2uiImageRenderer
import androidx.compose.material3.a2ui.catalog.A2uiVideoRenderer
import androidx.compose.material3.a2ui.catalog.MaterialA2uiBasicCatalogV1Defaults
import androidx.compose.material3.a2ui.catalog.materialA2uiBasicCatalogV1
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ConfettiContract
import ee.schimke.livery.a2ui.LiveryA2ui
import ee.schimke.livery.client.TemplateSelector
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.Design
import ee.schimke.livery.protocol.TemplateEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicInteger

/**
 * A UI the assistant's model writes, on Android: A2UI's basic catalog, drawn with Material 3 by
 * AndroidX's renderer, and the conference's Livery designs, each contract a component
 * ([LiveryA2uiComponent]). The model gets all of both ([instructions]); the facts it shows are the
 * app's ([AssistantUiCheck]).
 */
internal class LiveryAssistantUi(
    private val styling: LiveryStyling,
    private val catalog: LiveryStyling.SeriesCatalog,
    private val conference: String,
) : AssistantUi {

    /**
     * A contract the model may use, as the catalog has it, and the templates this device can play for it.
     * [usual] is drawn when the catalog has none it would pick by itself (a promotion's).
     */
    private class Offer(val own: ConfettiContract, val published: Contract, val templates: List<TemplateEntry>, val usual: String?) {
        val component = LiveryA2ui.componentName(published)
    }

    private suspend fun offers(): List<Offer> {
        val manifest = catalog.repository.current() ?: return emptyList()
        val facts = catalog.conferenceFacts(conference)
        return LiveryA2ui.newestMinors(manifest.contracts).mapNotNull { published ->
            val own = AssistantContracts.firstOrNull { it.ref == published.ref } ?: return@mapNotNull null
            val query = catalog.query(own, conference = conference)
            // Held to what an exact template is when it is drawn. A watch's design isn't for this chat.
            val templates = manifest.templates.filter {
                it.contract == own.ref && manifest.design(it.designId)?.tags?.get("device") == null &&
                    TemplateSelector.eligible(manifest, it, query)
            }.distinctBy { it.sha256 }
            // Not one made for a single talk or speaker, nor for another conference.
            val usual = templates.map { it to manifest.design(it.designId) }
                .filter { (_, design) -> design?.madeFor().isNullOrEmpty() && (design?.audience.isNullOrEmpty() || design?.isFor(facts) == true) }
                .maxByOrNull { (_, design) -> if (design?.isFor(facts) == true) 1 else 0 }?.first?.sha256
            if (usual == null) null else Offer(own, published, templates, usual)
        }
    }

    private fun Design.isFor(facts: Map<String, String>) = audience.any { it.matches(facts) }

    /** The one session or speaker a design is made for, by its tag; empty for one that suits any. */
    private fun Design.madeFor(): Map<String, String> = tags.filterKeys { it == "session" || it == ConferenceSeries.SPEAKER_TAG }

    override suspend fun instructions(): String {
        val offers = offers()
        val manifest = catalog.repository.current()
        val facts = catalog.conferenceFacts(conference)
        val templates = offers.flatMap { offer ->
            offer.templates.map { template ->
                val design = manifest?.design(template.designId)
                val madeFor = when {
                    design == null || design.audience.isEmpty() -> "for any conference"
                    design.isFor(facts) -> "for this conference"
                    else -> "for other conferences: " + design.audience.joinToString(" or ") { it.match.values.joinToString() }
                }
                val only = design?.madeFor().orEmpty().entries.joinToString("") { ", only for ${it.key} ${it.value}" }
                // Without a server to fetch from, the app draws the ones it came with, by hash alone.
                val url = catalog.repository.documentUrl(template.sha256).takeIf { it.startsWith("https://") }
                "- ${offer.component}, design \"${template.designId}\" (${design?.title ?: template.designId}, $madeFor$only): " +
                    "{\"sha256\": \"${template.sha256}\"${url?.let { ", \"url\": \"$it\"" }.orEmpty()}}"
            }
        }
        return assistantUiInstructions(
            basicSchema = catalog(offers = emptyList(), effects = null).toJsonSchemaString(),
            liverySchema = catalog(offers, effects = null, base = false).toJsonSchemaString(),
            templates = templates,
        )
    }

    override suspend fun check(components: String, facts: AssistantUi.Facts): AssistantUi.Checked = withContext(Dispatchers.Default) {
        val offers = offers()
        val manifest = catalog.repository.current()
        val offered = offers.map { offer ->
            OfferedContract(offer.component, offer.own, offer.templates.map { template ->
                OfferedTemplate(template.sha256, template.designId, manifest?.design(template.designId)?.madeFor()?.values?.firstOrNull())
            })
        }
        val (ui, problems) = AssistantUiCheck(offered, AssistantFacts(facts)).check(components)
        if (ui == null) return@withContext AssistantUi.Checked.Refused(problems)
        val schemaProblems = schemaProblems(ui, offers)
        if (schemaProblems.isEmpty()) AssistantUi.Checked.Ok(ui) else AssistantUi.Checked.Refused(schemaProblems)
    }

    /** What the renderer itself refuses in [ui]: an unknown component or property, or one of the wrong type. */
    private suspend fun schemaProblems(ui: AgentUi, offers: List<Offer>): List<String> = coroutineScope {
        val processor = A2uiMessageProcessor(listOf(catalog(offers, effects = null)))
        val errors = async(start = CoroutineStart.UNDISPATCHED) {
            processor.outboundEvents.takeWhile { !it.isEnd() }.toList()
        }
        val processing = launch { processor.collectMessages() }
        processor.show(ui)
        // A component there is no such thing as: its error comes after everything that is really wrong.
        processor.processInput(A2uiMessageParser(), message("updateComponents", "components" to JsonArray(listOf(
            JsonObject(mapOf("id" to JsonPrimitive(END), "component" to JsonPrimitive(END))),
        ))))
        val found = withTimeoutOrNull(CHECK_MILLIS) { errors.await() }
        errors.cancel()
        processing.cancel()
        found?.filterIsInstance<A2uiClientErrorMessage>()?.map { listOfNotNull(it.message, it.context["path"]).joinToString(" at ") }?.distinct()
            ?: listOf("The app couldn't check this UI")
    }

    private fun A2uiClientToServerMessage.isEnd() = this is A2uiClientErrorMessage && END in "$message ${context["path"]}"

    override fun surface(ui: AgentUi, scope: CoroutineScope): AssistantUi.Surface = LiverySurface(ui, scope)

    private inner class LiverySurface(ui: AgentUi, scope: CoroutineScope) : AssistantUi.Surface {
        private val data = Json.parseToJsonElement(ui.data)
        private val effects = Effects(links = data.links())
        private val events = Channel<A2uiClientEventMessage>(Channel.BUFFERED)
        private val processor = MutableStateFlow<A2uiMessageProcessor?>(null)

        init {
            // On the UI thread, but for the catalog: the renderer keeps what it is told in Compose state, and
            // Compose crashes when it draws a state another thread is still making.
            scope.launch {
                val catalog = withContext(Dispatchers.Default) { catalog(offers(), effects) }
                val started = A2uiMessageProcessor(listOf(catalog))
                launch(start = CoroutineStart.UNDISPATCHED) {
                    started.outboundEvents.collect { if (it is A2uiClientEventMessage) onEvent(started, it) }
                }
                started.show(ui)
                processor.value = started
                started.collectMessages()
            }
        }

        private fun onEvent(processor: A2uiMessageProcessor, event: A2uiClientEventMessage) {
            if (event.type == AssistantEvents.TOGGLE) {
                val at = event.context["at"] as? String ?: return
                processor.processInput(A2uiMessageParser(), message("updateDataModel", "path" to JsonPrimitive(at), "value" to JsonPrimitive(expanded.toggle(at))))
            } else {
                events.trySend(event)
            }
        }

        /** The cards opened in place, by where their state is. */
        private val expanded = mutableSetOf<String>()

        private fun MutableSet<String>.toggle(at: String): Boolean = if (add(at)) true else { remove(at); false }

        @Composable
        override fun Content(
            onAsk: (question: String) -> Unit,
            onOpenSession: (id: String) -> Unit,
            onOpenSpeaker: (id: String) -> Unit,
            modifier: Modifier,
        ) {
            val ask by rememberUpdatedState(onAsk)
            val openSession by rememberUpdatedState(onOpenSession)
            val openSpeaker by rememberUpdatedState(onOpenSpeaker)
            val uriHandler = LocalUriHandler.current
            LaunchedEffect(this, uriHandler) {
                launch {
                    events.receiveAsFlow().collect { event ->
                        fun text(key: String) = (event.context[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                        when (event.type) {
                            AssistantEvents.ASK -> text("question")?.let { ask(it.take(MAX_QUESTION)) }
                            AssistantEvents.OPEN_SESSION -> text("id")?.let(openSession)
                            AssistantEvents.OPEN_SPEAKER -> text("id")?.let(openSpeaker)
                            AssistantEvents.OPEN_URL -> text("url")?.let(effects::open)
                        }
                    }
                }
                effects.opened.receiveAsFlow().collect { url -> runCatching { uriHandler.openUri(url) } }
            }
            val running by processor.collectAsState()
            val surfaces = running?.activeSurfaces?.collectAsState()?.value.orEmpty()
            surfaces.firstOrNull()?.let {
                A2uiSurface(it, modifier, loadingContent = {}, transitionSpec = null)
            }
        }
    }

    /** What a surface may reach outside itself: only the web addresses its own data has. */
    private class Effects(private val links: Set<String>) {
        val opened = Channel<String>(Channel.BUFFERED)

        fun allows(url: String) = url in links

        fun open(url: String) {
            if (allows(url)) opened.trySend(url)
        }
    }

    /** The components a surface has. Without [effects], one that nothing draws: for its schema. */
    private fun catalog(offers: List<Offer>, effects: Effects?, base: Boolean = true): A2uiCatalog {
        val basic = basicCatalog(effects)
        return A2uiCatalog(
            catalogId = CATALOG_ID,
            components = (if (base) basic.components.toList() else emptyList()) +
                offers.map { LiveryA2uiComponent(styling, catalog, conference, it.own, it.published, it.usual) },
            functions = if (base) basic.functions.toList() else emptyList(),
        )
    }

    private fun basicCatalog(effects: Effects?): A2uiCatalog = materialA2uiBasicCatalogV1(
        image = MaterialA2uiBasicCatalogV1Defaults.image(A2uiImageRenderer { url, description, scale, modifier, _ ->
            if (effects?.allows(url) == true) AsyncImage(model = url, contentDescription = description, contentScale = scale, modifier = modifier)
        }),
        // The app plays no media: it opens it where it can be played.
        video = MaterialA2uiBasicCatalogV1Defaults.video(A2uiVideoRenderer { url, modifier, _ ->
            if (effects?.allows(url) == true) OutlinedButton(onClick = { effects.open(url) }, modifier = modifier) { Text("Watch the video") }
        }),
        audioPlayer = MaterialA2uiBasicCatalogV1Defaults.audioPlayer(A2uiAudioPlayerRenderer { url, description, modifier, _ ->
            if (effects?.allows(url) == true) OutlinedButton(onClick = { effects.open(url) }, modifier = modifier) { Text(description ?: "Listen") }
        }),
        functions = object : A2uiBasicCatalogV1.Functions {
            override fun openUrl(url: String, executionContext: A2uiExecutionContext) {
                effects?.open(url)
            }
        },
        list = PlainList,
    )

    private fun A2uiMessageProcessor.show(ui: AgentUi) {
        val parser = A2uiMessageParser()
        processInput(parser, message("createSurface", "catalogId" to JsonPrimitive(CATALOG_ID)))
        processInput(parser, message("updateDataModel", "path" to JsonPrimitive("/"), "value" to Json.parseToJsonElement(ui.data)))
        processInput(parser, message("updateComponents", "components" to Json.parseToJsonElement(ui.components)))
    }

    private fun message(type: String, vararg fields: Pair<String, JsonElement>): String = buildJsonObject {
        put("version", "v0.9")
        put(type, JsonObject(mapOf("surfaceId" to JsonPrimitive(SURFACE_ID)) + fields))
    }.toString()

    private fun JsonElement.links(): Set<String> = when (this) {
        is JsonObject -> values.flatMap { it.links() }.toSet()
        is JsonArray -> flatMap { it.links() }.toSet()
        is JsonPrimitive -> setOfNotNull(contentOrNull?.takeIf { it.startsWith("https://") || it.startsWith("http://") })
    }

    companion object {
        const val CATALOG_ID = "https://confetti-app.dev/a2ui/v1/catalog.json"
        private const val SURFACE_ID = "answer"
        private const val END = "confetti-end-of-check"
        private const val CHECK_MILLIS = 5_000L
        private const val MAX_QUESTION = 300
    }
}

/** A2UI's List, all of it at once: the chat it is in scrolls already, and a lazy list can't be in another. */
private object PlainList : A2uiBasicCatalogV1.List {
    @Composable
    override fun A2uiComponentScope.TypedContent(
        children: List<A2uiComponentReference>,
        direction: A2uiBasicCatalogV1.List.Direction,
        align: A2uiBasicCatalogV1.List.Align,
        accessibility: A2uiBasicCatalogV1.AccessibilityAttributes?,
        modifier: Modifier,
    ) {
        val items: @Composable () -> Unit = {
            children.forEach { child ->
                key(child.id, child.baseDataPath) {
                    (observeA2uiComponentState(child) as? A2uiComponentState.Success)?.let { A2uiComponent(it.component) }
                }
            }
        }
        if (direction == A2uiBasicCatalogV1.List.Direction.Horizontal) {
            Row(
                modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = when (align) {
                    A2uiBasicCatalogV1.List.Align.Center -> Alignment.CenterVertically
                    A2uiBasicCatalogV1.List.Align.End -> Alignment.Bottom
                    else -> Alignment.Top
                },
            ) { items() }
        } else {
            Column(
                modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = when (align) {
                    A2uiBasicCatalogV1.List.Align.Center -> Alignment.CenterHorizontally
                    A2uiBasicCatalogV1.List.Align.End -> Alignment.End
                    else -> Alignment.Start
                },
            ) { items() }
        }
    }
}
