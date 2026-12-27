package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    private val search = Event.ToolResult(sessions = listOf(testing, previews), isListing = true)

    private fun isOnlyAList(answer: String, vararg results: Event.ToolResult = arrayOf(search)) =
        results.toList().let { isOnlyAList(it, answer, chooseCards(it, answer)) }

    @Test
    fun aListOfWhatTheCardsShowIsOnlyAList() {
        assertTrue(isOnlyAList("Here are talks:\n\n1. **Compose Testing: What's New** by Jane Doe, at 10:00.\n2. **Previews at Scale** at 11:00."))
        assertTrue(isOnlyAList("- 10:00 – Compose Testing: What’s New\n- 11:00 – Previews at Scale\n\nAnything else?"))
    }

    @Test
    fun anAnswerThatSaysMoreThanItsCardsIsNotOnlyAList() {
        assertFalse(isOnlyAList("Go to Previews at Scale rather than Compose Testing: What's New: it is shorter."))
        assertFalse(isOnlyAList("- **Jane Doe**: Compose Testing: What's New\n- **Joe Bloggs**: Previews at Scale"))
        assertFalse(isOnlyAList("**Previews at Scale** is at 11:00."))
        assertFalse(isOnlyAList("Nothing matches that."))
    }

    @Test
    fun aDetailOrAChangeKeepsItsWords() {
        val list = "- Compose Testing: What's New\n- Previews at Scale"
        assertFalse(isOnlyAList(list, search, Event.ToolResult(sessions = listOf(testing))))
        assertFalse(isOnlyAList("Bookmarked:\n$list", search, Event.ToolResult()))
    }
}
