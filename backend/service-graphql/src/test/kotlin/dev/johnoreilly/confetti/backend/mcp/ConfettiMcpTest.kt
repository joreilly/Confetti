package dev.johnoreilly.confetti.backend.mcp

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.backend.graphql.TestDataSource
import dev.johnoreilly.confetti.livery.SessionContract
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

val ConfettiMcpTest by testSuite {
  val source = TestDataSource()
  val mcp = ConfettiMcp(
    conferences = { listOf(source.conference()) },
    source = { id -> source.takeIf { id == "test" } },
    catalogsUrl = "https://example.com/catalogs",
  )

  suspend fun send(json: String): JsonObject? = mcp.handle(Json.parseToJsonElement(json).jsonObject)

  suspend fun call(tool: String, arguments: String): JsonObject =
    send("""{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"$tool","arguments":$arguments}}""")!!
      .getValue("result").jsonObject

  fun JsonObject.structured() = getValue("structuredContent").jsonObject

  test("initializeAnswersWithTheVersionTheClientAsked") {
    val result = send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}""")!!
      .getValue("result").jsonObject

    assertEquals("2025-06-18", result.getValue("protocolVersion").jsonPrimitive.content)
    assertEquals("confetti", result.getValue("serverInfo").jsonObject.getValue("name").jsonPrimitive.content)
  }

  test("initializeOffersItsNewestVersionForOneItDoesNotKnow") {
    val result = send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"1999-01-01"}}""")!!
      .getValue("result").jsonObject

    assertEquals(ConfettiMcp.PROTOCOL_VERSIONS.first(), result.getValue("protocolVersion").jsonPrimitive.content)
  }

  test("aNotificationGetsNoAnswer") {
    assertNull(send("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
  }

  test("anUnknownMethodIsAnError") {
    val error = send("""{"jsonrpc":"2.0","id":"a","method":"resources/list"}""")!!.getValue("error").jsonObject

    assertEquals(ConfettiMcp.METHOD_NOT_FOUND, error.getValue("code").jsonPrimitive.int)
  }

  test("everyToolIsListedAsReadOnlyWithASchema") {
    val tools = send("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")!!
      .getValue("result").jsonObject.getValue("tools").jsonArray.map { it.jsonObject }

    assertEquals(
      listOf("list_conferences", "search_sessions", "get_session", "search_speakers"),
      tools.map { it.getValue("name").jsonPrimitive.content },
    )
    tools.forEach {
      assertEquals("object", it.getValue("inputSchema").jsonObject.getValue("type").jsonPrimitive.content)
      assertTrue(it.getValue("annotations").jsonObject.getValue("readOnlyHint").jsonPrimitive.boolean)
    }
  }

  test("listConferencesFiltersByName") {
    val name = source.conference().name.lowercase().split(" ").first()

    assertEquals(1, call("list_conferences", "{}").structured().getValue("total").jsonPrimitive.int)
    assertEquals(1, call("list_conferences", """{"query":"$name"}""").structured().getValue("total").jsonPrimitive.int)
    assertEquals(0, call("list_conferences", """{"query":"nosuchconference"}""").structured().getValue("total").jsonPrimitive.int)
  }

  test("sessionsWithoutAQueryComeInTimeOrderAPageAtATime") {
    val first = call("search_sessions", """{"conference":"test"}""").structured()
    val next = call("search_sessions", """{"conference":"test","offset":${first.getValue("next_offset").jsonPrimitive.int}}""").structured()

    assertEquals(1000, first.getValue("total").jsonPrimitive.int)
    assertEquals(10, first.getValue("sessions").jsonArray.size)
    assertEquals("session0", first.getValue("sessions").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content)
    assertEquals("session10", next.getValue("sessions").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content)
  }

  test("aSessionSearchMatchesItsSpeakers") {
    val found = call("search_sessions", """{"conference":"test","query":"speaker"}""").structured()

    assertEquals(1000, found.getValue("total").jsonPrimitive.int)
    assertEquals(2, found.getValue("sessions").jsonArray.first().jsonObject.getValue("speakers").jsonArray.size)
  }

  test("aSessionComesWithItsLinkAndItsCardPicture") {
    val result = call("get_session", """{"conference":"test","session_id":"session3"}""")
    val session = result.structured()
    val links = result.getValue("content").jsonArray.map { it.jsonObject }
      .filter { it.getValue("type").jsonPrimitive.content == "resource_link" }

    assertEquals("https://confetti-app.dev/conference/test/session/session3", session.getValue("url").jsonPrimitive.content)
    assertEquals("Room 0", session.getValue("room").jsonPrimitive.content)
    assertEquals(
      listOf("https://confetti-app.dev/conference/test/session/session3", "https://confetti-app.dev/images/session/test/session3"),
      links.map { it.getValue("uri").jsonPrimitive.content },
    )
    // The text a client without structured content reads is the same JSON.
    assertEquals(session, Json.parseToJsonElement(result.getValue("content").jsonArray.first().jsonObject.getValue("text").jsonPrimitive.content))
  }

  test("aSessionComesAsALiveryCardForTheClientToDrawAtItsOwnSize") {
    val card = call("get_session", """{"conference":"test","session_id":"session3"}""").structured().getValue("card").jsonObject
    val data = card.getValue("data").jsonObject

    assertEquals("confetti/session@1", card.getValue("contract").jsonPrimitive.content)
    // The test conference has no series of its own: the base catalog, where its conference fact picks a look.
    assertEquals("https://example.com/catalogs/confetti/manifest.json", card.getValue("catalog").jsonPrimitive.content)
    assertEquals("test", card.getValue("facts").jsonObject.getValue("conference").jsonPrimitive.content)
    assertEquals("15:00 – 15:00", data.getValue("time").jsonPrimitive.content)
    assertEquals("Room 0", data.getValue("room").jsonPrimitive.content)
    assertEquals("Speaker 0, Speaker 1", data.getValue("speakers").jsonPrimitive.content)
    assertEquals(false, data.getValue("bookmarkable").jsonPrimitive.boolean)
    assertEquals(2, data.getValue("speakerList").jsonArray.size)
    // Only what the contract declares, within its limits: an app's binder would refuse anything else.
    assertTrue((data.keys - SessionContract.inputs.keys - SessionContract.lists.keys).isEmpty())
    SessionContract.inputs.values.forEach { input ->
      val value = data[input.name]?.jsonPrimitive?.takeIf { it.isString }?.content ?: return@forEach
      assertTrue(value.length <= (input.maxLength ?: Int.MAX_VALUE), "${input.name} is too long")
    }
  }

  test("speakersAreRankedByName") {
    val speakers = call("search_speakers", """{"conference":"test","query":"Speaker 42"}""").structured()
      .getValue("speakers").jsonArray

    assertEquals("Speaker 42", speakers.first().jsonObject.getValue("name").jsonPrimitive.content)
  }

  for ((what, tool, arguments) in listOf(
    Triple("aConferenceThatDoesNotExist", "search_sessions", """{"conference":"nope"}"""),
    Triple("aMissingConference", "search_sessions", "{}"),
    Triple("aDayTheConferenceDoesNotHave", "search_sessions", """{"conference":"test","day":"1999-01-01"}"""),
    Triple("aSessionThatDoesNotExist", "get_session", """{"conference":"test","session_id":"nope"}"""),
  )) {
    test("${what}IsAnErrorTheModelCanRead") {
      val result = call(tool, arguments)

      assertTrue(result.getValue("isError").jsonPrimitive.boolean)
      assertTrue(result.getValue("content").jsonArray.first().jsonObject.getValue("text").jsonPrimitive.content.isNotBlank())
    }
  }

  test("anUnknownToolIsAProtocolError") {
    val error = send("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"delete_everything"}}""")!!
      .getValue("error").jsonObject

    assertEquals(ConfettiMcp.INVALID_PARAMS, error.getValue("code").jsonPrimitive.int)
  }
}
