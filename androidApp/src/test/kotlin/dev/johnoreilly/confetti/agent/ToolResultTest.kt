package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import org.junit.Assert.assertEquals

val ToolResultTest by testSuite {
    val session = mapOf(
        "id" to "1",
        "title" to "Compose Testing",
        "speakers" to listOf(mapOf("id" to "2", "name" to "Jane Doe")),
        "tags" to listOf("Compose"),
    )
    val expected = Event.Session("1", "Compose Testing", listOf("Jane Doe"), listOf("Compose"))

    test("reads a list of sessions and a single one") {
        assertEquals(Event.ToolResult(listOf(expected), isListing = true), mapOf("result" to listOf(session)).toToolResult("searchSessions"))
        assertEquals(Event.ToolResult(listOf(expected)), mapOf("result" to session).toToolResult("getSession"))
    }

    test("reads speakers with and without session titles") {
        val found = mapOf("id" to "2", "name" to "Jane Doe", "sessions" to listOf(mapOf("id" to "1", "title" to "Compose Testing")))
        val profile = mapOf("id" to "2", "name" to "Jane Doe", "sessionIds" to listOf("1"))
        assertEquals(
            Event.ToolResult(speakers = listOf(Event.Speaker("2", "Jane Doe", listOf("Compose Testing"))), isListing = true),
            mapOf("result" to listOf(found)).toToolResult("searchSpeakers"),
        )
        assertEquals(
            Event.ToolResult(speakers = listOf(Event.Speaker("2", "Jane Doe", emptyList()))),
            mapOf("result" to profile).toToolResult("getSpeaker"),
        )
    }

    test("other functions, errors and missing fields give nothing") {
        assertEquals(Event.ToolResult(), mapOf("result" to true).toToolResult("addBookmark"))
        assertEquals(Event.ToolResult(isListing = true), mapOf("error" to "Not signed in").toToolResult("listBookmarks"))
        assertEquals(Event.ToolResult(isListing = true), mapOf("result" to listOf(mapOf("id" to "1"))).toToolResult("searchSessions"))
    }
}
