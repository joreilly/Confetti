package dev.johnoreilly.confetti.backend

import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.execution.ExecutableSchema
import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import galak.websocket.ConnectionInitAck
import galak.websocket.ConnectionInitError
import galak.websocket.SubscriptionWebSocketHandler
import galak.websocket.WebSocketTextMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.reactive.awaitFirstOrNull
import kotlinx.coroutines.reactor.asFlux
import kotlinx.coroutines.reactor.mono
import org.springframework.web.reactive.socket.WebSocketHandler
import org.springframework.web.reactive.socket.WebSocketSession
import reactor.core.publisher.Mono

/**
 * GraphQL subscriptions over a WebSocket, whose address or headers name the conference and the
 * person as any other request does.
 *
 * This speaks `subscriptions-transport-ws`, the older of the two protocols and not Apollo Kotlin's
 * default: Galak 0.0.0's handler for the newer one (`graphql-transport-ws`) sends `data` where that
 * protocol has `next`, and `complete` after the first event.
 */
class SubscriptionHandler(private val executableSchema: ExecutableSchema) : WebSocketHandler {
    override fun getSubProtocols() = listOf("graphql-ws")

    override fun handle(session: WebSocketSession): Mono<Void> = mono {
        val request = RequestIdentity.of(
            conference = session.handshakeInfo.headers.getFirst("conference"),
            authorization = session.handshakeInfo.headers.getFirst("authorization"),
        )
        coroutineScope {
            val outgoing = Channel<String>(Channel.BUFFERED)
            val handler = SubscriptionWebSocketHandler(
                executableSchema = executableSchema,
                scope = this,
                executionContext = request.executionContext(),
                sendMessage = { outgoing.send((it as WebSocketTextMessage).data) },
                connectionInitHandler = {
                    if (ConferenceId.entries.any { it.id == request.conference }) ConnectionInitAck
                    else ConnectionInitError(Optional.present("Unknown conference"))
                },
            )
            val sending = launch { session.send(outgoing.consumeAsFlow().map(session::textMessage).asFlux()).awaitFirstOrNull() }
            try {
                // Read before it becomes a flow: a message is released as soon as it was handed on.
                session.receive().map { it.payloadAsText }.asFlow().collect { handler.handleMessage(WebSocketTextMessage(it)) }
            } finally {
                handler.close()
                sending.cancel()
            }
        }
        null
    }
}
