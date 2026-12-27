package dev.johnoreilly.confetti.livery

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/*
 * The contracts between Confetti and its conference designs, in one place.
 *
 * This file is the source of truth: catalog/contracts/<name>.json is generated from it, designs can
 * only read an input or emit an action that is declared here (they take these objects, not
 * strings), and the app builds its data with the same declarations. A rename here breaks the
 * designs and the app at compile time instead of shipping a blank field.
 *
 * Evolution follows Livery (PROTOCOL.md §4.3): within a major, only add optional inputs and actions
 * with `since` set to the new minor; anything else is a new major (a new object here).
 */

enum class InputType(val wire: String) { String("string"), Bool("bool"), Color("color"), Image("image"), Int("int") }

/** A key of a contract's dataset: an [Input] or a [ListSpec]. */
sealed interface Field {
    val name: kotlin.String
}

class Input(
    override val name: kotlin.String,
    val type: InputType,
    val required: Boolean = false,
    val maxLength: kotlin.Int? = null,
    val default: JsonElement? = null,
    val description: kotlin.String? = null,
    val since: kotlin.Int = 0,
) : Field

/**
 * A list of items, each with the same [item] fields (PROTOCOL §4.1): bound as `<name>.count` and
 * `<name>.<i>.<field>` for `i` from 0, at most [max] long. A template unrolls it, one row per index
 * it draws, each shown while its index is below the count. Its value in a dataset is a
 * `List<Map<Input, Any>>` keyed by [item]'s inputs.
 */
class ListSpec(
    override val name: kotlin.String,
    val max: kotlin.Int,
    val description: kotlin.String? = null,
    val since: kotlin.Int = 0,
) : Field {
    private val _item = linkedMapOf<kotlin.String, Input>()
    val item: Map<kotlin.String, Input> get() = _item

    fun string(name: kotlin.String, required: Boolean = false, maxLength: kotlin.Int, description: kotlin.String? = null) =
        Input(name, InputType.String, required, maxLength, description = description).also {
            check(name !in _item) { "${this.name} declares $name twice" }
            _item[name] = it
        }

    /** The value name a template reads for [field] of item [index]. */
    fun valueName(index: kotlin.Int, field: Input): kotlin.String {
        require(_item[field.name] === field) { "${field.name} is not a field of ${this.name}" }
        require(index in 0 until max) { "${this.name} has at most $max items" }
        return "${this.name}.$index.${field.name}"
    }

    /** The value name of the number of items bound. */
    val countName: kotlin.String get() = "$name.count"
}

/**
 * [value] cut to fit this input's `maxLength`, for app data that isn't under our control (a long
 * session title): binding refuses an over-long value, which would drop the whole slot to its
 * fallback, so the app trims first.
 */
fun Input.fit(value: String): String {
    val max = maxLength ?: return value
    return if (value.length <= max) value else value.take(max - 1).trimEnd() + "…"
}

class Action(
    val name: String,
    val kind: String,
    /** At most one string argument: the document sends it as `{"<arg>": "..."}` (or bare for `value`). */
    val arg: String? = null,
    val description: String? = null,
    val since: Int = 0,
)

enum class DataSource { App, Decision, Feed }

abstract class ConfettiContract(
    val id: String,
    val major: Int,
    val minor: Int,
    val displayName: String,
    val dataSource: DataSource,
    /** The contract's file name under catalog/contracts/. */
    val fileName: String,
) {
    private val _inputs = linkedMapOf<String, Input>()
    private val _lists = linkedMapOf<String, ListSpec>()
    private val _actions = linkedMapOf<String, Action>()
    val inputs: Map<String, Input> get() = _inputs
    val lists: Map<String, ListSpec> get() = _lists
    val actions: Map<String, Action> get() = _actions
    val ref: String get() = "$id@$major"

    protected fun string(name: String, required: Boolean = false, maxLength: Int, description: String? = null) =
        add(Input(name, InputType.String, required, maxLength, description = description))

    protected fun bool(name: String, default: Boolean = false, description: String? = null, since: Int = 0) =
        add(Input(name, InputType.Bool, default = JsonPrimitive(default), description = description, since = since)).also {
            check(since in 0..minor) { "$id input $name: since $since is not in 0..$minor" }
        }

    protected fun int(name: String, default: Int, description: String? = null) =
        add(Input(name, InputType.Int, default = JsonPrimitive(default), description = description))

    protected fun image(name: String, since: Int = 0, description: String? = null) =
        add(Input(name, InputType.Image, since = since, description = description))

    /** Drawn clear where the app sends none. */
    protected fun color(name: String, description: String? = null) =
        add(Input(name, InputType.Color, default = JsonPrimitive("#00000000"), description = description))

    protected fun action(name: String, kind: String, arg: String? = null, description: String? = null, since: Int = 0) =
        Action(name, kind, arg, description, since).also {
            check(since in 0..minor) { "$id action $name: since $since is not in 0..$minor" }
            _actions[name] = it
        }

    protected fun list(name: String, max: Int, description: String? = null, since: Int = 0, item: ListSpec.() -> Unit) =
        ListSpec(name, max, description, since).apply(item).also {
            check(it.name !in _inputs && it.name !in _lists) { "$id declares ${it.name} twice" }
            check(since in 0..minor) { "$id list $name: since $since is not in 0..$minor" }
            check(it.item.isNotEmpty()) { "$id list $name has no fields" }
            _lists[it.name] = it
        }

    private fun add(input: Input) = input.also {
        check(it.name !in _inputs) { "$id declares ${it.name} twice" }
        _inputs[it.name] = it
    }

    /** Example datasets: the picker's previews, the renders, and what an agent starts from. */
    abstract val examples: Map<String, Map<out Field, Any>>

    fun toJson(): JsonObject = buildJsonObject {
        put("id", id); put("major", major); put("minor", minor); put("title", displayName)
        put("dataSource", dataSource.name)
        putJsonObject("inputs") {
            inputs.values.forEach { i ->
                putJsonObject(i.name) {
                    put("type", i.type.wire)
                    if (i.required) put("required", true)
                    i.maxLength?.let { put("maxLength", it) }
                    i.default?.let { put("default", it) }
                    i.description?.let { put("description", it) }
                    if (i.since > 0) put("since", i.since)
                }
            }
        }
        if (lists.isNotEmpty()) putJsonObject("lists") {
            lists.values.forEach { l ->
                putJsonObject(l.name) {
                    putJsonObject("item") {
                        l.item.values.forEach { i ->
                            putJsonObject(i.name) {
                                put("type", i.type.wire)
                                if (i.required) put("required", true)
                                i.maxLength?.let { put("maxLength", it) }
                                i.description?.let { put("description", it) }
                            }
                        }
                    }
                    put("max", l.max)
                    l.description?.let { put("description", it) }
                    if (l.since > 0) put("since", l.since)
                }
            }
        }
        putJsonObject("actions") {
            actions.values.forEach { a ->
                putJsonObject(a.name) {
                    put("kind", a.kind)
                    a.arg?.let { arg -> putJsonObject("args") { putJsonObject(arg) { put("type", "string"); put("required", true) } } }
                    a.description?.let { put("description", it) }
                    if (a.since > 0) put("since", a.since)
                }
            }
        }
        putJsonObject("examples") { examples.forEach { (name, data) -> put(name, data(data)) } }
    }

    /**
     * A dataset for this contract, keyed by its own inputs and lists: what the app sends and binds.
     * A list's value is a `List<Map<Input, Any>>` keyed by its item's fields.
     */
    fun data(values: Map<out Field, Any>): JsonObject = buildJsonObject {
        values.forEach { (field, value) ->
            when (field) {
                is Input -> {
                    require(inputs[field.name] === field) { "${field.name} is not an input of $ref" }
                    put(field.name, primitive(field, value))
                }
                is ListSpec -> {
                    require(lists[field.name] === field) { "${field.name} is not a list of $ref" }
                    val items = value as? List<*> ?: error("${field.name}: a list's value is a List, not ${value::class}")
                    require(items.size <= field.max) { "${field.name}: ${items.size} items, at most ${field.max}" }
                    put(field.name, JsonArray(items.map { item ->
                        val fields = item as? Map<*, *> ?: error("${field.name}: an item is a Map, not $item")
                        buildJsonObject {
                            fields.forEach { (key, v) ->
                                val input = key as? Input ?: error("${field.name}: an item is keyed by its fields")
                                require(field.item[input.name] === input) { "${input.name} is not a field of ${field.name}" }
                                put(input.name, primitive(input, requireNotNull(v)))
                            }
                        }
                    }))
                }
            }
        }
    }

    private fun primitive(input: Input, value: Any): JsonPrimitive = when (value) {
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        else -> error("${input.name}: unsupported ${value::class}")
    }
}

/** The conference header: the top of the home screen, and a launcher widget's banner. */
object ConferenceContract : ConfettiContract("confetti/conference", 1, 0, "Conference header", DataSource.App, "conference") {
    val name = string("name", required = true, maxLength = 40)
    val dates = string("dates", required = true, maxLength = 32, description = "already formatted for the locale")
    val location = string("location", maxLength = 60)
    val tagline = string("tagline", maxLength = 90)
    val live = bool("live", description = "the conference is on today")
    val ticketsUrl = string("ticketsUrl", maxLength = 200)
    val tickets = action("tickets", "open-url", arg = "url")

    override val examples get() = mapOf(
        "default" to mapOf(name to "droidcon London", dates to "29–30 OCT 2026", location to "Business Design Centre, London",
            tagline to "The Android developer community, in person.", live to true, ticketsUrl to "https://london.droidcon.com"),
        "kotlinconf" to mapOf(name to "KotlinConf 2026", dates to "May 21–23, 2026", location to "Messe München, Munich",
            tagline to "The Kotlin conference, by JetBrains.", live to true, ticketsUrl to "https://kotlinconf.com"),
        // The base catalog's looks for some conferences (their designs' audiences), each drawn with its own.
        "devfest" to mapOf(name to "DevFest Lyon 2026", dates to "Oct 15–16, 2026", location to "Lyon",
            tagline to "Your local Google Developer Group's festival.", live to true, ticketsUrl to "https://gdg.community.dev"),
        "androidmakers" to mapOf(name to "Android Makers 2026", dates to "Apr 9–10, 2026", location to "Paris",
            tagline to "The Android conference in Paris, by droidcon.", live to true, ticketsUrl to "https://androidmakers.droidcon.com"),
        "long" to mapOf(name to "A conference name that is forty chars xx", dates to "Thirty-two characters of dates x",
            location to "A venue name that runs on for quite a while, sixty chars xx",
            tagline to "A tagline at its ninety character limit, to check that the header wraps and stays legibl",
            // With a tickets button too: a long venue must leave it room.
            ticketsUrl to "https://example.com/tickets"),
    )
}

/** One session: agenda rows, bookmarks, the "next up" widget and tile. */
object SessionContract : ConfettiContract("confetti/session", 1, 3, "Session card", DataSource.App, "session") {
    val title = string("title", required = true, maxLength = 120)
    val speakers = string("speakers", maxLength = 80, description = "names, comma separated; for templates before minor 1, which read speakerList")
    val room = string("room", maxLength = 30)
    val time = string("time", maxLength = 20, description = "already formatted, e.g. 10:30 – 11:10")
    val tag = string("tag", maxLength = 24)
    val live = bool("live")
    val bookmarked = bool("bookmarked")

    /**
     * Whether the app can bookmark here: false on a TV display, which has no bookmarks, so a design
     * hides its bookmark button. Apps before minor 2 don't send it, and keep the button.
     */
    val bookmarkable = bool("bookmarkable", default = true, since = 2, description = "false where the app has no bookmarks (a TV display): hide the bookmark button")
    val open = action("open", "app:open-session")
    val bookmark = action("bookmark", "app:toggle-bookmark")

    /** The speakers, each its own tap target: a design unrolls up to [MAX_SPEAKERS] of them. */
    val speakerList = list("speakerList", max = MAX_SPEAKERS, since = 1, description = "the speakers, in billing order") {
        string("name", required = true, maxLength = 40)
        string("id", required = true, maxLength = 64, description = "what openSpeaker sends back")
    }
    val speakerName = speakerList.item.getValue("name")
    val speakerId = speakerList.item.getValue("id")

    /** One speaker tapped: the item's `id`. */
    val openSpeaker = action("openSpeaker", "app:open-speaker", arg = "id", since = 1)

    /** Each speaker's photo: an image is a top-level input, so one each, `photo0` for `speakerList.0`. */
    val photos = List(MAX_SPEAKERS) { image("photo$it", since = 3, description = "speakerList.$it") }

    const val MAX_SPEAKERS = 4

    private fun people(vararg names: String) = names.mapIndexed { i, n -> mapOf(speakerName to n, speakerId to "speaker-${i + 1}") }

    override val examples get() = mapOf(
        "default" to mapOf(title to "Building adaptive apps with Compose", speakers to "Jane Doe, John Smith", room to "Hall 1",
            time to "10:30 – 11:10", tag to "compose", live to true, bookmarked to true,
            speakerList to people("Jane Doe", "John Smith")),
        "kotlinconf" to mapOf(title to "What's new in Kotlin 2.4", speakers to "Alex Kotlin", room to "Auditorium",
            time to "09:00 – 09:45", tag to "language", live to true, bookmarked to false,
            speakerList to people("Alex Kotlin")),
        "devfest" to mapOf(title to "Gemini in your Android app", speakers to "Sam Rivera", room to "Amphi A",
            time to "14:00 – 14:40", tag to "AI", live to true, bookmarked to true, speakerList to people("Sam Rivera")),
        "androidmakers" to mapOf(title to "Edge-to-edge, for real this time", speakers to "Camille Martin", room to "Moebius",
            time to "11:00 – 11:40", tag to "UI", live to false, bookmarked to true, speakerList to people("Camille Martin")),
        "long" to mapOf(title to "A very long session title that keeps going to check how the card wraps at two lines and then ellipsizes the rest",
            speakers to "Speaker One, Speaker Two, Speaker Three, Speaker Four", room to "Room with a long name",
            time to "10:30 – 11:10", tag to "multiplatform",
            speakerList to people("A speaker name at forty characters long", "Speaker Two", "Speaker Three", "Speaker Four")),
        // A TV display's card: nothing to bookmark, so no bookmark button.
        "no-bookmarks" to mapOf(title to "Building adaptive apps with Compose", speakers to "Jane Doe, John Smith", room to "Hall 1",
            time to "10:30 – 11:10", tag to "compose", live to true, bookmarkable to false,
            speakerList to people("Jane Doe", "John Smith")),
    )
}

object SpeakerContract : ConfettiContract("confetti/speaker", 1, 0, "Speaker card", DataSource.App, "speaker") {
    val name = string("name", required = true, maxLength = 60)
    val tagline = string("tagline", maxLength = 80, description = "job title and company")
    val photo = image("photo")
    val sessions = string("sessions", maxLength = 20, description = "already formatted, e.g. 2 sessions")
    val open = action("open", "app:open-speaker")

    override val examples get() = mapOf(
        "default" to mapOf(name to "Jane Doe", tagline to "Android GDE · Acme", sessions to "2 sessions"),
        "kotlinconf" to mapOf(name to "Alex Kotlin", tagline to "Kotlin team · JetBrains", sessions to "Keynote"),
        "devfest" to mapOf(name to "Sam Rivera", tagline to "GDE, Android · Studio Nord", sessions to "1 session"),
        "androidmakers" to mapOf(name to "Camille Martin", tagline to "Android engineer · Atelier", sessions to "2 sessions"),
        // John O'Reilly, who started Confetti: his own card's example (the catalog's `*-speaker-creator`).
        "creator" to mapOf(name to "John O'Reilly", tagline to "Creator of Confetti", sessions to "1 session"),
        // Every input at its limit: the renders check the card still fits.
        "long" to mapOf(name to "A speaker name that runs to sixty characters, just to check!", tagline to
            "A job title and a company name that wraps over two lines and keeps on going on.",
            sessions to "Twenty-char sessions"),
    )
}

/** Promotions and growth: placements on the home feed, the agenda and the speaker page. */
object PromoContract : ConfettiContract("confetti/promo", 1, 0, "Conference promotion", DataSource.Decision, "promo") {
    val eyebrow = string("eyebrow", maxLength = 20)
    val headline = string("headline", required = true, maxLength = 48)
    val body = string("body", maxLength = 120)
    val cta = string("cta", required = true, maxLength = 20)
    val url = string("url", required = true, maxLength = 200)
    val ctaAction = action("cta", "open-url", arg = "url")
    val dismiss = action("dismiss", "dismiss")

    override val examples get() = mapOf(
        "default" to mapOf(eyebrow to "TONIGHT", headline to "Community party at 7pm",
            body to "Drinks, demos and the famous droidcon quiz. Badge required.", cta to "SEE DETAILS", url to "https://london.droidcon.com"),
        "kotlinconf" to mapOf(eyebrow to "Workshops", headline to "Hands-on Compose Multiplatform",
            body to "A full-day workshop the day before the conference. 12 seats left.", cta to "Book a seat", url to "https://kotlinconf.com/workshops"),
        "devfest" to mapOf(eyebrow to "Codelabs", headline to "Build with Gemini, hands on",
            body to "Bring your laptop: codelabs run all afternoon in room B.", cta to "See codelabs", url to "https://gdg.community.dev"),
        "androidmakers" to mapOf(eyebrow to "Tonight", headline to "Makers party on the rooftop",
            body to "Drinks and demos after the last talk. Badge required.", cta to "See details", url to "https://androidmakers.droidcon.com"),
        "long" to mapOf(eyebrow to "Twenty chars eyebrow", headline to "A headline that runs to forty-eight characters x",
            body to "A body that runs on for all of the one hundred and twenty characters it may use, to check that the whole promotion fits.",
            cta to "Twenty-char CTA text", url to "https://kotlinconf.com/workshops"),
    )
}

/**
 * A break in the agenda: coffee, lunch, registration, the party. Not a talk, so nothing to open or
 * bookmark: no actions, as Confetti's own row has none.
 */
object BreakContract : ConfettiContract("confetti/break", 1, 0, "Agenda break", DataSource.App, "break") {
    val title = string("title", required = true, maxLength = 60)
    val room = string("room", maxLength = 30)
    val time = string("time", maxLength = 20, description = "already formatted, e.g. 10:30 – 11:10")
    val coffee = bool("coffee", description = "a break between talks (coffee, lunch)")
    val social = bool("social", description = "a party or reception; neither flag is an information item, e.g. registration")
    val live = bool("live")

    override val examples get() = mapOf(
        "default" to mapOf(title to "Coffee break", room to "Foyer", time to "10:30 – 11:00", coffee to true, live to true),
        "kotlinconf" to mapOf(title to "Break", room to "Keynote, Room 14", time to "10:00 – 10:15", coffee to true),
        "devfest" to mapOf(title to "Lunch", room to "Hall", time to "12:30 – 13:30", coffee to true),
        "androidmakers" to mapOf(title to "Coffee break", room to "Foyer", time to "10:40 – 11:00", coffee to true),
        "social" to mapOf(title to "Conference party", room to "Main hall", time to "19:00 – 23:00", social to true),
        "long" to mapOf(title to "Registration and badge pickup, with breakfast at the door xx",
            room to "Room with a long name x", time to "07:30 – 09:00"),
    )
}

/** The top bar's title on a conference's screens: the conference's name on its agenda, a tab's name elsewhere. */
object TitleContract : ConfettiContract("confetti/title", 1, 0, "Top bar title", DataSource.App, "title") {
    val title = string("title", required = true, maxLength = 40)

    override val examples get() = mapOf(
        "default" to mapOf(title to "droidcon London 2026"),
        "kotlinconf" to mapOf(title to "KotlinConf 2026"),
        "devfest" to mapOf(title to "DevFest Lyon 2026"),
        "androidmakers" to mapOf(title to "Android Makers 2026"),
        "long" to mapOf(title to "A conference name that is forty chars xx"),
    )
}

/**
 * The top of a speaker's page: photo, name, tagline and social links. Their bio and talks stay
 * Confetti's own, under it: long text is for the platform, not a fixed-height document.
 */
object SpeakerHeaderContract : ConfettiContract("confetti/speaker-header", 1, 0, "Speaker page header", DataSource.App, "speaker-header") {
    val name = string("name", required = true, maxLength = 60)
    val tagline = string("tagline", maxLength = 80, description = "job title and company")
    val photo = image("photo")
    val openPhoto = action("openPhoto", "app:open-photo", description = "the photo, full screen")

    /** Their links, each its own tap target: a design unrolls up to [MAX_SOCIALS] of them. */
    val socials = list("socials", max = MAX_SOCIALS, description = "the speaker's links, in the order they gave them") {
        string("label", required = true, maxLength = 12, description = "already a display name, e.g. GitHub")
        string("url", required = true, maxLength = 200, description = "what openSocial sends back")
    }
    val socialLabel = socials.item.getValue("label")
    val socialUrl = socials.item.getValue("url")

    /**
     * One link tapped: its `url`. An app action, not `open-url`: a speaker's links go to any host,
     * and the app opens them as it does from its own page.
     */
    val openSocial = action("openSocial", "app:open-social", arg = "url")

    const val MAX_SOCIALS = 6

    override val examples get() = mapOf(
        "default" to mapOf(name to "Jane Doe", tagline to "Android GDE · Acme", socials to listOf(
            mapOf(socialLabel to "GitHub", socialUrl to "https://github.com/janedoe"),
            mapOf(socialLabel to "LinkedIn", socialUrl to "https://www.linkedin.com/in/janedoe"),
        )),
        "kotlinconf" to mapOf(name to "Alex Kotlin", tagline to "Kotlin team · JetBrains", socials to listOf(
            mapOf(socialLabel to "Web", socialUrl to "https://kotlinlang.org"),
        )),
        "devfest" to mapOf(name to "Sam Rivera", tagline to "GDE, Android · Studio Nord", socials to listOf(
            mapOf(socialLabel to "GitHub", socialUrl to "https://github.com"),
            mapOf(socialLabel to "Web", socialUrl to "https://developers.google.com"),
        )),
        "androidmakers" to mapOf(name to "Camille Martin", tagline to "Android engineer · Atelier", socials to listOf(
            mapOf(socialLabel to "Bluesky", socialUrl to "https://bsky.app"),
            mapOf(socialLabel to "GitHub", socialUrl to "https://github.com"),
        )),
        "long" to mapOf(name to "A speaker name that runs to sixty characters, just to check!", tagline to
            "A job title and a company name that wraps over two lines and keeps on going on.",
            socials to List(MAX_SOCIALS) { mapOf(socialLabel to "Twelve ch #${it + 1}", socialUrl to "https://example.com/$it") }),
    )
}

/**
 * The top of a session's page: title, when and where. The description, tags, speakers and
 * recording stay Confetti's own, under it. A design for one track or format is picked by the
 * session's tags, as the session card's is.
 */
object SessionHeaderContract : ConfettiContract("confetti/session-header", 1, 0, "Session page header", DataSource.App, "session-header") {
    val title = string("title", required = true, maxLength = 120)
    val time = string("time", required = true, maxLength = 32, description = "already formatted, e.g. Apr 13 14:00 - 14:40")
    val room = string("room", maxLength = 30)
    val roomLink = bool("roomLink", description = "the room opens the venue map: draw it as a link")
    val openRoom = action("openRoom", "app:open-room", description = "the venue map, at the room")

    override val examples get() = mapOf(
        "default" to mapOf(title to "Building adaptive apps with Compose", time to "Oct 29 10:30 - 11:10", room to "Hall 1", roomLink to true),
        "kotlinconf" to mapOf(title to "What's new in Kotlin 2.4", time to "May 21 09:00 - 09:45", room to "Auditorium"),
        "devfest" to mapOf(title to "Gemini in your Android app", time to "Oct 15 14:00 - 14:40", room to "Amphi A", roomLink to true),
        "androidmakers" to mapOf(title to "Edge-to-edge, for real this time", time to "Apr 9 11:00 - 11:40", room to "Moebius", roomLink to true),
        "long" to mapOf(title to "A very long session title that keeps going to check how the header wraps at three lines and then ellipsizes it, at 120",
            time to "Thirty-two characters of time xx", room to "A room with a thirty-char name", roomLink to true),
    )
}

/**
 * A list's or a page's section header: a time in the agenda and bookmarks, "Speakers" or
 * "Sessions" in search and on the detail pages. Sticky in a list, so a design paints its own
 * background. No icon: Confetti's are vectors a document can't draw, so a design picks its own mark.
 */
object SectionContract : ConfettiContract("confetti/section", 1, 0, "Section header", DataSource.App, "section") {
    val title = string("title", required = true, maxLength = 40, description = "already formatted, e.g. 10:30 or Speakers")

    override val examples get() = mapOf(
        "default" to mapOf(title to "10:30"),
        "kotlinconf" to mapOf(title to "Speakers"),
        "devfest" to mapOf(title to "14:00"),
        "androidmakers" to mapOf(title to "11:00"),
        "long" to mapOf(title to "A section title at its forty-char limit!"),
    )
}

/**
 * The Wear "Now & Next" widget: one time slot of the agenda (the one on now, unless the user has
 * stepped back or forward), its sessions bookmarked first, with a speaker's photo each. A widget's
 * taps carry no argument the document builds, so each row has its own `open<n>` action and the
 * steps are two actions; the app knows which sessions it bound.
 */
object NowNextContract : ConfettiContract("confetti/now-next", 1, 0, "Now & Next", DataSource.App, "now-next") {
    val label = string("label", required = true, maxLength = 12, description = "how the slot relates to now: Now, Next, Earlier or Later")
    val time = string("time", required = true, maxLength = 20, description = "the slot's start, already formatted, e.g. 10:30")
    val hasPrevious = bool("canStepBack", description = "there is an earlier slot to step back to")
    val hasNext = bool("canStepForward", description = "there is a later slot to step forward to")
    val more = string("more", maxLength = 16, description = "the sessions not drawn, already formatted, e.g. +2 more")

    /**
     * The slot's start as a minute of the watch's own day, while it is still ahead and later today
     * there: a design counts down to it from the watch's clock ("in 12 min"), so the widget needn't
     * be redrawn every minute. [NOT_TODAY] when it has started or isn't today on the watch.
     */
    val startMinute = int("startMinute", default = NOT_TODAY,
        description = "the slot's start as a minute of the watch's day (0-1439) while it is ahead today there, else -1")

    /** The slot's sessions, bookmarked first: a design draws as many as fit, up to [MAX_SESSIONS]. */
    val sessions = list("sessions", max = MAX_SESSIONS, description = "bookmarked first, then by room") {
        string("title", required = true, maxLength = 120, description = "a bookmarked session's starts with ★")
        string("room", maxLength = 30)
        string("speakers", maxLength = 80, description = "names, comma separated")
    }
    val sessionTitle = sessions.item.getValue("title")
    val sessionRoom = sessions.item.getValue("room")
    val sessionSpeakers = sessions.item.getValue("speakers")

    /** Each session's first speaker's photo (or [NO_PHOTO]): an image is a top-level input, so one per row. */
    val photos = List(MAX_SESSIONS) { image("photo$it", description = "the first speaker of sessions.$it") }

    val previous = action("previous", "app:previous-slot", description = "the slot before this one")
    val next = action("next", "app:next-slot", description = "the slot after this one")
    val agenda = action("agenda", "app:open-agenda", description = "the day's agenda, at this slot")
    val open = List(MAX_SESSIONS) { action("open$it", "app:open-session", description = "sessions.$it") }

    const val MAX_SESSIONS = 3

    /** [startMinute] when there is nothing to count down to. */
    const val NOT_TODAY = -1

    /**
     * What a photo with no picture is bound to: a widget falls back whole when an image it reads
     * has no value, so every photo is bound, and the app's image loader draws this one clear (the
     * design's placeholder behind it shows).
     */
    const val NO_PHOTO = "app:no-photo"

    private fun row(title: String, room: String, speakers: String) =
        mapOf(sessionTitle to title, sessionRoom to room, sessionSpeakers to speakers)

    override val examples get() = mapOf(
        "default" to mapOf(label to "Now", time to "10:30", hasPrevious to true, hasNext to true, more to "+2 more",
            sessions to listOf(
                row("★ Building adaptive apps with Compose", "Hall 1", "Jane Doe"),
                row("Testing coroutines without tears", "Hall 2", "John Smith"),
                row("Gradle builds at scale", "Room 3", "Ana Lima"),
            )),
        "kotlinconf" to mapOf(label to "Next", time to "11:15", startMinute to 675, hasPrevious to true, hasNext to true,
            sessions to listOf(
                row("★ What's new in Kotlin 2.4", "Auditorium", "Alex Kotlin"),
                row("Compose Multiplatform on iOS", "Room 14", "Sam Jet"),
            )),
        "long" to mapOf(label to "Earlier", time to "Twenty characters xx", hasNext to true, more to "+12 more",
            sessions to List(MAX_SESSIONS) {
                row("A very long session title that keeps going to check how the row ellipsizes the rest of it, at its limit #$it",
                    "Room with a long name x", "Speaker One, Speaker Two, Speaker Three")
            }),
    )
}

/** The Wear countdown widget: days until the conference, or which day of it this is. */
object CountdownContract : ConfettiContract("confetti/countdown", 1, 0, "Conference countdown", DataSource.App, "countdown") {
    val name = string("name", required = true, maxLength = 40)
    val value = string("value", required = true, maxLength = 24, description = "already formatted, e.g. in 12 days or Day 2 of 3")
    val open = action("open", "app:open-conference")

    override val examples get() = mapOf(
        "default" to mapOf(name to "droidcon London", value to "in 12 days"),
        "kotlinconf" to mapOf(name to "KotlinConf 2026", value to "Day 2 of 3"),
        "long" to mapOf(name to "A conference name that is forty chars xx", value to "Twenty-four chars of day"),
    )
}

/** The Wear venue widget: where the conference is, and directions there. */
object VenueContract : ConfettiContract("confetti/venue", 1, 0, "Conference venue", DataSource.App, "venue") {
    val name = string("name", required = true, maxLength = 60)
    val address = string("address", maxLength = 120)
    val directions = action("directions", "app:directions", description = "the watch's maps app, at the venue")

    override val examples get() = mapOf(
        "default" to mapOf(name to "Business Design Centre", address to "52 Upper Street, London N1 0QH"),
        "kotlinconf" to mapOf(name to "Messe München", address to "Am Messesee, 81829 München"),
        "long" to mapOf(name to "A venue name that runs on for quite a while, sixty chars xx",
            address to "An address that runs to the full one hundred and twenty characters it may use, over three lines on a watch, at most!"),
    )
}

/**
 * A session or a speaker under an answer in the assistant's chat: the conference's own card, made
 * small. The answer comes first, so a design is a line or two and takes no more room than that.
 * [toggle] shows and hides [summary] in place; the rest of the card opens the page.
 */
object ChatItemContract : ConfettiContract("confetti/chat-item", 1, 0, "Chat item", DataSource.App, "chat-item") {
    val title = string("title", required = true, maxLength = 120, description = "a session's title or a speaker's name")
    val time = string("time", maxLength = 32, description = "a session's time, already formatted, e.g. Apr 13 14:00 - 14:40; blank for a speaker")
    val detail = string("detail", maxLength = 80, description = "a session's room, or a speaker's job title and company")
    val person = bool("person", description = "a speaker: draw the photo")
    val photo = image("photo", description = "a speaker's photo")
    val summary = string("summary", maxLength = 400, description = "the first paragraph of the session's description or the speaker's bio; blank: nothing to expand")
    val expanded = bool("expanded", description = "the summary is showing")
    val open = action("open", "app:open-chat-item", description = "the session's or speaker's page")
    val toggle = action("toggle", "app:toggle-chat-item", description = "show or hide the summary")

    override val examples get() = mapOf(
        "default" to mapOf(title to "Building adaptive apps with Compose", time to "Oct 29 10:30 - 11:10", detail to "Hall 1",
            summary to "One layout for phones, foldables and tablets: how the adaptive APIs choose panes, and what to do when they choose wrong.", expanded to true),
        "kotlinconf" to mapOf(title to "What's new in Kotlin 2.4", time to "May 21 09:00 - 09:45", detail to "Auditorium",
            summary to "The language features that are now stable, the ones to try next, and what the compiler does faster.", expanded to true),
        "devfest" to mapOf(title to "Gemini in your Android app", time to "Oct 15 14:00 - 14:40", detail to "Amphi A",
            summary to "From a first prompt to a feature people use every day, with the parts that were harder than they looked.", expanded to true),
        "androidmakers" to mapOf(title to "Edge-to-edge, for real this time", time to "Apr 9 11:00 - 11:40", detail to "Moebius",
            summary to "Insets, keyboards and cutouts: what the framework does for you now, and what is still yours to do.", expanded to true),
        "speaker" to mapOf(title to "Jane Doe", detail to "Android GDE · Acme", person to true, summary to "Jane builds design systems and writes about Compose."),
        // Nothing to expand.
        "no-summary" to mapOf(title to "Building adaptive apps with Compose", time to "Oct 29 10:30 - 11:10", detail to "Hall 1"),
        "long" to mapOf(title to "A very long session title that keeps going to check how the card wraps at two lines and then ellipsizes the rest of it",
            time to "Sep 21 14:50 - 15:05", detail to "A room with a name so long that the line has to be cut before the arrow",
            summary to "A first paragraph at its limit. ".repeat(12) + "It ends here.", expanded to true),
    )
}

/**
 * A session in the schedule grid (rooms across, time down): the grid's column says the room and its
 * place says the time, so the card is the title and the speakers, each a small card of their own. It
 * fills the box the grid gives it, as tall as the session is long, so a design has a template per
 * height (its target's size) rather than one that is cut.
 */
object ScheduleCardContract : ConfettiContract("confetti/schedule-card", 1, 0, "Schedule card", DataSource.App, "schedule-card") {
    val title = string("title", required = true, maxLength = 120)
    val bookmarked = bool("bookmarked")
    val track = color("trackColor", description = "the session's track, as the schedule's filter colours it; clear for none")
    val more = string("more", maxLength = 8, description = "the speakers past the last one bound, already formatted, e.g. +2")

    /** The speakers, each a tap target: a design draws as many as fit, up to [MAX_SPEAKERS]. */
    val speakers = list("speakers", max = MAX_SPEAKERS, description = "the speakers, in billing order") {
        string("name", required = true, maxLength = 40)
        string("id", required = true, maxLength = 64, description = "what openSpeaker sends back")
    }
    val speakerName = speakers.item.getValue("name")
    val speakerId = speakers.item.getValue("id")

    /** Each speaker's photo: an image is a top-level input, so one per speaker. */
    val photos = List(MAX_SPEAKERS) { image("photo$it", description = "speakers.$it") }

    val open = action("open", "app:open-session")
    val openSpeaker = action("openSpeaker", "app:open-speaker", arg = "id")

    const val MAX_SPEAKERS = 2

    private fun people(vararg names: String) = names.mapIndexed { i, n -> mapOf(speakerName to n, speakerId to "speaker-${i + 1}") }

    override val examples get() = mapOf(
        "default" to mapOf(title to "Building adaptive apps with Compose", bookmarked to true, speakers to people("Jane Doe", "John Smith")),
        "kotlinconf" to mapOf(title to "What's new in Kotlin 2.4", speakers to people("Alex Kotlin")),
        "devfest" to mapOf(title to "Gemini in your Android app", bookmarked to true, speakers to people("Sam Rivera")),
        "androidmakers" to mapOf(title to "Edge-to-edge, for real this time", speakers to people("Camille Martin")),
        "track" to mapOf(title to "Testing coroutines without tears", track to "#FF1A73E8", speakers to people("John Smith")),
        // Nobody to show: a break, or a session whose speakers aren't announced.
        "no-speakers" to mapOf(title to "Registration and coffee"),
        "long" to mapOf(title to "A very long session title that keeps going to check how the card wraps at its last line and then ellipsizes the rest",
            bookmarked to true, track to "#FF1A73E8", more to "+4", speakers to people("A speaker name at forty characters long", "Another speaker name, forty characters l")),
    )
}

/**
 * The picture a chat or a social site shows for a shared session link (the page's `og:image`),
 * 1200 × 630 pixels, the size one is shown large at everywhere. Drawn by the backend (`LinkImages` in
 * `livery/link-images`), never by the app, so it has no actions: the whole preview is the link.
 */
object SessionLinkContract : ConfettiContract("confetti/session-link", 1, 0, "Session link preview", DataSource.App, "session-link") {
    val conference = string("conference", required = true, maxLength = 40)
    val title = string("title", required = true, maxLength = 120)
    val time = string("time", required = true, maxLength = 32, description = "already formatted, e.g. Thu 29 Oct, 10:30–11:10")
    val room = string("room", maxLength = 30)
    val speakers = string("speakers", maxLength = 90, description = "names, comma separated")
    val photoCount = int("photoCount", default = 0, description = "how many of photo0.. are bound: a design draws that many")

    /** The first speakers' photos: an image is a top-level input, so one each. */
    val photos = List(MAX_PHOTOS) { image("photo$it", description = "speaker $it") }

    const val MAX_PHOTOS = 3

    const val WIDTH_DP = 600
    const val HEIGHT_DP = 315
    const val DENSITY = 2f

    override val examples get() = mapOf(
        "default" to mapOf(conference to "droidcon London 2026", title to "Building adaptive apps with Compose", time to "Thu 29 Oct, 10:30–11:10",
            room to "Hall 1", speakers to "Jane Doe, John Smith", photoCount to 2),
        "kotlinconf" to mapOf(conference to "KotlinConf 2026", title to "What's new in Kotlin 2.4", time to "Thu 21 May, 09:00–09:45",
            room to "Auditorium", speakers to "Alex Kotlin", photoCount to 1),
        "devfest" to mapOf(conference to "DevFest Lyon 2026", title to "Gemini in your Android app", time to "Thu 15 Oct, 14:00–14:40",
            room to "Amphi A", speakers to "Sam Rivera", photoCount to 1),
        "androidmakers" to mapOf(conference to "Android Makers 2026", title to "Edge-to-edge, for real this time", time to "Thu 9 Apr, 11:00–11:40",
            room to "Moebius", speakers to "Camille Martin", photoCount to 1),
        // Nobody's photo, and no room yet.
        "no-photos" to mapOf(conference to "droidcon London 2026", title to "Lightning talks", time to "Thu 29 Oct, 16:00–17:00"),
        "long" to mapOf(conference to "A conference name that is forty chars xx",
            title to "A very long session title that keeps going to check how the picture wraps at three lines and then ellipsizes, at 120",
            time to "Thirty-two characters of time xx", room to "A room with a thirty-char name",
            speakers to "A speaker with a long name, Another speaker, A third speaker, And a fourth one, to ninety", photoCount to MAX_PHOTOS),
    )
}

val AllContracts: List<ConfettiContract> = listOf(
    ConferenceContract, SessionContract, SpeakerContract, PromoContract, BreakContract, TitleContract,
    SpeakerHeaderContract, SessionHeaderContract, SectionContract, NowNextContract, CountdownContract, VenueContract,
    ChatItemContract, SessionLinkContract, ScheduleCardContract,
)

/**
 * Which design family a conference is drawn in: the `series` tag every design carries, and what
 * the app asks for (`TemplateQuery.tags`). A conference with no series keeps Confetti's own UI.
 */
object ConferenceSeries {
    const val TAG = "series"

    private val prefixes = listOf("droidcon" to "droidcon", "kotlinconf" to "kotlinconf")

    /** Every conference series that can have designs of its own: one Livery catalog each (`catalogs/<series>/`). */
    val ALL: List<String> = prefixes.map { it.second }.distinct()

    /**
     * The base catalog (`catalogs/confetti/`): Confetti's own look, drawn by Livery, for every
     * conference without a catalog of its own.
     */
    const val BASE: String = "confetti"

    /** The catalog a conference draws from: its series', when there is one, else [BASE]. */
    fun catalogFor(conferenceId: String, available: Set<String>): String =
        of(conferenceId)?.takeIf { it in available } ?: BASE

    fun of(conferenceId: String): String? =
        prefixes.firstOrNull { (prefix, _) -> conferenceId.startsWith(prefix) }?.second

    /** The query fact naming the conference a slot draws for (`droidconlondon2026`). */
    const val CONFERENCE_FACT = "conference"

    /**
     * What every slot tells Livery about where it draws, as query facts (PROTOCOL §2.3): a design
     * with an audience (`conference=devfest*`, `conference=droidcon*2026`) is picked only where they
     * match, ahead of the catalog's design for everyone. So a conference, a year of one or a whole
     * family of them gets its own look as a design alone, with no change here.
     */
    fun facts(conferenceId: String, form: String? = null): Map<String, String> =
        mapOf(CONFERENCE_FACT to conferenceId) + form?.let { mapOf(FORM_FACT to it) }.orEmpty()

    /**
     * The query fact naming the device's form factor: [PHONE], [TABLET], [WATCH], [TV] or [CAR]. A
     * design with an audience of `form=tablet` is picked only on a tablet, ahead of the one for
     * everyone: a layout for a form factor is a design, not app code.
     */
    const val FORM_FACT = "form"
    const val PHONE = "phone"
    const val TABLET = "tablet"
    const val WATCH = "watch"
    const val TV = "tv"
    const val CAR = "car"

    /**
     * The tag a speaker's slots ask for first (`speaker=<id>`), as a session's ask for
     * `session=<id>`: a card made for one speaker is a design tagged with their id.
     */
    const val SPEAKER_TAG = "speaker"

    /** The Livery segment a placement targets a conference's attendees with. */
    fun segment(conferenceId: String): String = "conference:$conferenceId"

    /** The theme pack for a series in the app's current mode: `droidcon-light`, `kotlinconf-dark`. */
    fun themePack(series: String, dark: Boolean): String = "$series-${if (dark) "dark" else "light"}"
}
