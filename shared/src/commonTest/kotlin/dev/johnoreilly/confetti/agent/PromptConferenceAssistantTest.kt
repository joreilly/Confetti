package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PromptConferenceAssistantTest {

    private fun talk(id: String, title: String, day: String, speaker: String, tags: List<String> = emptyList()) =
        ConferenceProgramme.Talk(id, title, "About $title.", day, "$day 10:00", "Hall 1", listOf(speaker), tags)

    private fun person(id: String, name: String, bio: String? = null) =
        ConferenceProgramme.Person(id, name, "Engineer, Acme", bio, emptyList())

    private val programme = ConferenceProgramme(
        name = "ExampleConf",
        days = listOf(FIRST, SECOND),
        talks = listOf(
            talk("1", "Testing Compose UIs", FIRST, "Jane Doe"),
            talk("2", "Kotlin on the server", FIRST, "Ben Low"),
            talk("3", "Agents in production", SECOND, "Ana Ruiz", tags = listOf("AI")),
        ),
        people = listOf(person("a", "Jane Doe"), person("b", "Ben Low"), person("c", "Ana Ruiz", bio = "Runs a Kotlin group.")),
    )

    /** Says [lookup] when asked what to look up, and answers with [answer]. */
    private class FakeModel(private val lookup: () -> String, private val answer: String = "Here.") : PromptModel {
        val prompts = mutableListOf<String>()
        var open = 0

        override suspend fun status() = PromptModel.Status.Available
        override fun download(): Flow<Float> = emptyFlow()
        override suspend fun open(instructions: String): PromptModel.Session {
            open++
            return object : PromptModel.Session {
                override suspend fun prompt(text: String, jsonSchema: String) = lookup()
                override fun stream(text: String): Flow<String> {
                    prompts += text
                    return flowOf(answer.take(2), answer)
                }
                override fun close() { open-- }
            }
        }
    }

    private suspend fun ask(model: PromptModel, question: String): List<Event> =
        PromptConferenceAssistant(model, "Hi") { programme }.startChat("example").ask(question).toList()

    private fun List<Event>.found() = filterIsInstance<Event.ToolResult>().single()

    @Test
    fun answersFromWhatTheModelAskedToLookUp() = runTest {
        val model = FakeModel({ """{"keywords":"compose","day":"any","find":"sessions"}""" }, "Testing Compose UIs.")
        val events = ask(model, "Any talks about Compose?")

        assertEquals(Event.ToolCall("searchSessions(query=compose)"), events.first())
        assertEquals(listOf("1"), events.found().sessions.map { it.id })
        assertEquals(Event.Answer("Testing Compose UIs."), events.last())
        assertContains(model.prompts.single(), "- Session: Testing Compose UIs")
        assertFalse("Kotlin on the server" in model.prompts.single())
    }

    @Test
    fun aDayWithoutKeywordsIsThatDaysProgramme() = runTest {
        val model = FakeModel({ """{"keywords":"","day":"$FIRST","find":"sessions"}""" })
        assertEquals(listOf("1", "2"), ask(model, "What's on the first day?").found().sessions.map { it.id })
    }

    @Test
    fun whoSpeaksIsToldByTheTalksAndTheBios() = runTest {
        val model = FakeModel({ """{"keywords":"kotlin","day":"any","find":"speakers"}""" })
        assertEquals(listOf("Ben Low", "Ana Ruiz"), ask(model, "Who speaks about Kotlin?").found().speakers.map { it.name })
    }

    @Test
    fun aNamedSessionOrSpeakerIsLookedUpWithoutTheModel() = runTest {
        val model = FakeModel({ error("not asked") })
        val session = ask(model, "Tell me more about \"Agents in production\"")
        assertEquals(listOf("3"), session.found().sessions.map { it.id })
        assertTrue(session.none { it is Event.ToolCall })

        val speaker = ask(model, "Who is jane doe?").found()
        assertEquals(listOf("a"), speaker.speakers.map { it.id })
        assertEquals(listOf("1"), speaker.sessions.map { it.id })
    }

    @Test
    fun aLookupTheModelGetsWrongIsTheQuestionsOwnWords() = runTest {
        listOf("no json", """{"keywords":"knitting","day":"any","find":"sessions"}""").forEach { reply ->
            assertEquals(listOf("1"), ask(FakeModel({ reply }), "Any talks about Compose?").found().sessions.map { it.id })
        }
    }

    @Test
    fun aDayOutsideTheConferenceIsLeftOut() = runTest {
        val lookup = parseLookup("""{"keywords":"ai","day":"2020-01-01","find":"sessions"}""", programme)
        assertEquals(Lookup("ai"), lookup)
        assertNull(parseLookup("[]", programme))
    }

    @Test
    fun theModelIsToldWhenNothingWasFound() = runTest {
        val model = FakeModel({ """{"keywords":"knitting","day":"any","find":"sessions"}""" })
        assertEquals(Event.ToolResult(), ask(model, "Anything on knitting?").found())
        assertContains(model.prompts.single(), "(nothing found)")
    }

    @Test
    fun anEmptyAnswerIsAnError() = runTest {
        assertFailsWith<IllegalStateException> { ask(FakeModel({ "" }, answer = ""), "Any talks about Compose?") }
    }

    @Test
    fun closingEndsEverySession() = runTest {
        val model = FakeModel({ """{"keywords":"compose","day":"any","find":"sessions"}""" })
        val chat = PromptConferenceAssistant(model, "Hi") { programme }.startChat("example")
        chat.ask("Compose?").toList()
        chat.ask("And Kotlin?").toList()
        assertEquals(1, model.open)
        chat.close()
        assertEquals(0, model.open)
    }

    @Test
    fun aModelToDownloadIsNotAvailableYet() = runTest {
        val model = object : PromptModel {
            override suspend fun status() = PromptModel.Status.Downloadable
            override fun download() = flowOf(0.5f, 1f)
            override suspend fun open(instructions: String) = error("not yet")
        }
        val assistant = PromptConferenceAssistant(model, "Hi") { programme }
        assertEquals(Availability.NeedsDownload, assistant.availability())
        assertEquals(listOf(0.5f, 1f), assistant.download().toList())
    }

    private companion object {
        const val FIRST = "2026-12-10"
        const val SECOND = "2026-12-11"
    }
}
