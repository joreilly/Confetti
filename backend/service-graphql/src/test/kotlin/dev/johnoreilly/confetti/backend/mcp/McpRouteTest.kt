package dev.johnoreilly.confetti.backend.mcp

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.backend.graphql.TestDataSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter
import org.springframework.web.reactive.function.server.RouterFunctions
import org.springframework.web.reactive.function.server.coRouter
import reactor.netty.DisposableServer
import reactor.netty.http.server.HttpServer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals

/** The route over a real socket, as an MCP client reaches it. */
val McpRouteTest by testSuite {
  val server = testFixture {
    object {
      private val source = TestDataSource()
      private val mcp = ConfettiMcp(conferences = { listOf(source.conference()) }, source = { source.takeIf { _ -> it == "test" } })
      val server: DisposableServer = HttpServer.create()
        .host("127.0.0.1")
        .port(0)
        .handle(ReactorHttpHandlerAdapter(RouterFunctions.toHttpHandler(coRouter { mcpRoutes(mcp) })))
        .bindNow()
      private val client = HttpClient.newHttpClient()

      fun send(request: HttpRequest.Builder.() -> Unit): HttpResponse<String> = client.send(
        HttpRequest.newBuilder(URI("http://127.0.0.1:${server.port()}/mcp")).apply(request).build(),
        HttpResponse.BodyHandlers.ofString(),
      )

      fun post(body: String) = send {
        header("Content-Type", "application/json")
        header("Accept", "application/json, text/event-stream")
        POST(HttpRequest.BodyPublishers.ofString(body))
      }
    }
  } closeWith { server.disposeNow() }

  test("aRequestIsAnsweredInJson") {
    val response = server().post("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")

    assertEquals(200, response.statusCode())
    assertEquals("application/json", response.headers().firstValue("Content-Type").get())
    assertEquals(4, Json.parseToJsonElement(response.body()).jsonObject.getValue("result").jsonObject.getValue("tools").jsonArray.size)
  }

  test("aNotificationIsAccepted") {
    assertEquals(202, server().post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""").statusCode())
  }

  for ((what, body) in listOf("whatIsNotJson" to "hello", "aBatch" to "[]")) {
    test("${what}IsRefused") {
      assertEquals(400, server().post(body).statusCode())
    }
  }

  test("thereIsNoStreamToListenOn") {
    val response = server().send { GET() }

    assertEquals(405, response.statusCode())
    assertEquals("POST", response.headers().firstValue("Allow").get())
  }
}
