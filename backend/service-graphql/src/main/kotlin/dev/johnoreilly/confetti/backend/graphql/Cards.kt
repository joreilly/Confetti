package dev.johnoreilly.confetti.backend.graphql

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Something to show in one of the app's places. The app doesn't know what: it looks [kind] up in its
 * Livery catalog, which says how [value] is drawn. So a new kind needs this server and the catalog,
 * and no new app.
 */
data class PlaceCard(
    val id: String,
    /**
     * What this is, such as `confetti.poll`. A client whose catalog doesn't know it shows nothing.
     */
    val kind: String,
    /**
     * What this person sees, as a JSON object. Its fields are the kind's own.
     */
    val value: String,
    /**
     * Goes up by one with each change, so that a client can tell which of two copies is the newer.
     */
    val revision: Int,
)

// Something a card's action says beside its name.
data class CardArgument(val name: String, val value: String)

data class CardAnswer(
    /**
     * The card after the answer, or as it is if the answer was refused.
     */
    val card: PlaceCard?,
    val refusal: CardRefusal?,
)

enum class CardRefusal {
    SIGN_IN_NEEDED,
    CLOSED,
    /**
     * There is no such card, or it has no such action or choice.
     */
    NOT_FOUND,
}

interface Cards {
    /** What [place] shows [uid], in order. */
    fun at(place: String, uid: String?): List<PlaceCard>

    /** Does [action] of a card for [uid]. Everything in it came from a client, and is checked here. */
    fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?): CardAnswer
}

/** No conference has cards yet: only the test one, in [InMemoryCards]. */
object NoCards : Cards {
    override fun at(place: String, uid: String?): List<PlaceCard> = emptyList()
    override fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?) = CardAnswer(null, CardRefusal.NOT_FOUND)
}

/** One kind of card, which knows its own value and actions. */
interface CardSource {
    fun card(id: String, uid: String?): PlaceCard?
    fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?): CardRefusal?
}

/** Cards that live as long as this server does, as [InMemoryPolls] do. */
class InMemoryCards : Cards {
    private class Placed(val place: String, val id: String, val source: CardSource)

    private val placed = MutableStateFlow(emptyList<Placed>())

    /** Shows the card [id] of [source] in [place], after what is there. */
    fun place(place: String, id: String, source: CardSource) = placed.update { it + Placed(place, id, source) }

    fun remove(id: String) = placed.update { cards -> cards.filter { it.id != id } }

    override fun at(place: String, uid: String?) = placed.value.filter { it.place == place }.mapNotNull { it.source.card(it.id, uid) }

    override fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?): CardAnswer {
        val source = placed.value.find { it.id == id }?.source ?: return CardAnswer(null, CardRefusal.NOT_FOUND)
        val refusal = if (uid == null) CardRefusal.SIGN_IN_NEEDED else source.answer(id, action, arguments, uid)
        return CardAnswer(source.card(id, uid), refusal)
    }
}

/** The same polls as `Query.poll`, as cards. */
class PollCards(private val polls: Polls) : CardSource {
    override fun card(id: String, uid: String?): PlaceCard? = polls.poll(id, uid)?.let { poll ->
        val value = buildJsonObject {
            put("question", poll.question)
            put("closed", poll.closed)
            put("myVote", poll.myVote)
            put("votes", poll.options.sumOf { it.votes })
            putJsonArray("options") {
                for (option in poll.options) addJsonObject {
                    put("id", option.id)
                    put("text", option.text)
                    put("votes", option.votes)
                }
            }
        }
        PlaceCard(id, "confetti.poll", value.toString(), poll.revision)
    }

    override fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?): CardRefusal? {
        val option = arguments["option"]
        if (action != "vote" || option == null) return CardRefusal.NOT_FOUND
        return when (polls.vote(id, option, uid).refusal) {
            null -> null
            VoteRefusal.SIGN_IN_NEEDED -> CardRefusal.SIGN_IN_NEEDED
            VoteRefusal.POLL_CLOSED -> CardRefusal.CLOSED
            VoteRefusal.NOT_FOUND -> CardRefusal.NOT_FOUND
        }
    }
}

/** One to five stars for something, of which each person's last counts. */
class RatingCards : CardSource {
    private class Stored(val title: String, val stars: Map<String, Int> = emptyMap(), val revision: Int = 0)

    private val ratings = ConcurrentHashMap<String, MutableStateFlow<Stored>>()

    fun open(id: String, title: String) {
        ratings[id] = MutableStateFlow(Stored(title))
    }

    override fun card(id: String, uid: String?): PlaceCard? = ratings[id]?.value?.let { rating ->
        val value = buildJsonObject {
            put("title", rating.title)
            put("average", rating.stars.values.average().takeIf { rating.stars.isNotEmpty() })
            put("count", rating.stars.size)
            put("mine", uid?.let(rating.stars::get))
        }
        PlaceCard(id, "confetti.rating", value.toString(), rating.revision)
    }

    override fun answer(id: String, action: String, arguments: Map<String, String>, uid: String?): CardRefusal? {
        val stars = arguments["stars"]?.toIntOrNull()?.takeIf { it in ALLOWED }
        val rating = ratings[id]
        if (action != "rate" || stars == null || rating == null) return CardRefusal.NOT_FOUND
        if (uid == null) return CardRefusal.SIGN_IN_NEEDED
        rating.update { if (it.stars[uid] == stars) it else Stored(it.title, it.stars + (uid to stars), it.revision + 1) }
        return null
    }

    private companion object {
        val ALLOWED = 1..5
    }
}
