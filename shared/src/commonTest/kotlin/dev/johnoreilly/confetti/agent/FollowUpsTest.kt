package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlin.test.Test
import kotlin.test.assertEquals

class FollowUpsTest {

    private val testing = Event.Session("compose-testing", "Compose Testing", listOf("Jane Doe"), listOf("Android", "Compose"))
    private val previews = Event.Session("previews-at-scale", "Previews at Scale", listOf("Sam Lee"), listOf("Compose", "Tooling"))
    private val panel = Event.Session("closing-panel", "Closing Panel", emptyList(), emptyList())

    private fun sessions(vararg sessions: Event.Session) = Event.ToolResult(sessions = sessions.toList())
    private fun speakers(vararg speakers: Event.Speaker) = Event.ToolResult(speakers = speakers.toList())

    @Test
    fun sessionSearchOffersTheFirstOneItsSpeakerAndTheSharedTopic() {
        assertEquals(
            listOf(
                "Tell me more about \"Compose Testing\"",
                "Which sessions is Jane Doe giving?",
                "Which sessions are about Compose?",
            ),
            followUpPrompts(listOf(sessions(testing, previews)), listOf("What's on the first day?")),
        )
    }

    @Test
    fun aTopicOrSpeakerJustAskedAboutIsNotOfferedAgain() {
        assertEquals(
            listOf(
                "Tell me more about \"Compose Testing\"",
                "Which sessions is Jane Doe giving?",
                "Which sessions are about Android?",
            ),
            followUpPrompts(listOf(sessions(testing, previews)), listOf("Any talks about compose?")),
        )
        assertEquals(
            listOf(
                "Tell me more about \"Compose Testing\"",
                "Which sessions are about Compose?",
                "Tell me more about \"Previews at Scale\"",
            ),
            followUpPrompts(listOf(sessions(testing, previews)), listOf("What is jane doe talking about?")),
        )
    }

    @Test
    fun oneSessionOffersItsSpeakerAndTopics() {
        assertEquals(
            listOf("Who is Jane Doe?", "Which sessions are about Android?", "Which sessions is Jane Doe giving?"),
            followUpPrompts(
                // The model searched, then opened one: the one it opened counts.
                listOf(sessions(testing, previews), sessions(testing)),
                listOf("Tell me more about \"Compose Testing\""),
            ),
        )
    }

    @Test
    fun speakerSearchOffersTheirSessionAndAnotherSpeaker() {
        assertEquals(
            listOf("Who is Jane Doe?", "Tell me more about \"Compose Testing\"", "Who is Sam Lee?"),
            followUpPrompts(
                listOf(speakers(Event.Speaker("jane-doe", "Jane Doe", listOf("Compose Testing")), Event.Speaker("sam-lee", "Sam Lee", emptyList()))),
                listOf("Any speakers from Google?"),
            ),
        )
    }

    @Test
    fun aSpeakersProfileOffersTheirSessions() {
        assertEquals(
            listOf("Which sessions is Jane Doe giving?"),
            followUpPrompts(listOf(speakers(Event.Speaker("jane-doe", "Jane Doe", emptyList()))), listOf("Who is Jane Doe?")),
        )
    }

    @Test
    fun anEmptySearchAfterOneThatFoundSomethingIsIgnored() {
        assertEquals(
            "Tell me more about \"Compose Testing\"",
            followUpPrompts(listOf(sessions(testing, previews), sessions()), listOf("UI talks?")).first(),
        )
    }

    @Test
    fun nothingFoundOffersGeneralQuestionsNotYetAsked() {
        assertEquals(
            listOf("Who is speaking about AI?"),
            followUpPrompts(listOf(sessions()), listOf("what's on the first day? ", "Any talks about COBOL?")),
        )
        assertEquals(2, followUpPrompts(emptyList(), listOf("Hello")).size)
    }

    @Test
    fun levelsFormatsAndLanguagesAreNotTopics() {
        val session = Event.Session(
            "compose-testing", "Compose Testing", emptyList(),
            listOf("Intermediate", "Lightning talk", "Office Hours", "English", "Other", "🌍 Web", "Advanced Kotlin"),
        )
        assertEquals(
            listOf("Which sessions are about Web?"),
            followUpPrompts(listOf(sessions(session)), listOf("Tell me more about \"Compose Testing\"")),
        )
    }

    @Test
    fun sessionsWithoutSpeakersOrTagsStillOfferSomething() {
        assertEquals(
            listOf("Tell me more about \"Closing Panel\"", "Tell me more about \"Compose Testing\""),
            followUpPrompts(listOf(sessions(panel, testing)), listOf("Android and compose?")),
        )
    }
}
