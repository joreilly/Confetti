package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val ConferenceToolsTest by testSuite {
    testFixture { ConferenceToolsTestFixture() } asContextForEach {
        test("conferencesAreListedLatestFirst") {
            val result = call("list_conferences")
            assertEquals("example2026", result.getValue("shown").jsonPrimitive.content)
            assertEquals(listOf("example2026", "other2026", "example2025"), result.ids("conferences"))
            assertEquals(listOf("example2025"), call("list_conferences", "query" to "Example 2025").ids("conferences"))
        }

        test("sessionsAreSearchedInTheShownConference") {
            val result = call("search_sessions", "query" to "compose")
            assertEquals("example2026", result.getValue("conference").jsonPrimitive.content)
            assertEquals(listOf("1"), result.ids("sessions"))
            val description = result.getValue("sessions").jsonArray[0].jsonObject.getValue("description").jsonPrimitive.content
            assertTrue(description.length < longDescription.length)
        }

        test("aLongListSaysHowManyThereAre") {
            val result = call("search_sessions", "day" to SECOND)
            assertEquals(20, result.total())
            assertEquals(15, result.ids("sessions").size)
            assertEquals(15, result.getValue("next_offset").jsonPrimitive.int)

            val rest = call("search_sessions", "day" to SECOND, "offset" to "15")
            assertEquals((18..22).map { "$it" }, rest.ids("sessions"))
            assertFalse("next_offset" in rest)
            assertTrue(call("search_sessions", "day" to SECOND, "offset" to "99").ids("sessions").isEmpty())
        }

        test("aDayTheConferenceLacksNamesItsDays") {
            val error = assertFailsWith<IllegalArgumentException> { call("search_sessions", "day" to "2026-12-25") }
            assertContains(error.message!!, FIRST)
        }

        test("speakersAreFoundByTheirSessionsAndCompany") {
            assertEquals(listOf("b"), call("search_speakers", "query" to "server").ids("speakers"))
            assertEquals(listOf("a"), call("search_speakers", "query" to "acme").ids("speakers"))
            assertFailsWith<IllegalArgumentException> { call("search_speakers", "query" to " ") }
        }

        test("aSpeakersNameDoesNotFindThoseTheySpeakWith") {
            assertEquals(listOf("b"), call("search_speakers", "query" to "Ben Low").ids("speakers"))
        }

        test("speakersAreFilteredByRole") {
            assertEquals(listOf("a"), call("search_speakers", "role" to "Acme").ids("speakers"))
            assertTrue(call("search_speakers", "role" to "acme", "query" to "server").ids("speakers").isEmpty())
        }

        test("openingASessionShowsItAndReturnsAllOfIt") {
            val result = call("open_session", "session_id" to "1", "conference" to "other2026")
            assertEquals(listOf("other2026" to "1"), opened)
            val session = result.getValue("opened").jsonArray.single().jsonObject
            assertEquals(longDescription, session.getValue("description").jsonPrimitive.content)
        }

        test("whatDoesNotExistIsNotOpened") {
            assertFailsWith<IllegalArgumentException> { call("open_session", "session_id" to "99") }
            assertFailsWith<IllegalArgumentException> { call("open_session", "session_id" to "1", "conference" to "made-up") }
            shown = null
            val error = assertFailsWith<IllegalArgumentException> { call("open_session", "session_id" to "1") }
            assertContains(error.message!!, "list_conferences")
            assertTrue(opened.isEmpty())
        }

        test("anExcerptShowsWhereALongDescriptionMatches") {
            val text = "Servers and streams. ".repeat(30) + "We build an AI assistant live. " + "More on servers. ".repeat(30)
            assertContains(text.excerpt("AI"), "build an AI assistant live.")
            assertTrue(text.excerpt("AI").length < 500)
            assertFalse("AI" in text.excerpt("servers"))
            assertFalse("AI" in text.excerpt("kotlin"))
            assertEquals("Short, about AI.", "Short, about AI.".excerpt("other"))
        }

        test("onlyOpeningChangesTheScreen") {
            assertEquals(listOf("open_session"), tools.all.filterNot { it.isReadOnly }.map { it.name })
            assertFalse(tools.all.any { it.description.isBlank() })
        }
    }
}

private class ConferenceToolsTestFixture {
    val longDescription = "All about Compose. ".repeat(100).trim()

    fun talk(id: String, title: String, day: String, speaker: String, description: String = "About $title.") =
        ConferenceProgramme.Talk(id, title, description, day, "$day 10:00", "Hall 1", listOf(speaker), emptyList())

    val programme = ConferenceProgramme(
        name = "ExampleConf 2026",
        days = listOf(FIRST, SECOND),
        talks = listOf(
            talk("1", "Testing Compose UIs", FIRST, "Jane Doe", longDescription),
            talk("2", "Kotlin on the server", FIRST, "Ben Low"),
            ConferenceProgramme.Talk("23", "Keynote", null, FIRST, "$FIRST 09:00", null, listOf("Jane Doe", "Ben Low"), emptyList()),
        ) + (3..22).map { talk("$it", "Agents, part $it", SECOND, "Ana Ruiz") },
        people = listOf(
            ConferenceProgramme.Person("a", "Jane Doe", "Engineer, Acme", null, listOf("Testing Compose UIs")),
            ConferenceProgramme.Person("b", "Ben Low", null, null, listOf("Kotlin on the server")),
        ),
    )

    var shown: String? = "example2026"
    val opened = mutableListOf<Pair<String, String>>()

    val tools = ConferenceTools(
        conferences = {
            listOf(
                ConferenceTools.Conference("example2025", "ExampleConf 2025", listOf("2025-05-01")),
                ConferenceTools.Conference("example2026", "ExampleConf 2026", listOf(FIRST, SECOND)),
                ConferenceTools.Conference("other2026", "OtherConf 2026", listOf("2026-02-01")),
            )
        },
        load = { programme },
        shownConference = { shown },
        openSession = { conference, session -> opened += conference to session },
    )

    suspend fun call(name: String, vararg arguments: Pair<String, String>): JsonObject =
        tools.all.single { it.name == name }.call(buildJsonObject { arguments.forEach { put(it.first, it.second) } })

    fun JsonObject.ids(of: String) = getValue(of).jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
    fun JsonObject.total() = getValue("total").jsonPrimitive.int
}

private const val FIRST = "2026-05-20"
private const val SECOND = "2026-05-21"
