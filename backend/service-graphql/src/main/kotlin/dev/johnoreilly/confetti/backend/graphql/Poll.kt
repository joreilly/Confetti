package dev.johnoreilly.confetti.backend.graphql

import com.apollographql.apollo.api.ExecutionContext
import galak.annotation.GraphQLName
import galak.annotation.GraphQLSubscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.updateAndGet

/**
 * A question with a few answers, of which each person picks one.
 */
data class Poll(
    val id: String,
    val question: String,
    val options: List<PollOption>,
    /**
     * Goes up by one with each change, so that a client can tell which of two copies is the newer:
     * a mutation's answer and a subscription's event can arrive in either order.
     */
    val revision: Int,
    /**
     * No more votes are taken, and the counts are final.
     */
    val closed: Boolean,
    /**
     * The id of the option this person picked. Always counted in this same copy's votes.
     */
    val myVote: String?,
)

data class PollOption(
    val id: String,
    val text: String,
    val votes: Int,
)

/**
 * What became of a vote.
 */
data class VoteResult(
    /**
     * The poll after the vote, or as it is if the vote was refused.
     */
    val poll: Poll?,
    val refusal: VoteRefusal?,
)

enum class VoteRefusal {
    SIGN_IN_NEEDED,
    POLL_CLOSED,
    NOT_FOUND,
}

@GraphQLSubscription
@GraphQLName("Subscription")
class RootSubscription {
    /**
     * The poll as it is now, and after each change. A slow client gets the newest, not every one.
     */
    fun poll(dfe: ExecutionContext, id: String): Flow<Poll> {
        return dfe.source().polls.changes(id, dfe.uid())
    }
}

interface Polls {
    fun poll(id: String, uid: String?): Poll?
    fun changes(id: String, uid: String?): Flow<Poll>

    /** Picks [optionId] for [uid], in place of what they picked before. The same vote twice is one vote. */
    fun vote(id: String, optionId: String, uid: String?): VoteResult
}

/** No conference has polls yet: only the test one, in [InMemoryPolls]. */
object NoPolls : Polls {
    override fun poll(id: String, uid: String?): Poll? = null
    override fun changes(id: String, uid: String?): Flow<Poll> = emptyFlow()
    override fun vote(id: String, optionId: String, uid: String?) = VoteResult(null, VoteRefusal.NOT_FOUND)
}

/**
 * Polls that live as long as this server does, and that only its own clients hear of: enough for the
 * test conference. A real one needs them in Datastore, with one entity for each person's vote, and
 * something to tell the other instances (livery/live/README.md).
 */
class InMemoryPolls : Polls {
    private class Stored(
        val question: String,
        val options: List<Pair<String, String>>,
        val votes: Map<String, String> = emptyMap(),
        val closed: Boolean = false,
        val revision: Int = 0,
    ) {
        fun with(votes: Map<String, String> = this.votes, closed: Boolean = this.closed) =
            Stored(question, options, votes, closed, revision + 1)

        fun seenBy(id: String, uid: String?): Poll {
            val counts = votes.values.groupingBy { it }.eachCount()
            return Poll(
                id = id,
                question = question,
                options = options.map { (option, text) -> PollOption(option, text, counts[option] ?: 0) },
                revision = revision,
                closed = closed,
                myVote = uid?.let(votes::get),
            )
        }
    }

    private val polls = MutableStateFlow(emptyMap<String, MutableStateFlow<Stored>>())

    fun open(id: String, question: String, vararg options: Pair<String, String>) {
        polls.updateAndGet { it + (id to MutableStateFlow(Stored(question, options.toList()))) }
    }

    fun close(id: String) {
        polls.value.getValue(id).updateAndGet { if (it.closed) it else it.with(closed = true) }
    }

    override fun poll(id: String, uid: String?): Poll? = polls.value[id]?.value?.seenBy(id, uid)

    override fun changes(id: String, uid: String?): Flow<Poll> =
        polls.value[id]?.map { it.seenBy(id, uid) }?.conflate() ?: emptyFlow()

    override fun vote(id: String, optionId: String, uid: String?): VoteResult {
        val stored = polls.value[id] ?: return VoteResult(null, VoteRefusal.NOT_FOUND)
        fun refused(why: VoteRefusal) = VoteResult(stored.value.seenBy(id, uid), why)

        if (uid == null) return refused(VoteRefusal.SIGN_IN_NEEDED)
        if (stored.value.options.none { it.first == optionId }) return refused(VoteRefusal.NOT_FOUND)
        val after = stored.updateAndGet {
            if (it.closed || it.votes[uid] == optionId) it else it.with(votes = it.votes + (uid to optionId))
        }
        val refusal = VoteRefusal.POLL_CLOSED.takeIf { after.closed && after.votes[uid] != optionId }
        return VoteResult(after.seenBy(id, uid), refusal)
    }
}
