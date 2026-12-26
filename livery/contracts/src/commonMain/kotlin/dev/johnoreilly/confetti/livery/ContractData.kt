package dev.johnoreilly.confetti.livery

import kotlinx.serialization.json.JsonObject

/*
 * Typed data for the app-filled contracts: what a screen hands a slot, whichever side draws it.
 *
 * The app's own model (Apollo's generated `SessionDetails`, `SpeakerDetails`) can't implement an
 * interface we define, and it has fields no design should see (ids, abstracts, social links). So
 * each contract gets a plain data class, and the app *copies* into it with one mapping function per
 * model (see shared's ConferenceSlots.kt). That copy is the only place the app's model meets a
 * design:
 *
 * - the fields are the contract's non-theme inputs, so a design can't read anything else;
 * - [values] is where every value is trimmed to fit ([Input.fit]): an over-long value would fail
 *   binding and drop the whole slot to its fallback;
 * - ContractDataTest fails when the contract gains an input its data class doesn't fill.
 *
 * The native (fallback) composable can take the same class, so both arms of an experiment draw
 * the same data and an old composable can be deleted without touching the screen around it.
 */
sealed interface ContractData {
    val contract: ConfettiContract

    /** The values keyed by the contract's own inputs and lists, already fitted. */
    fun values(): Map<Field, Any>

    /** The JSON a slot binds: exactly what a template sees. */
    fun toJson(): JsonObject = contract.data(values())
}

private fun MutableMap<Field, Any>.putText(input: Input, value: String?) {
    value?.takeIf { it.isNotBlank() }?.let { put(input, input.fit(it)) }
}

/** `confetti/conference@1`. */
data class ConferenceCard(
    val name: String,
    val dates: String,
    val location: String? = null,
    val tagline: String? = null,
    val live: Boolean = false,
    val ticketsUrl: String? = null,
) : ContractData {
    override val contract get() = ConferenceContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = ConferenceContract
        put(c.name, c.name.fit(name))
        put(c.dates, c.dates.fit(dates))
        putText(c.location, location)
        putText(c.tagline, tagline)
        put(c.live, live)
        // Never trimmed: a cut URL goes somewhere else.
        ticketsUrl?.takeIf { it.length <= (c.ticketsUrl.maxLength ?: Int.MAX_VALUE) }?.let { put(c.ticketsUrl, it) }
    }
}

/**
 * A speaker of a [SessionCard]: what the card shows, and what tapping them sends back.
 * @property photoUrl only https binds; anything else draws the design's placeholder.
 */
data class SessionSpeaker(val id: String, val name: String, val photoUrl: String? = null)

/** `confetti/session@1`. */
data class SessionCard(
    val title: String,
    val speakers: String? = null,
    val room: String? = null,
    val time: String? = null,
    val tag: String? = null,
    val live: Boolean = false,
    val bookmarked: Boolean = false,
    /** Each its own tap target in a design (`openSpeaker`); [speakers] stays for older templates. */
    val speakerList: List<SessionSpeaker> = emptyList(),
    /** False where the app has no bookmarks (a TV display): the designs hide their bookmark button. */
    val bookmarkable: Boolean = true,
) : ContractData {
    override val contract get() = SessionContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = SessionContract
        put(c.title, c.title.fit(title))
        putText(c.speakers, speakers)
        // Ids are never trimmed (a cut id opens nobody); a speaker whose id doesn't fit is left out.
        val shown = speakerList.filter { it.name.isNotBlank() && it.id.length <= (c.speakerId.maxLength ?: Int.MAX_VALUE) }
            .take(c.speakerList.max)
        if (shown.isNotEmpty()) put(c.speakerList, shown.map { mapOf(c.speakerName to c.speakerName.fit(it.name), c.speakerId to it.id) })
        shown.forEachIndexed { i, speaker -> speaker.photoUrl?.takeIf { it.startsWith("https://") }?.let { put(c.photos[i], it) } }
        putText(c.room, room)
        putText(c.time, time)
        putText(c.tag, tag)
        put(c.live, live)
        put(c.bookmarked, bookmarked)
        // Only when off: the default (true) binds where it's absent, and a catalog downloaded
        // before minor 2 doesn't declare it, so sending it there would fail the binding.
        if (!bookmarkable) put(c.bookmarkable, false)
    }
}

/** `confetti/speaker@1`. */
data class SpeakerCard(
    val name: String,
    val tagline: String? = null,
    /** Only https binds (Livery PROTOCOL §6.1); anything else draws the design's placeholder. */
    val photoUrl: String? = null,
    val sessions: String? = null,
) : ContractData {
    override val contract get() = SpeakerContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = SpeakerContract
        put(c.name, c.name.fit(name))
        putText(c.tagline, tagline)
        photoUrl?.takeIf { it.startsWith("https://") }?.let { put(c.photo, it) }
        putText(c.sessions, sessions)
    }
}

/**
 * The first A/B test: Livery's conference designs against Confetti's own composables, the ones the
 * slots fall back to anyway. One switch for every conference, Remote Config's `livery_enabled`
 * (`true`: livery); run it as a Firebase A/B Testing experiment on that parameter. The app reads
 * the arm before drawing (`SduiArms`), so the native arm never loads Livery, and every event from
 * either arm carries `exp_sdui` with the same contract action names.
 */
object SduiExperiment {
    const val ID = "sdui"

    /** Confetti's own Compose UI: no Livery slot draws. */
    const val NATIVE = "native"

    /** The conference's Livery designs, falling back to the composables where there's no template. */
    const val LIVERY = "livery"

    val ARMS = listOf(NATIVE, LIVERY)

    /** The design id native-arm events carry, so analytics can split taps by who drew them. */
    const val NATIVE_DESIGN = "native"
}

/** `confetti/break@1`. */
data class BreakCard(
    val title: String,
    val room: String? = null,
    val time: String? = null,
    val coffee: Boolean = false,
    val social: Boolean = false,
    val live: Boolean = false,
) : ContractData {
    override val contract get() = BreakContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = BreakContract
        put(c.title, c.title.fit(title))
        putText(c.room, room)
        putText(c.time, time)
        put(c.coffee, coffee)
        put(c.social, social)
        put(c.live, live)
    }
}

/** `confetti/title@1`. */
data class TitleCard(val title: String) : ContractData {
    override val contract get() = TitleContract

    override fun values(): Map<Field, Any> = mapOf(TitleContract.title to TitleContract.title.fit(title))
}

/** A link of a [SpeakerHeaderCard]: what the header shows, and what tapping it sends back. */
data class SpeakerLink(val label: String, val url: String)

/** `confetti/speaker-header@1`. */
data class SpeakerHeaderCard(
    val name: String,
    val tagline: String? = null,
    /** Only https binds (Livery PROTOCOL §6.1); anything else draws the design's placeholder. */
    val photoUrl: String? = null,
    val socials: List<SpeakerLink> = emptyList(),
) : ContractData {
    override val contract get() = SpeakerHeaderContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = SpeakerHeaderContract
        put(c.name, c.name.fit(name))
        putText(c.tagline, tagline)
        photoUrl?.takeIf { it.startsWith("https://") }?.let { put(c.photo, it) }
        // A URL is never cut (it would go somewhere else): a link whose URL doesn't fit is left out.
        socials.filter { it.label.isNotBlank() && it.url.isNotBlank() && it.url.length <= (c.socialUrl.maxLength ?: Int.MAX_VALUE) }
            .take(c.socials.max)
            .map { mapOf(c.socialLabel to c.socialLabel.fit(it.label), c.socialUrl to it.url) }
            .takeIf { it.isNotEmpty() }
            ?.let { put(c.socials, it) }
    }
}

/** `confetti/session-header@1`. */
data class SessionHeaderCard(
    val title: String,
    val time: String,
    val room: String? = null,
    /** Whether tapping the room opens the venue map (`openRoom`). */
    val roomLink: Boolean = false,
) : ContractData {
    override val contract get() = SessionHeaderContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = SessionHeaderContract
        put(c.title, c.title.fit(title))
        put(c.time, c.time.fit(time))
        putText(c.room, room)
        // No room, nothing to tap.
        put(c.roomLink, roomLink && !room.isNullOrBlank())
    }
}

/** `confetti/section@1`. */
data class SectionCard(val title: String) : ContractData {
    override val contract get() = SectionContract

    override fun values(): Map<Field, Any> = mapOf(SectionContract.title to SectionContract.title.fit(title))
}

/** `confetti/chat-item@1`. */
data class ChatItemCard(
    val title: String,
    val time: String? = null,
    val detail: String? = null,
    /** A speaker, drawn with their photo. */
    val person: Boolean = false,
    /** Only https binds (Livery PROTOCOL §6.1); anything else draws the design's placeholder. */
    val photoUrl: String? = null,
    val summary: String? = null,
    val expanded: Boolean = false,
) : ContractData {
    override val contract get() = ChatItemContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = ChatItemContract
        put(c.title, c.title.fit(title))
        putText(c.time, time)
        putText(c.detail, detail)
        put(c.person, person)
        photoUrl?.takeIf { it.startsWith("https://") }?.let { put(c.photo, it) }
        putText(c.summary, summary)
        // Nothing to show, nothing expanded.
        put(c.expanded, expanded && !summary.isNullOrBlank())
    }
}

/** A session of a [NowNextCard]: its row, and its first speaker's photo. */
data class NowNextSession(
    val title: String,
    val room: String? = null,
    val speakers: String? = null,
    /**
     * The first speaker's photo as an image value: https, or an app image (`app:<key>`, which the
     * app's own loader draws, at the size the design asks). Anything else draws the placeholder.
     */
    val photo: String? = null,
)

/** `confetti/now-next@1`. */
data class NowNextCard(
    val label: String,
    val time: String,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /** The slot's start as a minute of the watch's day while it is ahead today there; null otherwise. */
    val startMinute: Int? = null,
    /** The slot's sessions, bookmarked first; past [NowNextContract.MAX_SESSIONS] they are counted in "more". */
    val sessions: List<NowNextSession> = emptyList(),
) : ContractData {
    override val contract get() = NowNextContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = NowNextContract
        put(c.label, c.label.fit(label))
        put(c.time, c.time.fit(time))
        put(c.hasPrevious, hasPrevious)
        put(c.hasNext, hasNext)
        put(c.startMinute, startMinute?.takeIf { it in 0 until 24 * 60 } ?: NowNextContract.NOT_TODAY)
        val shown = sessions.take(c.sessions.max)
        shown.takeIf { it.isNotEmpty() }?.let { rows ->
            put(c.sessions, rows.map { s ->
                buildMap<Input, Any> {
                    put(c.sessionTitle, c.sessionTitle.fit(s.title))
                    s.room?.takeIf { it.isNotBlank() }?.let { put(c.sessionRoom, c.sessionRoom.fit(it)) }
                    s.speakers?.takeIf { it.isNotBlank() }?.let { put(c.sessionSpeakers, c.sessionSpeakers.fit(it)) }
                }
            })
        }
        // Every photo is bound, a row with none (or none drawn) to the clear placeholder.
        c.photos.forEachIndexed { i, photo ->
            put(photo, shown.getOrNull(i)?.photo?.takeIf { it.startsWith("https://") || it.startsWith("app:") } ?: NowNextContract.NO_PHOTO)
        }
        (sessions.size - shown.size).takeIf { it > 0 }?.let { put(c.more, c.more.fit("+$it more")) }
    }
}

/** `confetti/countdown@1`. */
data class CountdownCard(val name: String, val value: String) : ContractData {
    override val contract get() = CountdownContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = CountdownContract
        put(c.name, c.name.fit(name))
        put(c.value, c.value.fit(value))
    }
}

/** `confetti/venue@1`. */
data class VenueCard(val name: String, val address: String? = null) : ContractData {
    override val contract get() = VenueContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = VenueContract
        put(c.name, c.name.fit(name))
        putText(c.address, address)
    }
}

/** `confetti/session-link@1`. */
data class SessionLinkCard(
    val conference: String,
    val title: String,
    val time: String,
    val room: String? = null,
    val speakers: List<String> = emptyList(),
    /** Only https binds (Livery PROTOCOL §6.1); anything else is left out. */
    val photoUrls: List<String> = emptyList(),
) : ContractData {
    override val contract get() = SessionLinkContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = SessionLinkContract
        put(c.conference, c.conference.fit(conference))
        put(c.title, c.title.fit(title))
        put(c.time, c.time.fit(time))
        putText(c.room, room)
        putText(c.speakers, speakers.joinToString(", "))
        val shown = photoUrls.filter { it.startsWith("https://") }.take(c.photos.size)
        put(c.photoCount, shown.size)
        shown.forEachIndexed { i, url -> put(c.photos[i], url) }
    }
}

/** A speaker of a [ScheduleCard]. */
data class ScheduleSpeaker(
    val id: String,
    val name: String,
    /** Only https binds (Livery PROTOCOL §6.1); anything else draws the design's placeholder. */
    val photoUrl: String? = null,
)

/** `confetti/schedule-card@1`. */
data class ScheduleCard(
    val title: String,
    /** Everyone: those past [ScheduleCardContract.MAX_SPEAKERS] are counted in "more". */
    val speakers: List<ScheduleSpeaker> = emptyList(),
    val bookmarked: Boolean = false,
    /** The track's colour as ARGB; null for a session without one. */
    val trackArgb: Int? = null,
) : ContractData {
    override val contract get() = ScheduleCardContract

    override fun values(): Map<Field, Any> = buildMap {
        val c = ScheduleCardContract
        put(c.title, c.title.fit(title))
        put(c.bookmarked, bookmarked)
        trackArgb?.let { put(c.track, "#" + it.toUInt().toString(16).padStart(8, '0')) }
        // Ids are never trimmed (a cut id opens nobody); a speaker whose id doesn't fit is left out.
        val known = speakers.filter { it.name.isNotBlank() && it.id.length <= (c.speakerId.maxLength ?: Int.MAX_VALUE) }
        val shown = known.take(c.speakers.max)
        if (shown.isNotEmpty()) put(c.speakers, shown.map { mapOf(c.speakerName to c.speakerName.fit(it.name), c.speakerId to it.id) })
        shown.forEachIndexed { i, speaker ->
            speaker.photoUrl?.takeIf { it.startsWith("https://") }?.let { put(c.photos[i], it) }
        }
        (known.size - shown.size).takeIf { it > 0 }?.let { put(c.more, "+$it") }
    }
}
