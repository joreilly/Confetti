package dev.johnoreilly.confetti.backend.import

import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import dev.johnoreilly.confetti.backend.datastore.DSession
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixtures are real FOSDEM schedules, trimmed to a few events. */
class FosdemTest {
    // 2027 has no published schedule yet, and its format is that of 2026
    private val xml2026 = resource("fosdem2026.xml")
    private val schedule = Fosdem.parse(xml2026, ConferenceId.Fosdem2027)

    @Test
    fun readsEverySessionRoomAndSpeakerOnce() {
        assertEquals(
            listOf("7392", "7627", "7628", "7768", "9904", "10053"),
            schedule.sessions.map { it.id }.sortedBy { it.toInt() }
        )
        // K.4.401 is used on both days, and two speakers have a session on both
        assertEquals(listOf("Janson", "K.4.401", "UB5.230", "K.3.401"), schedule.rooms.map { it.name })
        assertEquals(8, schedule.speakers.size)
        assertEquals(8, schedule.speakers.map { it.id }.toSet().size)
    }

    @Test
    fun readsAFullSession() {
        assertEquals(
            DSession(
                id = "9904",
                type = "talk",
                title = "Reproducible Builds Meetup",
                description = """
                    Reproducible builds are a set of software development practices that create an independently-verifiable path from source to binary code.

                    There will be a Q&A session with members of the Reproducible builds team & community.
                """.trimIndent(),
                shortDescription = null,
                language = "en-US",
                start = LocalDateTime(2026, 1, 31, 14, 0),
                end = LocalDateTime(2026, 1, 31, 14, 55),
                complexity = null,
                feedbackId = null,
                tags = listOf("BOF/Unconference"),
                rooms = listOf("k4401"),
                speakers = listOf("1699", "2616"),
                links = emptyList(),
            ),
            schedule.session("9904")
        )
        assertEquals("Jelle van der Waa", schedule.speakers.single { it.id == "1699" }.name)
    }

    @Test
    fun readsASessionWithoutSpeakers() {
        assertEquals(emptyList<String>(), schedule.session("10053").speakers)
    }

    @Test
    fun everySessionPointsToKnownRoomsAndSpeakers() {
        val rooms = schedule.rooms.map { it.id }.toSet()
        val speakers = schedule.speakers.map { it.id }.toSet()
        schedule.sessions.forEach {
            assertTrue("rooms of ${it.id}", rooms.containsAll(it.rooms))
            assertTrue("speakers of ${it.id}", speakers.containsAll(it.speakers))
        }
    }

    @Test
    fun tracksAreTheDevroomsInUseInTheOrderOfTheSchedule() {
        // The schedule also declares "AI Plumbers", which has no event in the fixture
        assertEquals(
            listOf("Main Track", "BOF/Unconference", "DNS", "Legal & Policy"),
            schedule.config.tracks.map { it.name }
        )
    }

    @Test
    fun everySessionIsTaggedWithATrack() {
        val tracks = schedule.config.tracks.map { it.name }
        schedule.sessions.forEach {
            assertEquals("tracks of ${it.id}", 1, it.tags.count { tag -> tag in tracks })
        }
    }

    @Test
    fun configComesFromTheSchedule() {
        assertEquals("fosdem2027", schedule.config.id)
        assertEquals("FOSDEM 2026", schedule.config.name)
        assertEquals("Europe/Brussels", schedule.config.timeZone)
    }

    @Test
    fun convertsStartToTheConferenceTimeZone() {
        val utc = xml2026.replaceOnce("2026-01-31T14:00:00+01:00", "2026-01-31T13:00:00+00:00")

        val session = Fosdem.parse(utc, ConferenceId.Fosdem2027).session("9904")
        assertEquals(LocalDateTime(2026, 1, 31, 14, 0), session.start)
        assertEquals(LocalDateTime(2026, 1, 31, 14, 55), session.end)
    }

    @Test
    fun usesTheTimeZoneOfTheSchedule() {
        val london = xml2026.replaceOnce("<time_zone_name>Europe/Brussels<", "<time_zone_name>Europe/London<")

        val schedule = Fosdem.parse(london, ConferenceId.Fosdem2027)
        assertEquals("Europe/London", schedule.config.timeZone)
        assertEquals(LocalDateTime(2026, 1, 31, 13, 0), schedule.session("9904").start)
    }

    @Test
    fun anEventAfterMidnightIsOnTheNextDate() {
        // Such an event is still listed under the day before, as the days change at 9:00
        val late = xml2026
            .replaceOnce("2026-01-31T14:00:00+01:00", "2026-02-01T00:30:00+01:00")
            .replaceOnce("<start>14:00</start>", "<start>00:30</start>")

        val session = Fosdem.parse(late, ConferenceId.Fosdem2027).session("9904")
        assertEquals(LocalDateTime(2026, 2, 1, 0, 30), session.start)
    }

    @Test
    fun keepsTheTextOfEveryLink() {
        val description = schedule.session("7768").description!!

        assertTrue(
            description,
            description.contains(
                "fostering modern tooling, introducing new ideas, spawning multiple recent tools from its community"
            )
        )
        assertFalse(description, description.contains("<"))
    }

    @Test
    fun drawsListsAsText() {
        val description = schedule.session("7392").description!!

        assertTrue(description, description.endsWith("current shape of the network.\n\n- Repo\n- Project"))
    }

    @Test
    fun drawsListsOfParagraphsLikeOtherLists() {
        val loose = xml2026
            .replace("&lt;li&gt;", "&lt;li&gt;\n&lt;p&gt;")
            .replace("&lt;/li&gt;", "&lt;/p&gt;\n&lt;/li&gt;")

        assertEquals(
            schedule.session("7392").description,
            Fosdem.parse(loose, ConferenceId.Fosdem2027).session("7392").description
        )
    }

    @Test
    fun keepsLineBreaksInsideAParagraph() {
        val description = schedule.session("7768").description!!

        assertTrue(description, description.contains("such as:\n* How has Mercurial weathered the Git storm?\n* Which"))
    }

    @Test
    fun readsTheOlder2023Format() {
        val schedule = Fosdem.parse(resource("fosdem2023.xml"), ConferenceId.Fosdem2023)

        assertEquals("fosdem2023", schedule.config.id)
        assertEquals("FOSDEM 2023", schedule.config.name)
        assertEquals("Europe/Brussels", schedule.config.timeZone)
        // There is no list of tracks in this format
        assertEquals(listOf("Keynotes", "Network"), schedule.config.tracks.map { it.name })

        // There is no slug in this format: rooms keep the ids they were imported with
        assertEquals(listOf("Janson", "H.1301 (Cornil)"), schedule.rooms.map { it.id })

        val session = schedule.session("15025")
        assertEquals("Welcome to the Network devroom", session.description)
        assertEquals(LocalDateTime(2023, 2, 5, 9, 0), session.start)
        assertEquals(LocalDateTime(2023, 2, 5, 9, 5), session.end)
        assertEquals(listOf("H.1301 (Cornil)"), session.rooms)
    }

    private fun FosdemSchedule.session(id: String) = sessions.single { it.id == id }

    private fun String.replaceOnce(old: String, new: String): String {
        assertEquals("occurrences of $old", 2, split(old).size)
        return replace(old, new)
    }

    private fun resource(name: String): String =
        javaClass.classLoader.getResourceAsStream(name)!!.use { it.readBytes().decodeToString() }
}
