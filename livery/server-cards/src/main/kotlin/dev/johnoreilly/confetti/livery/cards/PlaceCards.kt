package dev.johnoreilly.confetti.livery.cards

import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dev.johnoreilly.confetti.AnswerCardMutation
import dev.johnoreilly.confetti.GetCardsQuery
import dev.johnoreilly.confetti.fragment.CardDetails
import dev.johnoreilly.confetti.type.CardArgument
import dev.johnoreilly.confetti.type.CardRefusal
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * A card the server put in a place. [kind] and what is in [value] are between the server and the
 * catalog: the app only carries them. [problem] is why this person's last answer didn't count, if it
 * didn't: a [CardRefusal]'s name or [NOT_SENT], for the catalog to put into words.
 */
data class ServerCard(val id: String, val kind: String, val value: JsonObject, val revision: Int, val problem: String? = null) {
    companion object {
        const val NOT_SENT = "NOT_SENT"
    }
}

/** The cards of one [place] of the app, such as `home`, and the way to answer them. */
class PlaceCards(private val client: ApolloClient, private val place: String, private val every: Duration = 5.seconds) {
    private val _cards = MutableStateFlow(emptyList<ServerCard>())
    val cards: StateFlow<List<ServerCard>> = _cards.asStateFlow()

    private val answering = Mutex()

    /** Asks for the cards now and again [every] so often, for as long as it is collected: while the place is on screen. */
    suspend fun follow() {
        while (true) {
            client.query(GetCardsQuery(place)).fetchPolicy(FetchPolicy.NetworkOnly).execute().data?.let { data ->
                val fresh = data.cards.mapNotNull { it.cardDetails.toCard() }
                _cards.update { held -> fresh.map { card -> card.over(held.find { it.id == card.id }) } }
            }
            delay(every)
        }
    }

    /** Does [action] of the card [id]. Answers go one at a time, in the order they were given. */
    suspend fun answer(id: String, action: String, arguments: Map<String, String>): Unit = answering.withLock {
        val answer = client.mutation(AnswerCardMutation(id, action, arguments.map { (name, value) -> CardArgument(name, value) }))
            .execute().data?.answerCard
        val problem = if (answer == null) ServerCard.NOT_SENT else answer.refusal?.rawValue
        val after = answer?.card?.cardDetails?.toCard()
        _cards.update { held -> held.map { if (it.id == id) (after?.over(it) ?: it).copy(problem = problem) else it } }
    }

    /** This, unless [held] is newer: an answer and a list that was asked for before it can come in either order. */
    private fun ServerCard.over(held: ServerCard?) = if (held == null) this else if (held.revision > revision) held else copy(problem = held.problem)

    private fun CardDetails.toCard(): ServerCard? {
        val read = runCatching { Json.parseToJsonElement(value) as JsonObject }.getOrNull() ?: return null
        return ServerCard(id, kind, read, revision)
    }
}
