package dev.johnoreilly.confetti.livery.cards

import androidx.compose.runtime.Composable
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.exception.ApolloNetworkException
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import dev.johnoreilly.confetti.cache.Cache.cache
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.JavaCrypto
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.MemoryKeyValueStore
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/**
 * An app somebody installed, with [place] on screen. It is given an address for the server, and one
 * for the catalog with the key to trust; it isn't given a kind of card, nor anything that goes with one.
 */
class InstalledApp(server: String, place: String, person: String?, catalogAddress: String, catalog: Fetcher, trust: TrustPolicy) : AutoCloseable {
    /** How long a message to the server takes, and as long again for its answer. */
    @Volatile
    var millis = 0L

    @Volatile
    var offline = false

    private val client = ApolloClient.Builder()
        .serverUrl(server)
        .addHttpHeader("conference", "test")
        .apply { person?.let { addHttpHeader("Authorization", "Bearer testToken-$it") } }
        .addHttpInterceptor(object : HttpInterceptor {
            override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
                if (offline) throw ApolloNetworkException("offline")
                delay(millis)
                return chain.proceed(request).also { delay(millis) }
            }
        })
        // As the app's own clients are.
        .cache(MemoryCacheFactory(), writeToCacheAsynchronously = true)
        .build()
    private val clock = Clock { System.currentTimeMillis() }
    private val player = PlayerCapabilities(Surfaces.IN_APP, maxRcApiLevel = 7, profiles = setOf("androidx"))
    private val repository = TemplateRepository(
        StaticSource(catalogAddress), catalog, JavaCrypto, trust, MemoryBlobStore(), MemoryKeyValueStore(), clock, listOf(player),
    )
    private val cards = PlaceCards(client, place, every = 100.milliseconds)
    private val designs = CardDesigns(repository, player, clock, cards)

    @Composable
    fun Screen() = CardPlace(cards, designs)

    override fun close() = client.close()
}
