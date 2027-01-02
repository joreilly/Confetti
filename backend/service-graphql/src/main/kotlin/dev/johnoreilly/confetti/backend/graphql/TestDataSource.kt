@file:OptIn(ExperimentalTime::class)

package dev.johnoreilly.confetti.backend.graphql

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Duration.Companion.hours

private const val SESSION_COUNT = 1000

class TestDataSource : DataSource {
    private val rooms = listOf(
        Room(
            id = "room0",
            name = "Room 0",
            capacity = null
        )
    )

    override fun rooms(): List<Room> {
        return rooms
    }

    private val nowInstant = Clock.System.now().toLocalDateTime(TimeZone.UTC)

    private val speakers = buildList {
        repeat(100) {
            add(
                Speaker(
                    id = "speaker$it",
                    name = "Speaker $it",
                    bio = "Bio updated at $nowInstant",
                    tagline = null,
                    company = null,
                    companyLogoUrl = null,
                    city = null,
                    socials = emptyList(),
                    photoUrl = null,
                    photoUrlThumbnail = null,
                    sessionIds = listOf("session0", "session1")
                )
            )
        }
    }.sortedWith(speakerOrder)

    private val start = LocalDateTime(2032, 1, 1, 12, 0, 0)

    override fun sessions(
        first: Int,
        after: String?,
        filter: SessionFilter?,
        orderBy: SessionOrderBy?
    ): SessionConnection {
        val from = (after?.toIntOrNull() ?: 0).coerceIn(0, SESSION_COUNT)
        val to = from + first.coerceIn(0, SESSION_COUNT - from)

        return SessionConnection(
            nodes = from.until(to).map {
                val startInstant = start.toInstant(TimeZone.UTC) + it.hours
                val endInstant = startInstant + 1.hours

                Session(
                    id = "session$it",
                    title = "#$it - ${nowInstant}",
                    shortDescription = "shortDescription updated at $nowInstant",
                    speakerIds = speakers.subList(0, 2).map { it.id }.toSet(),
                    description = "Description  updated at $nowInstant",
                    language = null,
                    tags = emptyList(),
                    startInstant = startInstant,
                    endInstant = endInstant,
                    startsAt = startInstant.toLocalDateTime(TimeZone.UTC),
                    endsAt = startInstant.toLocalDateTime(TimeZone.UTC),
                    roomIds = rooms.map { it.id }.toSet(),
                    complexity = null,
                    feedbackId = null,
                    type = "talk",
                    links = emptyList(),
                    recordingUrl = null
                )
            },
            pageInfo = PageInfo(
                endCursor = to.toString().takeIf { to < SESSION_COUNT }
            )
        )
    }

    override fun sessions(ids: List<String>): List<Session> {
        return sessions(first = 2, after = null, filter = null, orderBy = null).nodes
    }

    override fun speakers(ids: List<String>): List<Speaker> {
        return speakers.filter { it.id in ids }
    }

    override fun speakers(first: Int, after: String?): SpeakerConnection = speakers.page(first, after)

    override fun venues(): List<Venue> {
        return listOf(
            Venue(
                id = "venue0",
                name = "Venue 0",
                latitude = null,
                longitude = null,
                address = null,
                imageUrl = null,
                floorPlanUrl = null,
                descriptions = emptyMap()
            )
        )
    }

    override fun partnerGroups(): List<PartnerGroup> {
        return emptyList()
    }

    override fun conference(): Conference {
        return Conference(
            id = "test",
            name = "Test Conference",
            timezone = TimeZone.UTC.id,
            days = listOf(
                start.date,
                (start.toInstant(TimeZone.UTC) + 24.hours).toLocalDateTime(TimeZone.UTC).date
            ),
            themeColor = ""
        )
    }

    override fun bookmarks(): Set<String> {
        return emptySet()
    }

    override fun addBookmark(sessionId: String): Set<String> {
        return emptySet()
    }

    override fun removeBookmark(sessionId: String): Set<String> {
        return emptySet()
    }

    override fun speaker(id: String): Speaker {
        return speakers[0]
    }

    override fun deleteUserData() {
    }

    override fun placementCard(placement: String, sessionId: String?): PlacementCard? = when {
        placement == "home.feed" -> notice(
            "test-lunch-moved", "ROOM CHANGE", "Lunch is in the atrium today",
            "The canteen is closed. Coffee stays on every floor.",
        )
        // One talk has a card; the server says "nothing" for every other.
        placement == "session.footer" && sessionId == "session0" -> notice(
            "test-session0-slides", "SLIDES", "The slides are up",
            "The speaker has shared the slides and the sample code.",
        )
        else -> null
    }

    private fun notice(id: String, label: String, title: String, text: String) = PlacementCard(
        id = id,
        kind = "confetti.notice",
        value = buildJsonObject {
            put("label", label)
            put("title", title)
            put("text", text)
            putJsonObject("link") {
                put("label", "Read more")
                put("url", "https://confetti-app.dev")
            }
        }.toString(),
        revision = 1,
    )
}
