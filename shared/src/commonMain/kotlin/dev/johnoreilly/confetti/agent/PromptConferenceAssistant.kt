package dev.johnoreilly.confetti.agent

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A conference assistant over a model that can't call tools itself ([PromptModel]): each question
 * is answered in steps. The model first says what to look up, held to a JSON schema; the app
 * looks it up, and the model answers from what was found. A question that names a session or a
 * speaker skips the first step. Where the app can draw A2UI, the model then also lays out the cards
 * under its answer ([ModelLayout]).
 */
class PromptConferenceAssistant(
    private val model: PromptModel,
    override val description: String,
    /** The `a2uiClientCapabilities` of what draws the answers, or null where nothing draws A2UI. */
    a2uiCapabilities: suspend () -> String? = { null },
    private val load: suspend (conference: String) -> ConferenceProgramme,
) : ConferenceAssistant {

    private val layouts = ModelLayout(model, a2uiCapabilities)

    override suspend fun availability(): Availability = when (model.status()) {
        PromptModel.Status.Available -> Availability.Available
        PromptModel.Status.Downloadable -> Availability.NeedsDownload
        PromptModel.Status.Unavailable -> Availability.Unavailable("There is no on-device model here.")
    }

    override fun download(): Flow<Float> = model.download()

    override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat =
        Chat(conference, history)

    private inner class Chat(
        private val conference: String,
        private val history: List<ConferenceAssistant.Exchange>,
    ) : ConferenceAssistant.Chat {
        private var programme: ConferenceProgramme? = null
        private var session: PromptModel.Session? = null
        private var lastQuestion: String? = history.lastOrNull()?.question

        override fun ask(question: String): Flow<Event> = flow {
            val programme = programme ?: load(conference).also { programme = it }
            val found = programme.named(question) ?: run {
                val lookup = lookup(programme, question)
                emit(Event.ToolCall(lookup.describe()))
                programme.search(lookup)
            }
            emit(found.toResult())
            lastQuestion = question
            val session = session ?: model.open(
                listOfNotNull(answerInstructions(programme), recap(history)).joinToString("\n\n")
            ).also { session = it }
            var answer = ""
            session.stream(answerPrompt(question, found)).collect {
                if (it.isNotBlank()) {
                    answer = it
                    emit(Event.Answer(it))
                }
            }
            check(answer.isNotEmpty()) { "The model gave no answer." }
        }

        override suspend fun layout(question: String, answer: String, results: List<Event.ToolResult>) =
            layouts.write(question, answer, results)

        /**
         * What the model says to look up; the question's own words when it can't say, since the
         * search only needs keywords. In a conversation of its own, so the answers' one stays short.
         */
        private suspend fun lookup(programme: ConferenceProgramme, question: String): Lookup {
            val asked = Lookup(keywords = question)
            var session: PromptModel.Session? = null
            val lookup = try {
                session = model.open(lookupInstructions(programme))
                parseLookup(session.prompt(lookupPrompt(question, lastQuestion), lookupSchema(programme)), programme)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                session?.close()
            } ?: return asked
            val finds = programme.search(lookup).total > 0
            return if (finds) lookup else lookup.copy(keywords = question)
        }

        override suspend fun close() {
            session?.close()
            session = null
        }
    }
}

/** The assistant over [model] with the conferences [repository] reads. */
fun PromptConferenceAssistant(
    model: PromptModel,
    description: String,
    repository: ConfettiRepository,
    a2uiCapabilities: suspend () -> String?,
) = PromptConferenceAssistant(model, description, a2uiCapabilities) { conference -> repository.programme(conference) }

internal suspend fun ConfettiRepository.programme(conference: String): ConferenceProgramme {
    val response = conferenceData(conference, FetchPolicy.CacheFirst)
    val data = response.data ?: throw (response.exception ?: IllegalStateException("The conference couldn't be loaded."))
    return ConferenceProgramme(
        name = data.config.name,
        days = data.config.days.map { it.toString() },
        talks = data.sessions.nodes.map { it.sessionDetails }.sortedBy { it.startsAt }.map { session ->
            ConferenceProgramme.Talk(
                id = session.id,
                title = session.title,
                description = session.sessionDescription,
                day = session.startsAt.date.toString(),
                time = session.detailsTimeString(),
                room = session.room?.name,
                speakers = session.speakers.map { it.sessionSpeakerDetails.name },
                tags = session.tags,
            )
        },
        people = data.speakers.nodes.map { it.speakerDetails }.map { speaker ->
            ConferenceProgramme.Person(
                id = speaker.id,
                name = speaker.name,
                role = listOfNotNull(speaker.tagline, speaker.company).filter { it.isNotBlank() }
                    .joinToString(", ").ifEmpty { null },
                bio = speaker.bio,
                talks = speaker.sessions.map { it.title },
            )
        },
    )
}

private const val ANY_DAY = "any"

internal fun lookupInstructions(programme: ConferenceProgramme) = """
    You turn a question about the conference ${programme.name} into a search of its programme.
    keywords: only the topic, technology, company or person asked about, one to three words. Leave it empty when the question is only about a day.
    day: the day asked about, or "$ANY_DAY". The conference's days, in order: ${programme.days.joinToString()}.
    find: "speakers" when the question asks who, otherwise "sessions".
""".trimIndent()

internal fun lookupPrompt(question: String, previous: String?) = buildString {
    if (previous != null) appendLine("Previous question: $previous")
    append("Question: $question")
}

internal fun lookupSchema(programme: ConferenceProgramme): String {
    val days = JsonArray((programme.days + ANY_DAY).map(::JsonPrimitive))
    return """{"type":"object","additionalProperties":false,"required":["keywords","day","find"],"properties":{""" +
        """"keywords":{"type":"string","maxLength":60},"day":{"type":"string","enum":$days},""" +
        """"find":{"type":"string","enum":["sessions","speakers"]}}}"""
}

/** The model's [reply] as a lookup, or null when it isn't one, whatever was asked of it. */
internal fun parseLookup(reply: String, programme: ConferenceProgramme): Lookup? = runCatching {
    val json = Json.parseToJsonElement(reply).jsonObject
    fun text(key: String) = json[key]?.jsonPrimitive?.contentOrNull
    Lookup(
        keywords = text("keywords") ?: return null,
        day = text("day")?.takeIf { it in programme.days },
        people = text("find") == "speakers",
    )
}.getOrNull()

private fun Lookup.describe(): String = buildList {
    add("query=$keywords")
    if (day != null) add("day=$day")
}.joinToString(prefix = if (people) "searchSpeakers(" else "searchSessions(", postfix = ")")

internal fun answerInstructions(programme: ConferenceProgramme) = """
    You are the assistant of the conference ${programme.name}, in an app that shows its programme.
    Answer the question in one to three short sentences, only from the search results that come with it.
    Write session titles and speaker names exactly as they are in the results, and name at most three sessions.
    If no result fits the question, say you couldn't find it. Never invent a session, speaker, time or room.
""".trimIndent()

internal fun answerPrompt(question: String, found: Found): String = buildString {
    appendLine("Search results:")
    val only = found.talks.size + found.people.size == 1
    found.people.forEach { person ->
        append("- Speaker: ${person.name}")
        person.role?.let { append(", ${it.short(ROLE_LENGTH)}") }
        appendLine()
        if (person.talks.isNotEmpty()) appendLine("  Sessions: ${person.talks.joinToString("; ")}")
        person.bio?.let { appendLine("  About: ${it.short(if (only) DETAIL_LENGTH else SUMMARY_LENGTH)}") }
    }
    found.talks.forEach { talk ->
        appendLine("- Session: ${talk.title}")
        appendLine("  When: ${talk.time}" + talk.room?.let { ", in $it" }.orEmpty())
        if (talk.speakers.isNotEmpty()) appendLine("  By: ${talk.speakers.joinToString()}")
        if (talk.tags.isNotEmpty()) appendLine("  Tags: ${talk.tags.joinToString()}")
        talk.description?.takeIf { it.isNotBlank() }
            ?.let { appendLine("  About: ${it.short(if (only) DETAIL_LENGTH else SUMMARY_LENGTH)}") }
    }
    val shown = found.talks.size + found.people.size
    if (shown == 0) appendLine("(nothing found)")
    if (found.total > shown) appendLine("(the best $shown of ${found.total})")
    appendLine()
    append("Question: $question")
}

internal fun String.short(length: Int): String =
    trim().replace(Regex("\\s+"), " ").let { if (it.length <= length) it else it.take(length).trimEnd() + "…" }

private const val ROLE_LENGTH = 100
private const val SUMMARY_LENGTH = 180
private const val DETAIL_LENGTH = 1500
