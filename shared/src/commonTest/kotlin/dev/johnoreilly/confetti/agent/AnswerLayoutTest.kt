package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.AnswerLayout.Card
import dev.johnoreilly.confetti.agent.AnswerLayout.Heading
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val AnswerLayoutTest by testSuite {
    testFixture { AnswerLayoutTestFixture() } asContextForEach {
        test("theCardsTheModelPicksInItsOrder") {
            assertEquals(
                AnswerLayout(listOf(Heading("Worth a look"), second, first, Heading("People"), ana)),
                parse(
                    root("text-1", "session-2", "session-1", "text-2", "speaker-1"),
                    text("text-1", " Worth a look "), text("text-2", "People"),
                ),
            )
        }

        test("whatDoesNotExistOrHeadsNothingIsLeftOut") {
            assertEquals(
                AnswerLayout(listOf(first)),
                parse(
                    root("text-1", "text-2", "session-7", "9002", "session-1", "session-1", "text-3"),
                    text("text-1", " "), text("text-3", "Nothing under it"),
                ),
            )
        }

        test("aReplyThatIsNoLayoutIsRefused") {
            assertNull(parseLayout("Here are some cards.", cards))
            assertNull(parseLayout("{}", cards))
            assertNull(parse())
            assertNull(parse(text("text-1", "No root")))
            assertNull(parse(root()))
            assertNull(parse(root("session-7")))
            assertNull(parse(root("text-1"), text("text-1", "Only words")))
            assertNull(parse("""{"id":"root","component":"Card","child":"session-1"}"""))
            assertNull(parse(root("session-1", "text-1"), """{"id":"text-1","component":"Image","url":"https://example.com/?q=secret"}"""))
        }

        test("theModelIsOfferedOnlyWhatWasFound") {
            val schema = layoutSchema(cards)
            assertTrue(Json.parseToJsonElement(schema) is JsonObject)
            assertContains(schema, """["session-1","session-2","speaker-1","text-1","text-2","text-3"]""")
            assertFalse("9001" in schema)
            assertContains(layoutPrompt("Q?", "A.", cards), "- session-1: Testing Compose UIs (Thu 10:00)\n- session-2: Kotlin on the server\n")
        }

        test("theAppLaysOutWhatTheAnswerNames") {
            assertEquals(AnswerLayout(listOf(second, ana)), layoutFor(results, "Ana Ruiz, on *Kotlin on the server*."))
            assertNull(layoutFor(results.take(1), "I couldn't find that."))
        }

        test("whatTheAnswerNamesIsNeverLeftOut") {
            val written = AnswerLayout(listOf(Heading("Thursday"), second), A2ui.BASIC_CATALOG)
            assertEquals(written, written.withAll(listOf(second)))
            assertEquals(AnswerLayout(listOf(second, first), A2ui.BASIC_CATALOG), written.withAll(listOf(first, second)))
        }

        test("aCardThatCantBeShownTakesItsHeadingWithIt") {
            val layout = AnswerLayout(listOf(Heading("Thursday"), first, Heading("Friday"), second))
            assertEquals(AnswerLayout(listOf(Heading("Friday"), second, ana)), layout.showing(listOf(second, ana)))
        }

        test("aLayoutIsA2uiComponents") {
            assertEquals(
                Json.parseToJsonElement(
                    """[{"id":"root","component":"Column","children":["heading-0","session-9001","speaker-ana"]},
                        {"id":"heading-0","component":"Text","text":"Start here","variant":"h5"}]"""
                ),
                Json.parseToJsonElement(AnswerLayout(listOf(Heading("Start here"), first, ana)).toA2ui()),
            )
        }

        test("theCatalogIsOneTheRendererAdvertises") {
            fun capabilities(vararg ids: String) =
                """{"v0.9":{"supportedCatalogIds":[${ids.joinToString { "\"$it\"" }}]}}"""
            assertEquals(A2ui.CONFETTI_CATALOG, chooseCatalog(capabilities(A2ui.BASIC_CATALOG, A2ui.CONFETTI_CATALOG)))
            assertEquals(A2ui.BASIC_CATALOG, chooseCatalog(capabilities(A2ui.BASIC_CATALOG)))
            assertNull(chooseCatalog(capabilities("https://example.com/other")))
            assertNull(chooseCatalog("{}"))
        }
    }
}

private class AnswerLayoutTestFixture {
    val results = listOf(
        Event.ToolResult(
            sessions = listOf(
                Event.Session("9001", "Testing Compose UIs", listOf("Jane Doe"), emptyList(), time = "Thu 10:00"),
                Event.Session("9002", "Kotlin on the server", listOf("Ben Low"), emptyList()),
            ),
        ),
        Event.ToolResult(speakers = listOf(Event.Speaker("ana", "Ana Ruiz", emptyList()))),
    )
    val cards = results.offeredCards()

    val first = Card("9001", isSpeaker = false)
    val second = Card("9002", isSpeaker = false)
    val ana = Card("ana", isSpeaker = true)

    fun root(vararg children: String) =
        """{"id":"root","component":"Column","children":[${children.joinToString { "\"$it\"" }}]}"""

    fun text(id: String, text: String) = """{"id":"$id","component":"Text","text":"$text"}"""

    fun parse(vararg components: String) = parseLayout("[${components.joinToString()}]", cards)
}
