package dev.johnoreilly.confetti

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.ExecutionContext
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.interceptor.ApolloInterceptor
import com.apollographql.apollo.interceptor.ApolloInterceptorChain
import com.apollographql.cache.normalized.apolloStore
import com.apollographql.cache.normalized.maxStale
import dev.johnoreilly.confetti.cache.Cache.cache
import dev.johnoreilly.confetti.di.ConferenceCacheFactory
import dev.johnoreilly.confetti.utils.registerApolloDebugServer
import dev.johnoreilly.confetti.utils.unregisterApolloDebugServer
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Provider
import dev.zacsweers.metro.SingleIn
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlin.time.Duration

interface TokenProvider {
    suspend fun token(forceRefresh: Boolean): String?
}


class TokenProviderContext(val tokenProvider: TokenProvider) : ExecutionContext.Element {
    override val key: ExecutionContext.Key<*>
        get() = Key

    companion object Key : ExecutionContext.Key<TokenProviderContext>
}

@SingleIn(AppScope::class)
@Inject
class ApolloClientCache(
    private val clientBuilder: Provider<ApolloClient.Builder>,
    private val cacheFactory: ConferenceCacheFactory,
) {
    private val _clients = mutableMapOf<String, ApolloClient>()
    private val mutex = reentrantLock()

    private val tokenProviderInterceptor = object : ApolloInterceptor {
        override fun <D : Operation.Data> intercept(
            request: ApolloRequest<D>,
            chain: ApolloInterceptorChain
        ): Flow<ApolloResponse<D>> = flow {
            val tokenProvider = request.executionContext[TokenProviderContext]?.tokenProvider
            if (tokenProvider == null) {
                emitAll(chain.proceed(request))
                return@flow
            }

            val token = tokenProvider.token(false)

            if (token == null) {
                emitAll(chain.proceed(request))
                return@flow
            }
            val newRequest = request.newBuilder().addHttpHeader("Authorization", "Bearer $token").build()

            val flow = chain.proceed(newRequest).onEach {
                val exception = it.exception
                if (exception is ApolloHttpException && exception.statusCode == 401) {
                    throw exception
                }
            }.catch {
                val token2 = tokenProvider.token(true)
                if (token2 != null) {
                    val newRequest2 = request.newBuilder().addHttpHeader("Authorization", "Bearer $token2").build()
                    emitAll(chain.proceed(newRequest2))
                } else {
                    emit(ApolloResponse.Builder(request.operation, request.requestUuid).exception(it as ApolloException).build())
                }
            }

            emitAll(flow)
        }


    }

    fun getClient(conference: String, uid: String?): ApolloClient {
        return mutex.withLock {
            _clients.getOrPut("$conference-$uid") {
                clientFor(conference, uid, true)
            }
        }
    }

    fun getClient(conference: String): ApolloClient {
        return mutex.withLock {
            _clients.getOrPut(conference) {
                clientFor(conference, "none", conference != "all")
            }
        }
    }

    @OptIn(ApolloExperimental::class)
    private fun clientFor(
        conference: String,
        uid: String?,
        writeToCacheAsynchronously: Boolean
    ): ApolloClient {

        val normalizedCacheFactory = cacheFactory.create(conference, uid)
        return clientBuilder()
//            .networkMonitor(
//                object : NetworkMonitor {
//                    override val isOnline: Boolean
//                        get() = true
//                    override suspend fun waitForNetwork() {}
//                    override fun close() {}
//                }
//            )
            .addHttpHeader("conference", conference)
            .cache(
                normalizedCacheFactory,
                enableOptimisticUpdates = true,
                writeToCacheAsynchronously = writeToCacheAsynchronously,
            )
            .maxStale(Duration.INFINITE)
            .autoPersistedQueries()
            .addInterceptor(tokenProviderInterceptor)
            .addInterceptor(AllPagesInterceptor, ApolloInterceptor.InsertionPoint.BeforeAutoPersistedQueries)
            .build()
            .also {
                it.registerApolloDebugServer(conference + uid)
            }
    }

    fun close() {
        _clients.values.forEach {
            it.close()
            it.unregisterApolloDebugServer()
        }
        _clients.clear()
    }

    suspend fun clear() {
        _clients.values.forEach {
            it.apolloStore.clearAll()
            it.close()
        }
        _clients.clear()
    }
}
