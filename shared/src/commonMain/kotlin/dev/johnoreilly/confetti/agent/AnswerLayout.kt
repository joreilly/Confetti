package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What to show under an answer, top to bottom: cards, and headings between them. The cards are only
 * named, so whatever made the layout, the app fills them with its own data.
 *
 * There are two ways to one, and everything after them is the same on every platform:
 * - a model that can keep to a JSON schema writes it, as [A2UI](https://a2ui.org) ([ModelLayout]);
 * - the app's code makes it from what the answer names ([layoutFor]): for Gemini Nano on Android,
 *   and wherever the model's own is no use.
 */
@Serializable
data class AnswerLayout(
    val blocks: List<Block>,
    /** The A2UI catalog the model wrote it for; null leaves the choice to what draws it. */
    val catalogId: String? = null,
) {
    @Serializable
    sealed interface Block

    /** The card of a session, or of a speaker. */
    @Serializable
    data class Card(val id: String, val isSpeaker: Boolean) : Block
    @Serializable
    data class Heading(val text: String) : Block

    val cards: List<Card> get() = blocks.filterIsInstance<Card>()

    /** This layout with exactly [cards]: without any other, nor a heading left with no card under it. */
    fun showing(cards: List<Card>): AnswerLayout {
        val shown = blocks.filter { it !is Card || it in cards }
        return copy(
            blocks = shown.filterIndexed { index, block -> block is Card || shown.getOrNull(index + 1) is Card } +
                (cards - shown.toSet()),
        )
    }

    /** The `components` of its A2UI message, but for the cards': who draws them defines [A2ui.cardId]. */
    fun toA2ui(): String {
        val ids = blocks.mapIndexed { index, block ->
            if (block is Card) A2ui.cardId(block.id, block.isSpeaker) else "heading-$index"
        }
        val headings = blocks.zip(ids).mapNotNull { (block, id) ->
            (block as? Heading)?.let { component(id, "Text", "text" to JsonPrimitive(it.text), "variant" to JsonPrimitive("h5")) }
        }
        val root = component("root", "Column", "children" to JsonArray(ids.map(::JsonPrimitive)))
        return JsonArray(listOf(root) + headings).toString()
    }

    private fun component(id: String, name: String, vararg properties: Pair<String, JsonElement>) =
        JsonObject(mapOf("id" to JsonPrimitive(id), "component" to JsonPrimitive(name)) + properties)
}

/** The [A2UI](https://a2ui.org) that Confetti speaks. */
object A2ui {
    const val VERSION = "v0.9"

    /** Confetti's components (its Livery contracts) and the basic catalog's, in one. */
    const val CONFETTI_CATALOG = "https://confetti-app.dev/a2ui/catalog/v1"
    const val BASIC_CATALOG = "https://a2ui.org/specification/v0_9/catalogs/basic/catalog.json"

    /** The component that shows a session, or a speaker. */
    fun cardId(id: String, isSpeaker: Boolean) = if (isSpeaker) "speaker-$id" else "session-$id"
}

/** The app's own layout: what [chooseCards] picks, one after the other. Null when that is nothing. */
internal fun layoutFor(results: List<Event.ToolResult>, answer: String): AnswerLayout? {
    val choice = chooseCards(results, answer)
    return AnswerLayout(
        choice.sessionIds.map { AnswerLayout.Card(it, isSpeaker = false) } +
            choice.speakerIds.map { AnswerLayout.Card(it, isSpeaker = true) }
    ).takeIf { it.blocks.isNotEmpty() }
}

/**
 * Has [model] choose and lay out the cards under an answer. It writes the components of an A2UI
 * message, a Column of cards and Text headings, for a catalog that [capabilities] (the renderer's
 * `a2uiClientCapabilities`) advertises. It only picks from the cards it is offered, those the tools
 * found, so it can't show one that doesn't exist.
 */
internal class ModelLayout(private val model: PromptModel, private val capabilities: suspend () -> String?) {

    /**
     * Null when there is nothing to choose from, no A2UI, or no layout in what the model wrote. In a
     * conversation of its own, so that the answers' one stays short.
     */
    suspend fun write(question: String, answer: String, results: List<Event.ToolResult>): AnswerLayout? {
        val cards = results.offeredCards()
        if (cards.size < 2) return null
        var session: PromptModel.Session? = null
        return try {
            val catalog = capabilities()?.let(::chooseCatalog) ?: return null
            session = model.open(LAYOUT_INSTRUCTIONS)
            parseLayout(session.prompt(layoutPrompt(question, answer, cards), layoutSchema(cards)), cards)
                ?.withAll(layoutFor(results, answer)?.cards.orEmpty())?.copy(catalogId = catalog)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            session?.close()
        }
    }
}

/**
 * This layout with all the cards the answer [named]: a small model leaves some out, mostly of an
 * answer that sorts them. Those added are under no heading of its, so then it has none.
 */
internal fun AnswerLayout.withAll(named: List<AnswerLayout.Card>): AnswerLayout =
    if (cards.containsAll(named)) this else copy(blocks = (cards + named).distinct())

/**
 * The catalog to lay an answer out with, of those a renderer advertises; null when it has none that
 * this agent knows.
 */
internal fun chooseCatalog(capabilities: String): String? = runCatching {
    val supported = Json.parseToJsonElement(capabilities).jsonObject.getValue(A2ui.VERSION).jsonObject
        .getValue("supportedCatalogIds").jsonArray.map { it.jsonPrimitive.content }
    listOf(A2ui.CONFETTI_CATALOG, A2ui.BASIC_CATALOG).firstOrNull { it in supported }
}.getOrNull()

/** A card the model can pick, by a short [name]: a small model copies a long ID badly. */
internal class OfferedCard(val name: String, val card: AnswerLayout.Card, val label: String)

internal fun List<Event.ToolResult>.offeredCards(): List<OfferedCard> =
    flatMap { it.sessions }.distinctBy { it.id }.mapIndexed { index, session ->
        val label = session.title + session.time?.let { " ($it)" }.orEmpty()
        OfferedCard("session-${index + 1}", AnswerLayout.Card(session.id, isSpeaker = false), label)
    } + flatMap { it.speakers }.distinctBy { it.id }.mapIndexed { index, speaker ->
        OfferedCard("speaker-${index + 1}", AnswerLayout.Card(speaker.id, isSpeaker = true), speaker.name)
    }

private val LAYOUT_INSTRUCTIONS = """
    You pick the cards an app shows under an answer about a conference, and write them as A2UI components: root is a Column whose children are card names.
    Show a card only if the answer names it. If the answer names none, children is [].
    A Text is a short heading for a group of cards. Use one only when there are two or more groups, such as two days.

    Example
    Cards:
    - session-1: Cooking with gas (Mon 09:00)
    - session-2: Bread at home (Mon 10:00)
    - session-3: Soup basics (Tue 11:00)
    Question: Any talks on food?
    Answer: Try "Soup basics" on Tuesday, or "Cooking with gas".
    Components: [{"id":"root","component":"Column","children":["session-3","session-1"]}]
""".trimIndent()

internal fun layoutPrompt(question: String, answer: String, cards: List<OfferedCard>): String = buildString {
    appendLine("Cards:")
    cards.forEach { appendLine("- ${it.name}: ${it.label}") }
    appendLine("Question: $question")
    append("Answer: $answer")
}

/** The components the model may write: a Column, and Text for headings, with only children that exist. */
internal fun layoutSchema(cards: List<OfferedCard>): String {
    val headings = JsonArray(HEADING_IDS.map(::JsonPrimitive))
    val children = JsonArray((cards.map { it.name } + HEADING_IDS).map(::JsonPrimitive))
    val column = """{"type":"object","additionalProperties":false,"required":["id","component","children"],"properties":{""" +
        """"id":{"type":"string","enum":["root"]},"component":{"type":"string","enum":["Column"]},""" +
        """"children":{"type":"array","maxItems":$MAX_BLOCKS,"items":{"type":"string","enum":$children}}}}"""
    val text = """{"type":"object","additionalProperties":false,"required":["id","component","text"],"properties":{""" +
        """"id":{"type":"string","enum":$headings},"component":{"type":"string","enum":["Text"]},""" +
        """"text":{"type":"string","maxLength":$HEADING_LENGTH}}}"""
    return """{"type":"array","minItems":1,"maxItems":${1 + HEADING_IDS.size},"items":{"anyOf":[$column,$text]}}"""
}

/**
 * The model's [reply] as a layout of [cards], or null when it isn't one or shows no card. Not every
 * model keeps to [layoutSchema]: a child that is neither an offered card nor a heading of the reply,
 * a second mention, and a heading that isn't shown are left out; a component it wasn't offered spoils
 * the reply.
 */
internal fun parseLayout(reply: String, cards: List<OfferedCard>): AnswerLayout? = runCatching {
    val components = Json.parseToJsonElement(reply).jsonArray.map { it.jsonObject }
    val root = components.single { it.text("id") == "root" }
    if (root.text("component") != "Column") return null
    val headings = (components - root).associate { component ->
        if (component.text("component") != "Text") return null
        component.text("id") to component.text("text")?.trim()?.take(HEADING_LENGTH)
    }
    val offered = cards.associateBy { it.name }
    val blocks = root.getValue("children").jsonArray.map { it.jsonPrimitive.content }.distinct().mapNotNull { child ->
        offered[child]?.card ?: headings[child]?.takeIf { it.isNotEmpty() }?.let { AnswerLayout.Heading(it) }
    }
    AnswerLayout(blocks).run { showing(this.cards) }.takeIf { it.blocks.isNotEmpty() }
}.getOrNull()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private val HEADING_IDS = listOf("text-1", "text-2", "text-3")
private const val HEADING_LENGTH = 60
private const val MAX_BLOCKS = 9
