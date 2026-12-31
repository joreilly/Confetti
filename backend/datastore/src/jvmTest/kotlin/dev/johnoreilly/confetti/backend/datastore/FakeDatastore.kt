package dev.johnoreilly.confetti.backend.datastore

import com.google.cloud.NoCredentials
import com.google.cloud.datastore.Cursor
import com.google.cloud.datastore.Datastore
import com.google.cloud.datastore.DatastoreOptions
import com.google.cloud.datastore.DatastoreReaderWriter
import com.google.cloud.datastore.Entity
import com.google.cloud.datastore.FullEntity
import com.google.cloud.datastore.Key
import com.google.cloud.datastore.KeyFactory
import com.google.cloud.datastore.KeyQuery
import com.google.cloud.datastore.Query
import com.google.cloud.datastore.QueryResults
import com.google.cloud.datastore.StructuredQuery
import com.google.cloud.datastore.models.ExplainMetrics
import com.google.datastore.v1.QueryResultBatch.MoreResultsType
import java.util.Optional

/** Calls that [FakeDatastore] doesn't override end up here, and fail: nothing listens at this address. */
private val unreachable: Datastore = DatastoreOptions.newBuilder()
    .setProjectId("test")
    .setHost("http://localhost:1")
    .setCredentials(NoCredentials.getInstance())
    .build()
    .service

/**
 * An in-memory [Datastore] for the calls that [DataStore.write] and [DataStore.readSpeakers] make.
 *
 * As in the real one, a transaction applies its writes when it ends, and its queries do not see them.
 */
class FakeDatastore : Datastore by unreachable {
    private val entities = mutableMapOf<Key, Entity>()

    /** Called after each call or transaction that writes, when others can see the result. */
    var onChange: () -> Unit = {}

    fun names(conf: String, kind: String): Set<String> = entities.keys
        .filter { key -> key.kind == kind && key.ancestors.any { it.name == conf } }
        .map { it.name }
        .toSet()

    override fun newKeyFactory() = KeyFactory("test")

    override fun put(entity: FullEntity<*>): Entity = put(*arrayOf(entity)).single()

    override fun put(vararg entities: FullEntity<*>): List<Entity> {
        val complete = entities.map { it as Entity }
        this.entities.putAll(complete.associateBy { it.key })
        onChange()
        return complete
    }

    override fun delete(vararg keys: Key) {
        entities -= keys.toSet()
        onChange()
    }

    override fun <T> run(query: Query<T>): QueryResults<T> {
        query as StructuredQuery<T>
        check(query.startCursor == null) { "cursors are not implemented" }

        val matching = entities.values.filter { it.key.kind == query.kind && it.key.isUnder(query.filter) }
        val limit = query.limit ?: Int.MAX_VALUE
        @Suppress("UNCHECKED_CAST")
        return FakeResults(
            results = matching.take(limit).map { if (query is KeyQuery) it.key else it } as List<T>,
            moreResults = if (matching.size > limit) {
                MoreResultsType.MORE_RESULTS_AFTER_LIMIT
            } else {
                MoreResultsType.NO_MORE_RESULTS
            },
        )
    }

    override fun <T> runInTransaction(callable: Datastore.TransactionCallable<T>): T {
        val transaction = FakeTransaction()
        val result = callable.run(transaction)
        transaction.writes.forEach { it() }
        onChange()
        return result
    }

    private fun Key.isUnder(filter: StructuredQuery.Filter): Boolean = ancestors.any {
        StructuredQuery.PropertyFilter.hasAncestor(newKeyFactory().setKind(it.kind).newKey(it.name)) == filter
    }

    private inner class FakeTransaction : DatastoreReaderWriter by unreachable {
        val writes = mutableListOf<() -> Unit>()

        override fun put(entity: FullEntity<*>): Entity = put(*arrayOf(entity)).single()

        override fun put(vararg entities: FullEntity<*>): List<Entity> {
            val complete = entities.map { it as Entity }
            writes += { this@FakeDatastore.entities.putAll(complete.associateBy { it.key }) }
            return complete
        }

        override fun delete(vararg keys: Key) {
            writes += { this@FakeDatastore.entities -= keys.toSet() }
        }

        override fun <T> run(query: Query<T>): QueryResults<T> = this@FakeDatastore.run(query)
    }
}

private class FakeResults<T>(
    results: List<T>,
    private val moreResults: MoreResultsType,
) : QueryResults<T>, MutableIterator<T> {
    private val iterator = results.iterator()

    override fun hasNext() = iterator.hasNext()
    override fun next() = iterator.next()
    override fun remove() = throw UnsupportedOperationException()
    override fun getMoreResults() = moreResults
    override fun getResultClass(): Class<*> = throw UnsupportedOperationException()
    override fun getCursorAfter(): Cursor = throw UnsupportedOperationException()
    override fun getSkippedResults() = 0
    override fun getExplainMetrics(): Optional<ExplainMetrics> = Optional.empty()
}
