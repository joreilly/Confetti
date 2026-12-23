package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlin.test.Test
import kotlin.test.assertEquals

class AnswerCardsTest {

    private val testing = Event.Session("1", "Compose Testing: What's New", emptyList(), emptyList())
    private val previews = Event.Session("2", "Previews at Scale", emptyList(), emptyList())
    private val ai = Event.Session("3", "AI", emptyList(), emptyList())
    private val jane = Event.Speaker("4", "Jane Doe", emptyList())

    private fun sessions(vararg sessions: Event.Session) = Event.ToolResult(sessions = sessions.toList())

    @Test
    fun onlyTheSessionsTheAnswerNames() {
        assertEquals(
            CardChoice(listOf("2")),
            chooseCards(listOf(sessions(testing, previews)), "Try **Previews at Scale** at 10:00 in Hall 1."),
        )
    }

    @Test
    fun aTitleIsFoundWhateverItsPunctuationAndCase() {
        assertEquals(
            CardChoice(listOf("1")),
            chooseCards(listOf(sessions(testing, previews)), "“compose testing – what’s new” is at 10:00."),
        )
    }

    @Test
    fun aShortTitleIsNotFoundInsideAWord() {
        assertEquals(CardChoice(), chooseCards(listOf(sessions(ai, previews)), "There is a chair said to be free."))
    }

    @Test
    fun aSessionFoundTwiceIsShownOnceWithTheSpeakerNamed() {
        assertEquals(
            CardChoice(listOf("2"), listOf("4")),
            chooseCards(
                listOf(sessions(previews), sessions(previews), Event.ToolResult(speakers = listOf(jane))),
                "Jane Doe gives Previews at Scale.",
            ),
        )
    }

    @Test
    fun aSingleLookupIsShownEvenUnnamed() {
        assertEquals(CardChoice(listOf("1")), chooseCards(listOf(sessions(testing, previews), sessions(testing)), "It covers UI tests."))
    }

    @Test
    fun nothingFoundOrNamedShowsNothing() {
        assertEquals(CardChoice(), chooseCards(emptyList(), "Hello!"))
        assertEquals(CardChoice(), chooseCards(listOf(sessions(testing, previews)), "Nothing matches that."))
        assertEquals(CardChoice(), chooseCards(listOf(sessions(testing), sessions()), "Nothing matches that."))
    }
}
