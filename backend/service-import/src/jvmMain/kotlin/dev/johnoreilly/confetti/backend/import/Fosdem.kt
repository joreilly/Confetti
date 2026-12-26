@file:OptIn(ExperimentalTime::class)

package dev.johnoreilly.confetti.backend.import

import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import dev.johnoreilly.confetti.backend.datastore.DConfig
import dev.johnoreilly.confetti.backend.datastore.DRoom
import dev.johnoreilly.confetti.backend.datastore.DSession
import dev.johnoreilly.confetti.backend.datastore.DSpeaker
import dev.johnoreilly.confetti.backend.datastore.DTrack
import dev.johnoreilly.confetti.backend.datastore.DVenue
import dev.johnoreilly.confetti.backend.datastore.DataStore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import net.mbonnin.bare.graphql.asString
import org.jsoup.Jsoup
import xoxo.XmlElement
import xoxo.toXmlDocument
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

object Fosdem {
    /**
     * Imports the schedule of the given year. Past years redirect to archive.fosdem.org.
     */
    suspend fun import(conferenceId: ConferenceId, year: Int): Int {
        val schedule = parse(getUrl("https://fosdem.org/$year/schedule/xml"), conferenceId)

        return DataStore().write(
            sessions = schedule.sessions,
            rooms = schedule.rooms,
            speakers = schedule.speakers,
            partnerGroups = emptyList(),
            config = schedule.config,
            venues = listOf(
                DVenue(
                    id = "main",
                    name = "Université Libre de Bruxelles",
                    address = "Av. Franklin Roosevelt 50, 1050 Bruxelles",
                    description = emptyMap(),
                    latitude = 50.8132068,
                    longitude = 4.3822222,
                    imageUrl = "https://upload.wikimedia.org/wikipedia/commons/5/50/DSC_4320%C2%A9_Lara_Herbinia.jpg",
                    floorPlanUrl = null
                )
            )
        )
    }

    /**
     * Reads a FOSDEM schedule. Since 2024 it also has the slug of each room, the time zone, the
     * list of tracks and the start of each event as an instant; older ones do without.
     */
    internal fun parse(xml: String, conferenceId: ConferenceId): FosdemSchedule {
        val root = xml.toXmlDocument().root
        val conference = root.child("conference") ?: error("no conference in the schedule")
        val timeZone = TimeZone.of(conference.textOf("time_zone_name") ?: "Europe/Brussels")

        val rooms = mutableMapOf<String, DRoom>()
        val speakers = mutableMapOf<String, DSpeaker>()
        val sessions = root.children("day").flatMap { day ->
            val date = LocalDate.parse(day.attributes["date"].asString)

            day.children("room").flatMap { roomElement ->
                val roomName = roomElement.attributes["name"].asString
                val room = DRoom(id = roomElement.attributes["slug"] ?: roomName, name = roomName)

                roomElement.children("event").map { event ->
                    val eventSpeakers = event.child("persons")?.children("person").orEmpty().map { it.toSpeaker() }

                    rooms[room.id] = room
                    speakers.putAll(eventSpeakers.associateBy { it.id })

                    event.toSession(date, timeZone, room, eventSpeakers)
                }
            }
        }

        return FosdemSchedule(
            sessions = sessions.sortedBy { it.start },
            rooms = rooms.values.toList(),
            speakers = speakers.values.toList(),
            config = DConfig(
                id = conferenceId.id,
                name = conference.textOf("title") ?: error("no title for the conference"),
                timeZone = timeZone.id,
                tracks = tracks(root, sessions)
            )
        )
    }

    /**
     * The tracks that have sessions, in the order of the schedule (the main tracks, then the
     * devrooms by name) or by name when it doesn't list them.
     */
    private fun tracks(root: XmlElement, sessions: List<DSession>): List<DTrack> {
        val used = sessions.flatMap { it.tags }.toSet()
        val listed = root.child("tracks")?.children("track").orEmpty().map { it.textContent.trim() }

        return (listed.filter { it in used } + used.sorted()).distinct().map { DTrack(name = it) }
    }

    private fun XmlElement.toSession(
        date: LocalDate,
        timeZone: TimeZone,
        room: DRoom,
        speakers: List<DSpeaker>,
    ): DSession {
        val id = attributes["id"].asString
        // An event after midnight is still under the day before, only its own date is right
        val start = textOf("date")?.let { Instant.parse(it) }
            ?: date.atTime(LocalTime.parse(textOf("start") ?: error("no start for $id"))).toInstant(timeZone)
        val duration = textOf("duration")?.toDuration() ?: error("no duration for $id")

        return DSession(
            id = id,
            title = textOf("title") ?: error("no title for $id"),
            description = textOf("abstract").orEmpty().htmlToText(),
            language = "en-US",
            speakers = speakers.map { it.id },
            tags = listOfNotNull(textOf("track")),
            start = start.toLocalDateTime(timeZone),
            end = (start + duration).toLocalDateTime(timeZone),
            complexity = null,
            feedbackId = null,
            rooms = listOf(room.id),
            type = "talk",
            shortDescription = null,
            links = emptyList()
        )
    }

    private fun XmlElement.toSpeaker() = DSpeaker(
        id = attributes["id"].asString,
        name = textContent.trim(),
        bio = null,
        tagline = null,
        company = null,
        links = emptyList(),
        companyLogoUrl = null,
        city = null,
        photoUrl = null,
    )

    /** "01:30" is 1 hour and 30 minutes */
    private fun String.toDuration(): Duration {
        val (hours, minutes) = split(":").map { it.toInt() }
        return hours.hours + minutes.minutes
    }

    /**
     * The apps show descriptions as plain text.
     * See https://github.com/joreilly/Confetti/issues/199
     */
    private fun String.htmlToText(): String {
        val body = Jsoup.parseBodyFragment(this).body()

        // The line breaks between the tags of a list are not part of its text
        body.select("ul, ol, li:has(> p)").forEach { element ->
            element.textNodes().filter { it.isBlank }.forEach { it.remove() }
        }
        body.select("li > p:first-child").unwrap()
        body.select("li").forEach { it.prependText("\n- ") }
        body.select("p, ul, ol, pre, blockquote, h1, h2, h3, h4, h5, h6").forEach {
            it.prependText("\n\n")
            it.appendText("\n\n")
        }

        return body.wholeText()
            .lines().joinToString("\n") { it.trimEnd() }
            .replace("\n{3,}".toRegex(), "\n\n")
            .trim()
    }

    private fun XmlElement.children(name: String): List<XmlElement> = childElements.filter { it.name == name }

    private fun XmlElement.child(name: String): XmlElement? = children(name).singleOrNull()

    /** The text of a child, or null if there is none or it's blank */
    private fun XmlElement.textOf(childName: String): String? =
        child(childName)?.textContent?.trim()?.takeIf { it.isNotEmpty() }
}

internal class FosdemSchedule(
    val sessions: List<DSession>,
    val rooms: List<DRoom>,
    val speakers: List<DSpeaker>,
    val config: DConfig,
)
