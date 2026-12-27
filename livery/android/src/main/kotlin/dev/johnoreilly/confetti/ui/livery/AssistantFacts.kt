package dev.johnoreilly.confetti.ui.livery

import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.livery.BreakContract
import dev.johnoreilly.confetti.livery.ChatItemCard
import dev.johnoreilly.confetti.livery.ChatItemContract
import dev.johnoreilly.confetti.livery.ConferenceCard
import dev.johnoreilly.confetti.livery.ConferenceContract
import dev.johnoreilly.confetti.livery.ConfettiContract
import dev.johnoreilly.confetti.livery.ContractData
import dev.johnoreilly.confetti.livery.PromoContract
import dev.johnoreilly.confetti.livery.SectionContract
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.livery.SessionHeaderContract
import dev.johnoreilly.confetti.livery.SpeakerContract
import dev.johnoreilly.confetti.livery.SpeakerHeaderContract
import dev.johnoreilly.confetti.livery.TitleContract
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.toChatItem
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What of the app's data a component of [AssistantFacts] is about: `/sessions/<id>`, `/speakers/<id>` or `/conference`. */
internal data class FactRef(val kind: Kind, val id: String) {
    enum class Kind(val root: String) { Session("sessions"), Speaker("speakers"), Conference("conference") }

    /** Its place in the data model, as a JSON pointer. */
    val path: String get() = if (kind == Kind.Conference) "/${kind.root}" else "/${kind.root}/${id.pointerEscaped()}"
}

internal fun String.pointerEscaped() = replace("~", "~0").replace("/", "~1")
internal fun String.pointerUnescaped() = replace("~1", "/").replace("~0", "~")

/** The contracts drawn from the app's data alone, and what each is about. The other ones take the model's own words. */
internal val FactContracts: Map<ConfettiContract, Set<FactRef.Kind>> = mapOf(
    ChatItemContract to setOf(FactRef.Kind.Session, FactRef.Kind.Speaker),
    SessionContract to setOf(FactRef.Kind.Session),
    SessionHeaderContract to setOf(FactRef.Kind.Session),
    BreakContract to setOf(FactRef.Kind.Session),
    SpeakerContract to setOf(FactRef.Kind.Speaker),
    SpeakerHeaderContract to setOf(FactRef.Kind.Speaker),
    ConferenceContract to setOf(FactRef.Kind.Conference),
)

/** Every contract a UI may use: [FactContracts], and those that take the model's words. */
internal val AssistantContracts: Set<ConfettiContract> = FactContracts.keys + setOf(SectionContract, TitleContract, PromoContract)

/**
 * The app's data as the data model an assistant's UI is bound to. Beside the plain fields each
 * session or speaker has, for the basic components, is the dataset each contract draws it from, under
 * the contract's id.
 */
internal class AssistantFacts(private val facts: AssistantUi.Facts) {
    private val sessions = facts.sessions.associateBy { it.id }
    private val speakers = facts.speakers.associateBy { it.id }

    fun has(ref: FactRef): Boolean = when (ref.kind) {
        FactRef.Kind.Session -> ref.id in sessions
        FactRef.Kind.Speaker -> ref.id in speakers
        FactRef.Kind.Conference -> facts.conferenceName != null
    }

    /** What [contract] draws [ref] from; null when it isn't about that. */
    fun dataset(contract: ConfettiContract, ref: FactRef): JsonObject? {
        if (ref.kind !in FactContracts[contract].orEmpty()) return null
        val data: ContractData? = when (ref.kind) {
            FactRef.Kind.Session -> sessions[ref.id]?.let { session ->
                when (contract) {
                    ChatItemContract -> session.toChatItem("", isExpanded = false, onOpen = {}, onToggle = {}).toCard()
                    // Nothing in the chat bookmarks: the card leaves the button out.
                    SessionContract -> session.toSessionCard(now = null, isBookmarked = false).copy(bookmarkable = false)
                    SessionHeaderContract -> session.toSessionHeaderCard(roomLink = false)
                    BreakContract -> session.toBreakCard(now = null)
                    else -> null
                }
            }
            FactRef.Kind.Speaker -> speakers[ref.id]?.let { speaker ->
                when (contract) {
                    ChatItemContract -> speaker.toChatItem("", isExpanded = false, onOpen = {}, onToggle = {}).toCard()
                    SpeakerContract -> speaker.toSpeakerCard()
                    SpeakerHeaderContract -> speaker.toSpeakerHeaderCard()
                    else -> null
                }
            }
            FactRef.Kind.Conference -> facts.conferenceName?.let {
                ConferenceCard(name = it, dates = facts.conferenceDates.orEmpty(), location = facts.venue?.name)
            }
        }
        return data?.toJson()
    }

    /** The data model, with only the sessions and speakers in [refs], and the conference and its venue. */
    fun dataModel(refs: Set<FactRef>): JsonObject = buildJsonObject {
        fun each(kind: FactRef.Kind, fields: (String) -> JsonObject?) =
            JsonObject(refs.filter { it.kind == kind }.mapNotNull { ref -> fields(ref.id)?.let { ref.id to JsonObject(it + datasets(ref)) } }.toMap())
        put("sessions", each(FactRef.Kind.Session) { sessions[it]?.fields() })
        put("speakers", each(FactRef.Kind.Speaker) { speakers[it]?.fields() })
        put("conference", JsonObject(
            buildJsonObject {
                text("name", facts.conferenceName)
                text("dates", facts.conferenceDates)
            } + datasets(FactRef(FactRef.Kind.Conference, "")),
        ))
        put("venue", buildJsonObject {
            facts.venue?.let {
                text("name", it.name)
                text("address", it.address)
                text("description", it.description)
                text("image", it.imageUrl)
                text("floorPlan", it.floorPlanUrl)
            }
        })
    }

    private fun datasets(ref: FactRef): Map<String, JsonObject> =
        FactContracts.keys.mapNotNull { contract -> dataset(contract, ref)?.let { contract.datasetKey to it } }.toMap()

    private fun SessionDetails.fields() = buildJsonObject {
        text("title", title)
        text("time", detailsTimeString())
        text("room", room?.name)
        text("speakers", speakers.joinToString { it.sessionSpeakerDetails.name })
        text("tags", tags.joinToString())
        text("summary", toChatItem("", isExpanded = false, onOpen = {}, onToggle = {}).summary)
        text("description", sessionDescription)
        text("language", language)
        text("recording", recordingUrl)
        put("speakerList", JsonArray(speakers.map { speaker ->
            buildJsonObject {
                text("id", speaker.sessionSpeakerDetails.id)
                text("name", speaker.sessionSpeakerDetails.name)
                text("tagline", speaker.sessionSpeakerDetails.tagline)
            }
        }))
    }

    private fun SpeakerDetails.fields() = buildJsonObject {
        text("name", name)
        text("tagline", toSpeakerCard().tagline)
        text("city", city)
        text("photo", avatarUrl())
        text("bio", bio)
        text("summary", toChatItem("", isExpanded = false, onOpen = {}, onToggle = {}).summary)
        put("sessionList", JsonArray(sessions.map { buildJsonObject { text("id", it.id); text("title", it.title) } }))
        put("links", JsonArray(toSpeakerHeaderCard().socials.map { buildJsonObject { text("name", it.label); text("url", it.url) } }))
    }

    /** Blank rather than missing: a component bound to nothing waits for it for ever. */
    private fun JsonObjectBuilder.text(key: String, value: String?) = put(key, JsonPrimitive(value.orEmpty()))
}

/** Where [ConfettiContract]'s dataset is under a session, speaker or the conference. */
internal val ConfettiContract.datasetKey: String get() = "_" + id.substringAfter('/')

/** The contract's data for [ChatItemModel]. */
internal fun ChatItemModel.toCard() = ChatItemCard(
    title = title, time = time, detail = detail, person = isSpeaker, photoUrl = photoUrl, summary = summary, expanded = isExpanded,
)
