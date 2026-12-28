@file:OptIn(ExperimentalRcCreationApi::class)

package dev.johnoreilly.confetti.livery.live

import dev.johnoreilly.confetti.backend.DefaultApplication
import dev.johnoreilly.confetti.backend.graphql.InMemoryPolls
import dev.johnoreilly.confetti.backend.graphql.Poll
import dev.johnoreilly.confetti.backend.graphql.TestDataSource
import dev.johnoreilly.confetti.fragment.PollDetails
import dev.johnoreilly.confetti.type.VoteRefusal
import ee.schimke.composeai.rccreation.bridge.ExperimentalRcCreationApi
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo
import ee.schimke.composeai.rcplayer.editstream.RcStreamMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.reactive.awaitFirstOrNull
import kotlinx.coroutines.reactor.asFlux
import kotlinx.coroutines.reactor.mono
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.web.server.context.WebServerApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.web.reactive.HandlerMapping
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping
import org.springframework.web.reactive.socket.WebSocketHandler
import org.springframework.web.reactive.socket.WebSocketSession

/** Confetti's own server, with its test conference only, and `/poll-document` beside its `/graphql`. */
class PollServer : AutoCloseable {
    private val context = SpringApplicationBuilder(DefaultApplication::class.java, PollDocuments::class.java)
        .properties("server.port=0", "server.address=127.0.0.1", "confetti.local=true")
        .run()
    val port: Int = (context as WebServerApplicationContext).webServer!!.port
    val polls: InMemoryPolls get() = TestDataSource.testPolls

    override fun close() = context.close()
}

/** Streams each person the poll's document: rc-players' stream messages, one to a WebSocket message. */
@Configuration(proxyBeanMethods = false)
class PollDocuments {
    @Bean
    fun pollDocumentMapping(): HandlerMapping =
        SimpleUrlHandlerMapping(mapOf("/poll-document/{poll}" to WebSocketHandler { session -> mono(Dispatchers.Default) { coroutineScope { stream(session) } } }), Ordered.HIGHEST_PRECEDENCE)

    private suspend fun CoroutineScope.stream(session: WebSocketSession): Void? {
        val id = session.handshakeInfo.uri.path.substringAfterLast('/')
        val person = session.handshakeInfo.headers.getFirst("person")
        val polls = TestDataSource.testPolls
        val note = MutableStateFlow<String?>(null)
        val cards = combine(polls.changes(id, person), note) { poll, note -> PollContract.card(poll.details(), note) }
        val document = pollDocument(DISPLAY, cards) { option ->
            note.value = polls.vote(id, option, person).refusal?.let { VoteRefusal.safeValueOf(it.name).told() }
        }
        // Read before it becomes a flow: a message is released as soon as it was handed on.
        val taps = session.receive().map { message -> ByteArray(message.payload.readableByteCount()).also(message.payload::read) }
            .asFlow().mapNotNull(RcStreamMessage::decodeUpstream)
        try {
            val sent = document.connect(taps).map { message -> session.binaryMessage { it.wrap(message.encode()) } }
            session.send(sent.asFlux()).awaitFirstOrNull()
        } finally {
            coroutineContext.cancelChildren()
        }
        return null
    }

    private companion object {
        val DISPLAY = RemoteCreationDisplayInfo(360, 330, 160)
    }
}

/** What GraphQL would have made of it. */
private fun Poll.details() = PollDetails(
    __typename = "Poll", id = id, question = question, revision = revision, closed = closed, myVote = myVote,
    options = options.map { PollDetails.Option("PollOption", it.id, it.text, it.votes) },
)
