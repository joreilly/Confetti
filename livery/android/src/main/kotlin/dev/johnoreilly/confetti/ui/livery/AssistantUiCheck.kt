package dev.johnoreilly.confetti.ui.livery

import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.livery.ConfettiContract
import dev.johnoreilly.confetti.livery.PromoContract
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** A Livery contract as the model may use it: its component's name, and the templates it can name. */
internal class OfferedContract(val component: String, val contract: ConfettiContract, val templates: List<OfferedTemplate>)

/** [madeFor] is the one session or speaker it suits (it may say something about them), null for any. */
internal class OfferedTemplate(val sha256: String, val design: String, val madeFor: String?)

/** What a tap in a UI may ask for: the model names one in an `event`, and the app does it. */
internal object AssistantEvents {
    const val ASK = "ask"
    const val OPEN_SESSION = "open_session"
    const val OPEN_SPEAKER = "open_speaker"

    /** Not the model's: what the app wires itself, for a card's own taps. */
    const val TOGGLE = "confetti_toggle"
    const val OPEN_URL = "confetti_open_url"

    val forModel = setOf(ASK, OPEN_SESSION, OPEN_SPEAKER)
}

/**
 * Holds what a model wrote to what the app knows, beyond what the catalog's schema says: every fact is
 * bound to the app's data rather than written out, a card is about one session or speaker that exists,
 * a template is one of the catalog's, and a tap does something the app has. Then completes the cards:
 * a model binds one property of a card, and the app binds the rest from the same session or speaker and
 * wires its taps.
 */
internal class AssistantUiCheck(private val offered: List<OfferedContract>, private val facts: AssistantFacts) {
    private val problems = LinkedHashSet<String>()
    private val refs = LinkedHashSet<FactRef>()

    /** The model's own values, by name: what its inputs start with, as one bound to nothing never shows. */
    private val form = LinkedHashMap<String, JsonElement>()

    /** The UI, or why it can't be shown ([problems]). */
    fun check(components: String): Pair<AgentUi?, List<String>> {
        val parsed = try {
            Json.parseToJsonElement(components.trim().removeSurrounding("```json", "```").removeSurrounding("```").trim())
        } catch (e: SerializationException) {
            return null to listOf("components isn't valid JSON: ${e.message?.lineSequence()?.first()?.take(200)}")
        }
        val list = (parsed as? JsonArray ?: (parsed as? JsonObject)?.get("components") as? JsonArray)
            ?.map { it as? JsonObject ?: return null to listOf("components must be an array of objects") }
            ?: return null to listOf("components must be an array of A2UI components")
        if (list.size > MAX_COMPONENTS) return null to listOf("At most $MAX_COMPONENTS components; this has ${list.size}")

        checkTree(list)
        noteRefs(parsed.toString())
        val completed = list.map(::component)
        // Bound once everything else is known to exist: only what the UI names goes in the data model.
        list.forEach(::noteInput)
        val data = JsonObject(facts.dataModel(refs) + ("form" to JsonObject(form)))
        completed.forEach { checkPaths(it.text("id").orEmpty(), it, data) }
        if (problems.isNotEmpty()) return null to problems.take(MAX_PROBLEMS)
        return AgentUi(JsonArray(completed).toString(), data.toString()) to emptyList()
    }

    /** Ids are unique, there is a root, what a component names exists, and nothing contains itself. */
    private fun checkTree(list: List<JsonObject>) {
        val byId = HashMap<String, JsonObject>()
        for (c in list) {
            val id = c.text("id")
            if (id == null) { problems += "Every component needs an id"; continue }
            if (c.text("component") == null) problems += "$id has no component name"
            if (byId.put(id, c) != null) problems += "Two components have the id $id"
        }
        if (ROOT !in byId) { problems += "One component must have the id \"$ROOT\""; return }
        val done = HashSet<String>()
        fun visit(id: String, path: List<String>, inRow: Boolean) {
            if (id in path) { problems += "$id contains itself"; return }
            val c = byId.getValue(id)
            val name = c.text("component")
            if (inRow && offered.any { it.component == name }) {
                problems += "$id: $name needs the full width, so it can't be in a Row or a horizontal List"
            }
            if (!done.add("$id $inRow")) return
            val horizontal = inRow || name == "Row" || (name == "List" && c.text("direction") == "horizontal")
            for (child in children(c)) {
                if (child in byId) visit(child, path + id, horizontal) else problems += "$id names $child, which isn't a component"
            }
        }
        visit(ROOT, emptyList(), false)
        (byId.keys - done.map { it.substringBeforeLast(' ') }.toSet()).forEach { problems += "$it isn't in the tree under $ROOT" }
    }

    private fun children(c: JsonObject): List<String> = buildList {
        for (key in listOf("child", "trigger", "content")) c.text(key)?.let(::add)
        when (val children = c["children"]) {
            is JsonArray -> children.forEach { child -> (child as? JsonPrimitive)?.contentOrNull?.let(::add) }
            is JsonObject -> children.text("componentId")?.let(::add)
            else -> Unit
        }
        (c["tabs"] as? JsonArray)?.forEach { tab -> (tab as? JsonObject)?.text("child")?.let(::add) }
    }

    /** [c] checked, and completed when it is one of the app's cards. */
    private fun component(c: JsonObject): JsonObject {
        val id = c.text("id").orEmpty()
        checkEvents(id, c)
        val card = offered.firstOrNull { it.component == c.text("component") }
        if (card == null) {
            for (key in TEXT_KEYS) checkNoTime(id, key, c[key])
            return c
        }
        val contract = card.contract
        val inputs = contract.inputs.keys + contract.lists.keys
        if (contract !in FactContracts) {
            checkTemplate(id, card, c, about = null)
            for (key in inputs) checkNoTime(id, key, c[key])
            // The model may write a promotion, but only for somewhere the app's data links to.
            if (contract == PromoContract && (c["url"] as? JsonObject)?.text("path") == null) {
                problems += "$id: url must be bound to a link in the data, such as a session's recording"
            }
            return JsonObject(c + (ACTIONS to actions(contract, null, c)))
        }

        val kinds = FactContracts.getValue(contract)
        for (key in inputs) {
            if (c[key] != null && (c[key] as? JsonObject)?.text("path") == null) {
                problems += "$id: $key must be bound with a path, never written out"
            }
        }
        val about = inputs.mapNotNull { (c[it] as? JsonObject)?.text("path") }.mapNotNull(::refOf).toSet()
        val ref = about.singleOrNull()
        if (ref == null || ref.kind !in kinds) {
            val roots = kinds.joinToString(" or ") { if (it == FactRef.Kind.Conference) "/${it.root}/…" else "/${it.root}/<id>/…" }
            problems += "$id: bind ${contract.inputs.values.first { it.required }.name} to one $roots" +
                if (about.size > 1) ", not to several" else ""
            return c
        }
        checkTemplate(id, card, c, about = ref.id)
        // An ID that isn't there is reported once, with the paths.
        val dataset = facts.dataset(contract, ref) ?: return c
        val base = "${ref.path}/${contract.datasetKey}"
        return JsonObject(
            c.filterKeys { it !in inputs } +
                dataset.keys.associateWith { key -> buildJsonObject { put("path", "$base/$key") } } +
                (ACTIONS to actions(contract, ref, c)),
        )
    }

    private fun checkTemplate(id: String, card: OfferedContract, c: JsonObject, about: String?) {
        fun check(named: OfferedTemplate?, wrong: String) {
            if (named == null) problems += "$id: $wrong"
            else if (named.madeFor != null && named.madeFor != about) problems += "$id: ${named.design} is only for ${named.madeFor}"
        }
        c.text("design")?.let { design -> check(card.templates.firstOrNull { it.design == design }, "${card.component} has no design $design") }
        val template = c["template"] ?: return
        val sha = (template as? JsonObject)?.let { it.text("sha256") ?: it.text("url")?.substringAfterLast('/')?.removeSuffix(".rc") }
        check(card.templates.firstOrNull { it.sha256 == sha }, "template must be one of ${card.component}'s, copied from the list")
    }

    /** The model's own actions, and the app's for every other tap the contract has. */
    private fun actions(contract: ConfettiContract, ref: FactRef?, c: JsonObject): JsonObject {
        val written = c[ACTIONS] as? JsonObject ?: JsonObject(emptyMap())
        val wired = contract.actions.values.mapNotNull { action ->
            val event = when (action.kind) {
                "app:open-session", "app:open-chat-item", "app:open-speaker", "app:open-photo" -> when {
                    // One of a session's speakers: the card says which.
                    action.arg != null -> event(AssistantEvents.OPEN_SPEAKER)
                    ref?.kind == FactRef.Kind.Session -> event(AssistantEvents.OPEN_SESSION, "id" to ref.id)
                    ref?.kind == FactRef.Kind.Speaker -> event(AssistantEvents.OPEN_SPEAKER, "id" to ref.id)
                    else -> null
                }
                "app:toggle-chat-item" -> ref?.let { event(AssistantEvents.TOGGLE, "at" to "${it.path}/${contract.datasetKey}/expanded") }
                "app:open-social", "open-url" -> event(AssistantEvents.OPEN_URL)
                else -> null
            }
            event?.let { action.name to it }
        }.toMap()
        return JsonObject(wired + written)
    }

    private fun event(name: String, vararg context: Pair<String, String>) = buildJsonObject {
        put("event", buildJsonObject {
            put("name", name)
            put("context", JsonObject(context.associate { (k, v) -> k to JsonPrimitive(v) }))
        })
    }

    /** Every event in [element] is one the app has, with what it needs. */
    private fun checkEvents(id: String, element: JsonElement) {
        when (element) {
            is JsonArray -> element.forEach { checkEvents(id, it) }
            is JsonObject -> {
                (element["event"] as? JsonObject)?.let { event ->
                    val name = event.text("name")
                    val context = event["context"] as? JsonObject
                    val needs = if (name == AssistantEvents.ASK) "question" else "id"
                    if (name !in AssistantEvents.forModel) {
                        problems += "$id: there is no event $name; use ${AssistantEvents.forModel.joinToString()}"
                    } else if (context?.get(needs) == null) {
                        problems += "$id: $name needs \"$needs\" in its context"
                    } else if (needs == "id") {
                        val kind = if (name == AssistantEvents.OPEN_SESSION) FactRef.Kind.Session else FactRef.Kind.Speaker
                        context.text("id")?.let { known(id, FactRef(kind, it)) }
                    }
                }
                element.forEach { (key, value) -> if (key != "event") checkEvents(id, value) }
            }
            else -> Unit
        }
    }

    private fun known(id: String, ref: FactRef) {
        if (facts.has(ref)) refs += ref else problems += "$id: there is no ${ref.path}; use an ID the tools returned"
    }

    /** Every absolute path in [element], a `{"path": …}` or a `${…}` in a format string, is in [data] or the form. */
    private fun checkPaths(id: String, element: JsonElement, data: JsonObject) {
        when (element) {
            is JsonArray -> element.forEach { checkPaths(id, it, data) }
            is JsonObject -> element.forEach { (key, value) ->
                if (key == "path" && value is JsonPrimitive) checkPath(id, value.content, data) else checkPaths(id, value, data)
            }
            is JsonPrimitive -> if (element.isString) INTERPOLATED.findAll(element.content).forEach { checkPath(id, it.groupValues[1], data) }
        }
    }

    private fun noteInput(c: JsonObject) {
        val name = (c["value"] as? JsonObject)?.text("path")?.takeIf { it.startsWith(FORM) }?.removePrefix(FORM) ?: return
        if ('/' in name) { problems += "${c.text("id")}: name an input's value $FORM<name>"; return }
        form[name] = when (c.text("component")) {
            "CheckBox" -> JsonPrimitive(false)
            "ChoicePicker" -> JsonArray(emptyList())
            "Slider" -> c["min"] as? JsonPrimitive ?: JsonPrimitive(0)
            else -> JsonPrimitive("")
        }
    }

    private fun checkPath(id: String, path: String, data: JsonObject) {
        // Relative to an item of a list the template repeats over: there is no saying which.
        if (!path.startsWith("/")) return
        if (path.startsWith(FORM)) {
            if (path.removePrefix(FORM) !in form) problems += "$id: no input sets $path"
            return
        }
        var at: JsonElement? = data
        for (step in path.drop(1).split('/')) {
            val key = step.pointerUnescaped()
            at = when (val parent = at) {
                is JsonObject -> parent[key]
                is JsonArray -> key.toIntOrNull()?.let(parent::getOrNull)
                else -> null
            }
        }
        if (at == null) problems += "$id: there is no $path in the data"
    }

    /** The session or speaker [path] is in. */
    private fun refOf(path: String): FactRef? {
        val steps = path.split('/')
        if (steps.size < 3 || steps[0].isNotEmpty()) return null
        val kind = FactRef.Kind.entries.firstOrNull { it.root == steps[1] } ?: return null
        return FactRef(kind, if (kind == FactRef.Kind.Conference) "" else steps[2].pointerUnescaped())
    }

    /** Notes every session and speaker [components] names in a path, before the data model is made of them. */
    private fun noteRefs(components: String) {
        PATHS.findAll(components).mapNotNull { refOf(it.value) }
            .filter { it.kind != FactRef.Kind.Conference && facts.has(it) }.forEach(refs::add)
    }

    /** A time written out is one the model could have wrong. */
    private fun checkNoTime(id: String, key: String, value: JsonElement?) {
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return
        CLOCK_TIME.find(text)?.let { problems += "$id: $key writes the time ${it.value}; bind the session's time instead" }
    }

    private companion object {
        const val ROOT = "root"
        const val FORM = "/form/"
        const val ACTIONS = "actions"
        const val MAX_COMPONENTS = 80
        const val MAX_PROBLEMS = 12
        val TEXT_KEYS = listOf("text", "label", "title")
        val CLOCK_TIME = Regex("""\b\d{1,2}:\d{2}\b""")
        val INTERPOLATED = Regex("""\$\{\s*(/[^}]*?)\s*\}""")
        val PATHS = Regex("""/(sessions|speakers)/[^/"}]+/""")
    }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
