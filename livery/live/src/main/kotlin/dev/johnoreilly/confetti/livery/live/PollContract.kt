package dev.johnoreilly.confetti.livery.live

import dev.johnoreilly.confetti.fragment.PollDetails
import ee.schimke.livery.live.LiveContractDef
import ee.schimke.livery.live.field
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** What the card shows: the contract's inputs, the data and what the design reads. */
@Serializable
data class PollCard(val question: String, val status: String, val note: String? = null, val choices: List<PollChoice> = emptyList())

@Serializable
data class PollChoice(val id: String, val text: String, val votes: Int = 0, val percent: Int = 0, val mine: Boolean = false)

object PollContract : LiveContractDef<PollCard>(PollCard.serializer(), "confetti/poll", major = 1, title = "Poll, live") {
    val question = string(PollCard::question, maxLength = 120)
    val status = string(PollCard::status, maxLength = 60, description = "how many voted, and whether it is closed, already formatted")
    val note = string(PollCard::note, maxLength = 80, description = "what went wrong with this person's vote, if anything")

    val choices = list(PollCard::choices, key = PollChoice::id, max = 10) {
        string(PollChoice::id, maxLength = 64)
        string(PollChoice::text, maxLength = 80)
        int(PollChoice::votes, min = 0)
        int(PollChoice::percent, min = 0, max = 100)
        bool(PollChoice::mine)
    }

    val vote = action("vote", "app:vote", arg = PollChoice::id)

    /** The same in both modes: from Apollo in the app, or from the database on a server. */
    fun card(poll: PollDetails, note: String? = null): PollCard {
        val total = poll.options.sumOf { it.votes }
        return PollCard(
            question = question.fit(poll.question),
            status = (if (total == 1) "1 vote" else "$total votes") + if (poll.closed) " · closed" else "",
            note = note,
            choices = poll.options.map {
                PollChoice(
                    id = it.id,
                    text = choices.field(PollChoice::text).fit(it.text),
                    votes = it.votes,
                    percent = if (total == 0) 0 else (it.votes * 100f / total).roundToInt(),
                    mine = it.id == poll.myVote,
                )
            },
        )
    }
}
