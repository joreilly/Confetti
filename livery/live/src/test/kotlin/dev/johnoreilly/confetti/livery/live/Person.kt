@file:OptIn(ExperimentalRcPlayerApi::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.websocket.SubscriptionWsProtocol
import com.apollographql.apollo.network.websocket.WebSocketNetworkTransport
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import dev.johnoreilly.confetti.cache.Cache.cache
import ee.schimke.composeai.rcplayer.compose.ExperimentalRcPlayerApi
import ee.schimke.composeai.rcplayer.compose.RcStreamPlayer
import ee.schimke.composeai.rcplayer.editstream.RcStreamMessage
import ee.schimke.composeai.rcplayer.editstream.RcStreamReceiver
import ee.schimke.livery.live.LiveData
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

/** Someone with the poll on screen, over a [link] of their own to the server. */
interface Person : AutoCloseable {
    val link: Link

    @Composable
    fun Card()
}

/** The app has the data, from Apollo, and gives it to a card it has the template of. */
class WithData(name: String, override val link: Link, poll: String, every: Duration? = null) : Person {
    val client: ApolloClient = ApolloClient.Builder()
        .serverUrl("http://localhost:${link.port}/graphql")
        .subscriptionNetworkTransport(
            WebSocketNetworkTransport.Builder().serverUrl("ws://localhost:${link.port}/graphql").wsProtocol(SubscriptionWsProtocol { null }).build()
        )
        .addHttpHeader("conference", "test")
        .addHttpHeader("Authorization", "Bearer testToken-$name")
        // As the app's own clients are.
        .cache(MemoryCacheFactory(), writeToCacheAsynchronously = true)
        .build()
    private val live = LivePoll(client, poll, every)
    private val data = LiveData(PollContract.live)
    private val app = LiveApp(PollContract, "app:vote" to { option -> live.vote(option) }) { PollDesign(it) }

    @Composable
    override fun Card() {
        LaunchedEffect(Unit) { live.datasets.collect { data.show(it) } }
        app.Slot(data)
    }

    override fun close() = client.close()
}

/** The app has a player of plain documents and an address, and knows nothing of polls. */
class WithDocument(private val name: String, override val link: Link, private val poll: String) : Person {
    @Composable
    override fun Card() {
        var connection by remember { mutableIntStateOf(0) }
        val taps = remember(connection) { Channel<RcStreamMessage.Upstream>(Channel.UNLIMITED) }
        val document = remember(connection) {
            messages("ws://localhost:${link.port}/poll-document/$poll", name, taps)
                .catch { if (it !is IOException) throw it }
                .onCompletion { gone ->
                    if (gone == null) {
                        delay(200)
                        connection++
                    }
                }
        }
        // Kept, so the poll stays on screen while there is no connection.
        RcStreamPlayer(document, { taps.trySend(it) }, Modifier.fillMaxSize(), receiver = remember { RcStreamReceiver() })
    }

    override fun close() = Unit
}

/** Not the JDK's client, which at times never says that a connection ended. The ping finds one that ended without a word. */
private val HTTP = OkHttpClient.Builder().pingInterval(10.seconds).build()

private fun messages(address: String, person: String, taps: Channel<RcStreamMessage.Upstream>): Flow<RcStreamMessage.Downstream> = callbackFlow {
    val socket = HTTP.newWebSocket(
        Request.Builder().url(address).header("person", person).build(),
        object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                RcStreamMessage.decodeDownstream(bytes.toByteArray())?.let { trySend(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                close(t)
            }
        },
    )
    launch { for (tap in taps) socket.send(tap.encode().toByteString()) }
    awaitClose { socket.cancel() }
}.buffer(Channel.UNLIMITED)
