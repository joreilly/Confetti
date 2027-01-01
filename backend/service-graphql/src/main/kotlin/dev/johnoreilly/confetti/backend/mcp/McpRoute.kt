package dev.johnoreilly.confetti.backend.mcp

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.CoRouterFunctionDsl
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.awaitBody
import org.springframework.web.reactive.function.server.bodyValueAndAwait
import org.springframework.web.reactive.function.server.buildAndAwait

/**
 * `/mcp`, the protocol's Streamable HTTP transport: each POST is one JSON-RPC message, answered in
 * JSON. There is no stream to listen on, so a GET gets the protocol's answer for that, 405.
 */
fun CoRouterFunctionDsl.mcpRoutes(mcp: ConfettiMcp) {
  POST("/mcp") { mcp.respond(it.awaitBody<String>()) }
  GET("/mcp") { ServerResponse.status(405).header(HttpHeaders.ALLOW, "POST").buildAndAwait() }
}

/** The HTTP answer to one posted JSON-RPC message: its response, or 202 for a notification. */
suspend fun ConfettiMcp.respond(body: String): ServerResponse {
  val message = try {
    Json.parseToJsonElement(body) as? JsonObject
  } catch (e: SerializationException) {
    return json(400, ConfettiMcp.error(null, ConfettiMcp.PARSE_ERROR, "Not JSON"))
  } ?: return json(400, ConfettiMcp.error(null, ConfettiMcp.INVALID_REQUEST, "Send one JSON-RPC message, not a batch"))
  val response = handle(message) ?: return ServerResponse.accepted().buildAndAwait()
  return json(200, response)
}

private suspend fun json(status: Int, body: JsonObject): ServerResponse =
  ServerResponse.status(status)
    .contentType(MediaType.APPLICATION_JSON)
    .header("Cache-Control", "no-store")
    .bodyValueAndAwait(body.toString())
