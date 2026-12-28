package dev.johnoreilly.confetti.livery.live

import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.watch
import dev.johnoreilly.confetti.GetPollQuery
import dev.johnoreilly.confetti.PollChangesSubscription
import dev.johnoreilly.confetti.VotePollMutation
import dev.johnoreilly.confetti.fragment.PollDetails
import dev.johnoreilly.confetti.type.VoteRefusal
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/**
 * [PollContract]'s dataset out of Apollo's cache, for as long as it is collected: the app gives the
 * card its data, and the card is a template.
 *
 * It follows the poll's subscription, or with [every] asks again that often, which needs nothing of
 * the server but the query.
 *
 * A vote shows at once. It isn't one of Apollo's optimistic updates, which are a value worked out
 * when the vote is made: that value covers everyone else's votes until the answer. Here the vote is
 * put on top of whatever the newest counts are, and goes once a poll that has it is in the cache.
 */
class LivePoll(private val client: ApolloClient, private val id: String, private val every: Duration? = null) {
    private class Vote(val optionId: String, val countedIn: Int? = null)

    private val vote = MutableStateFlow<Vote?>(null)
    private val note = MutableStateFlow<String?>(null)
    private val sending = Mutex()

    val datasets: Flow<JsonObject> = combine(polls(), vote, note) { poll, vote, note ->
        val waiting = vote != null && (vote.countedIn == null || poll.revision < vote.countedIn)
        PollContract.data(PollContract.card(if (waiting) poll.withVote(vote.optionId) else poll, note))
    }.distinctUntilChanged()

    /** The newest poll there has been: an event and an answer can come in either order. */
    private fun polls(): Flow<PollDetails> = channelFlow {
        launch { if (every == null) client.subscription(PollChangesSubscription(id)).retryOnError(true).toFlow().collect {} else refresh(every) }
        client.query(GetPollQuery(id)).fetchPolicy(FetchPolicy.CacheAndNetwork).watch()
            .mapNotNull { it.data?.poll?.pollDetails }
            .collect(::send)
    }.runningReduce { newest, next -> if (next.revision >= newest.revision) next else newest }

    private suspend fun refresh(every: Duration) {
        while (true) {
            delay(every)
            client.query(GetPollQuery(id)).fetchPolicy(FetchPolicy.NetworkOnly).execute()
        }
    }

    /** Picks [optionId]. Of several quick taps only the last has to reach the server, and they go in order. */
    suspend fun vote(optionId: String) {
        val mine = Vote(optionId)
        vote.value = mine
        note.value = null
        sending.withLock {
            if (vote.value !== mine) return
            val result = client.mutation(VotePollMutation(id, optionId)).execute().data?.votePoll
            val poll = result?.poll?.pollDetails
            val refused = when {
                result == null -> "Your vote couldn't be sent"
                else -> result.refusal?.told()
            }
            vote.update { if (it !== mine) it else if (refused != null || poll == null) null else Vote(optionId, countedIn = poll.revision) }
            if (refused != null) note.value = refused
        }
    }

    private fun PollDetails.withVote(optionId: String): PollDetails =
        if (closed || myVote == optionId) this
        else copy(
            myVote = optionId,
            options = options.map {
                when (it.id) {
                    optionId -> it.copy(votes = it.votes + 1)
                    myVote -> it.copy(votes = it.votes - 1)
                    else -> it
                }
            },
        )
}

internal fun VoteRefusal.told(): String = when (this) {
    VoteRefusal.POLL_CLOSED -> "This poll has closed"
    VoteRefusal.SIGN_IN_NEEDED -> "Sign in to vote"
    else -> "Your vote couldn't be counted"
}
