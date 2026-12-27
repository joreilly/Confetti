package dev.johnoreilly.confetti.livery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The data classes fill their contract: a new input there fails here until the class maps it. */
class ContractDataTest {
    private val full: List<ContractData> = listOf(
        ConferenceCard("droidcon London", "29–30 OCT 2026", "London", "In person.", live = true, ticketsUrl = "https://london.droidcon.com"),
        SessionCard("Keynote", "Jane Doe", "Hall 1", "09:00 – 09:45", "android", live = true, bookmarked = true,
            speakerList = List(4) { SessionSpeaker("s$it", "Speaker $it", "https://example.com/$it.png") }, bookmarkable = false),
        SpeakerCard("Jane Doe", "GDE · Acme", "https://example.com/jane.png", "2 sessions"),
        BreakCard("Coffee break", "Foyer", "10:30 – 11:00", coffee = true, live = true),
        TitleCard("KotlinConf 2026"),
        SpeakerHeaderCard("Jane Doe", "GDE · Acme", "https://example.com/jane.png", listOf(SpeakerLink("GitHub", "https://github.com/jane"))),
        SessionHeaderCard("Keynote", "Apr 13 09:00 - 09:45", "Hall 1", roomLink = true),
        SectionCard("10:30"),
        NowNextCard("Now", "10:30", hasPrevious = true, hasNext = true, startMinute = 630,
            sessions = List(4) { NowNextSession("Talk $it", "Hall $it", "Jane Doe", "https://example.com/$it.png") }),
        CountdownCard("KotlinConf 2026", "in 12 days"),
        VenueCard("Messe München", "Am Messesee, 81829 München"),
        ChatItemCard("Jane Doe", "Apr 13 09:00 - 09:45", "GDE · Acme", person = true, photoUrl = "https://example.com/jane.png", summary = "Jane builds apps.", expanded = true),
        SessionLinkCard("KotlinConf 2026", "Keynote", "Thu 21 May, 09:00–09:45", "Hall 1", listOf("Jane Doe"), List(4) { "https://example.com/$it.png" }),
        ScheduleCard("Keynote", List(3) { ScheduleSpeaker("s$it", "Speaker $it", "https://example.com/$it.png") }, bookmarked = true, trackArgb = 0xFF1A73E8.toInt()),
    )

    @Test fun everyInputIsMapped() {
        full.forEach { d ->
            val expected = (d.contract.inputs.keys + d.contract.lists.keys).toSet()
            assertEquals(expected, d.values().keys.map { it.name }.toSet(), d.contract.ref)
        }
        // Every app-filled contract has a data class.
        assertEquals(AllContracts.filter { it.dataSource == DataSource.App }.toSet(), full.map { it.contract }.toSet())
    }

    @Test fun valuesAreFittedNotRefused() {
        val long = SessionCard(title = "x".repeat(500)).toJson()
        assertEquals(SessionContract.title.maxLength, long["title"].toString().trim('"').length)
    }

    @Test fun speakersBindAsAListOfAtMostMax() {
        val many = (1..6).map { SessionSpeaker("id$it", "Speaker $it") }
        val json = SessionCard("Talk", speakerList = many + SessionSpeaker("x".repeat(65), "Too long an id")).toJson()
        val items = json["speakerList"] as kotlinx.serialization.json.JsonArray
        assertEquals(SessionContract.MAX_SPEAKERS, items.size)
        assertEquals("{\"name\":\"Speaker 1\",\"id\":\"id1\"}", items[0].toString())
        // No speakers, no list: an empty one would still bind, but there is nothing to draw.
        assertFalse("speakerList" in SessionCard("Talk").toJson())
    }

    @Test fun blankAndUnsafeValuesAreLeftOut() {
        val speaker = SpeakerCard("Jane", tagline = " ", photoUrl = "http://insecure.example/p.png").toJson()
        assertFalse("tagline" in speaker)
        assertFalse("photo" in speaker)
        // A URL is never cut: too long and it's left out.
        assertFalse("ticketsUrl" in ConferenceCard("x", "y", ticketsUrl = "https://" + "a".repeat(300)).toJson())
    }

    @Test fun speakerLinksKeepWholeUrlsAndAtMostMax() {
        val links = (1..8).map { SpeakerLink("Link $it", "https://example.com/$it") } +
            SpeakerLink("Too long", "https://" + "a".repeat(300))
        val items = SpeakerHeaderCard("Jane", socials = links).toJson()["socials"] as kotlinx.serialization.json.JsonArray
        assertEquals(SpeakerHeaderContract.MAX_SOCIALS, items.size)
        assertEquals("{\"label\":\"Link 1\",\"url\":\"https://example.com/1\"}", items[0].toString())
        assertFalse("socials" in SpeakerHeaderCard("Jane").toJson())
    }

    @Test fun aSessionWithNoRoomHasNoRoomLink() {
        val json = SessionHeaderCard("Talk", "Apr 13 09:00 - 09:45", room = null, roomLink = true).toJson()
        assertEquals("false", json["roomLink"].toString())
    }

    @Test fun nowNextBindsWhatFitsAndCountsTheRest() {
        val rows = (1..5).map { NowNextSession("Talk $it", photo = when (it) {
            2 -> "http://insecure.example/p.png"
            3 -> "app:speaker/3"
            else -> "https://example.com/$it.png"
        }) }
        val json = NowNextCard("Next", "11:15", sessions = rows).toJson()
        assertEquals(NowNextContract.MAX_SESSIONS, (json["sessions"] as kotlinx.serialization.json.JsonArray).size)
        assertEquals("\"+2 more\"", json["more"].toString())
        assertEquals("\"https://example.com/1.png\"", json["photo0"].toString())
        // Only https binds; the row keeps its place, drawn with the design's placeholder.
        assertEquals("\"${NowNextContract.NO_PHOTO}\"", json["photo1"].toString())
        assertEquals("\"app:speaker/3\"", json["photo2"].toString())
        // Every photo is bound, a row not drawn too: a widget falls back on an image with no value.
        assertEquals("\"${NowNextContract.NO_PHOTO}\"", NowNextCard("Now", "10:30").toJson()["photo2"].toString())
        assertFalse("more" in NowNextCard("Now", "10:30", sessions = rows.take(2)).toJson())
    }

    @Test fun aSessionLinkBindsAsManyPhotosAsItCounts() {
        val json = SessionLinkCard("KotlinConf 2026", "Keynote", "Thu 21 May, 09:00–09:45",
            photoUrls = listOf("http://insecure.example/p.png", "https://example.com/1.png")).toJson()
        assertEquals("1", json["photoCount"].toString())
        assertEquals("\"https://example.com/1.png\"", json["photo0"].toString())
        assertFalse("photo1" in json)
    }

    @Test fun aSessionsPhotosFollowTheSpeakersItShows() {
        val json = SessionCard("Talk", speakerList = listOf(
            SessionSpeaker("x".repeat(65), "Left out: the id is too long", "https://example.com/0.png"),
            SessionSpeaker("a", "Jane", "https://example.com/a.png"),
            SessionSpeaker("b", "John", "http://example.com/b.png"),
        )).toJson()
        assertEquals("\"https://example.com/a.png\"", json["photo0"].toString())
        assertFalse("photo1" in json)
    }

    @Test fun aScheduleCardCountsTheSpeakersItDoesNotShow() {
        val people = (1..6).map { ScheduleSpeaker("id$it", "Speaker $it", if (it == 1) "http://insecure.example/p.png" else "https://example.com/$it.png") }
        val json = ScheduleCard("Panel", people, trackArgb = 0x0A1B2C3D).toJson()
        assertEquals(ScheduleCardContract.MAX_SPEAKERS, (json["speakers"] as kotlinx.serialization.json.JsonArray).size)
        assertEquals("\"+4\"", json["more"].toString())
        // Only https binds; the speaker keeps their place, drawn with the design's placeholder.
        assertFalse("photo0" in json)
        assertEquals("\"https://example.com/2.png\"", json["photo1"].toString())
        assertEquals("\"#0a1b2c3d\"", json["trackColor"].toString())
        val plain = ScheduleCard("Lunch").toJson()
        assertFalse("speakers" in plain || "more" in plain || "trackColor" in plain)
    }

    @Test fun nowNextCountsDownOnlyToAMinuteOfTheDay() {
        assertEquals("675", NowNextCard("Next", "11:15", startMinute = 675).toJson()["startMinute"].toString())
        assertEquals("-1", NowNextCard("Now", "10:30").toJson()["startMinute"].toString())
        assertEquals("-1", NowNextCard("Next", "11:15", startMinute = 24 * 60).toJson()["startMinute"].toString())
    }

    @Test fun theExperimentHasBothArms() {
        assertEquals(listOf(SduiExperiment.NATIVE, SduiExperiment.LIVERY), SduiExperiment.ARMS)
        assertTrue(Regex("[a-z][a-z0-9_]{0,19}").matches(SduiExperiment.ID))
    }
}
