package dev.johnoreilly.confetti.backend.datastore

import com.google.cloud.datastore.Cursor
import com.google.cloud.datastore.Datastore
import com.google.cloud.datastore.DatastoreReaderWriter
import com.google.cloud.datastore.Entity
import com.google.cloud.datastore.Key
import com.google.cloud.datastore.KeyFactory
import com.google.cloud.datastore.KeyQuery
import com.google.cloud.datastore.QueryResults
import com.google.cloud.datastore.StructuredQuery
import com.google.datastore.v1.QueryResultBatch.MoreResultsType
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * An in-memory [Datastore] with the behaviours that matter to [DataStore.write]:
 * - a call or a transaction cannot write more than 500 entities;
 * - a transaction applies its writes when it ends, and its queries do not see them.
 *
 * It implements only the calls that [DataStore.write] makes.
 */
class FakeDatastore {
    private val entities = mutableMapOf<Key, Entity>()

    /** Called after each call or transaction that writes, when others can see the result. */
    var onChange: () -> Unit = {}

    val datastore: Datastore = proxy { method, args ->
        when (method) {
            "newKeyFactory" -> KeyFactory("test")
            "run" -> run(args[0] as StructuredQuery<*>)
            "put", "delete" -> {
                mutation(method, args).also { it.checkSize() }.forEach { it() }
                onChange()
                null
            }
            "runInTransaction" -> runInTransaction(args[0] as Datastore.TransactionCallable<*>)
            else -> error("Not implemented: $method")
        }
    }

    fun names(conf: String, kind: String): Set<String> = entities.keys
        .filter { key -> key.kind == kind && key.ancestors.any { it.name == conf } }
        .map { it.name }
        .toSet()

    private fun runInTransaction(callable: Datastore.TransactionCallable<*>): Any? {
        val mutations = mutableListOf<() -> Unit>()
        val transaction: DatastoreReaderWriter = proxy { method, args ->
            when (method) {
                "run" -> run(args[0] as StructuredQuery<*>)
                "put", "delete" -> {
                    mutations.addAll(mutation(method, args))
                    null
                }
                else -> error("Not implemented in a transaction: $method")
            }
        }
        val result = callable.run(transaction)
        mutations.checkSize()
        mutations.forEach { it() }
        onChange()
        return result
    }

    private fun mutation(method: String, args: List<Any?>): List<() -> Unit> {
        val items = args.flatMap { if (it is Array<*>) it.toList() else listOf(it) }
        return items.map {
            when (method) {
                "put" -> { -> entities[(it as Entity).key] = it }
                else -> { -> entities.remove(it as Key) }
            }
        }
    }

    private fun List<*>.checkSize() = require(size <= 500) { "cannot write more than 500 entities, got $size" }

    private fun run(query: StructuredQuery<*>): QueryResults<Any> {
        val after = query.startCursor?.toUrlSafe()
        val matching = entities.values
            .filter { it.key.kind == query.kind && it.key.isUnder(query.filter) }
            .associateBy { it.key.cursor().toUrlSafe() }
            .toSortedMap()
            .filterKeys { after == null || it > after }
        val page = matching.entries.take(query.limit ?: Int.MAX_VALUE)
        val results = page.map { if (query is KeyQuery) it.value.key else it.value }.iterator()

        return proxy { method, _ ->
            when (method) {
                "hasNext" -> results.hasNext()
                "next" -> results.next()
                "getCursorAfter" -> Cursor.fromUrlSafe(page.lastOrNull()?.key ?: after.orEmpty())
                "getMoreResults" ->
                    if (page.size < matching.size) MoreResultsType.MORE_RESULTS_AFTER_LIMIT
                    else MoreResultsType.NO_MORE_RESULTS
                else -> error("Not implemented on results: $method")
            }
        }
    }

    /** A cursor is a position after a key, so that deleting that key doesn't move it. */
    private fun Key.cursor(): Cursor =
        Cursor.copyFrom("${ancestors.joinToString { it.name }}/$name".encodeToByteArray())

    private fun Key.isUnder(filter: StructuredQuery.Filter): Boolean = ancestors.any {
        StructuredQuery.PropertyFilter.hasAncestor(
            KeyFactory("test").setKind(it.kind).newKey(it.name)
        ) == filter
    }

    private inline fun <reified T : Any> proxy(noinline block: (method: String, args: List<Any?>) -> Any?): T {
        val handler = InvocationHandler { _, method, args ->
            block(method.name, args.orEmpty().toList())
        }
        return Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java), handler) as T
    }
}
