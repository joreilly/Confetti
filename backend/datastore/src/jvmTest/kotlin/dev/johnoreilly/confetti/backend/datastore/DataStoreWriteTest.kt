package dev.johnoreilly.confetti.backend.datastore

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.datetime.LocalDateTime
import kotlin.test.assertEquals

val DataStoreWriteTest by testSuite {
    testFixture {
        object {
            val fake = FakeDatastore()
            val dataStore = DataStore(fake)
        }
    } asContextForEach {
        test("importingAgainDeletesEveryOldEntity") {
            dataStore.write("conf", "old", count = 1201)
            dataStore.write("conf", "new", count = 3)

            val expected = setOf("new0", "new1", "new2")
            assertEquals(expected, fake.names("conf", "Session"))
            assertEquals(expected, fake.names("conf", "Speaker"))
        }

        test("importingAgainDeletesOldRoomsAndVenues") {
            dataStore.write("conf", "old", count = 1, rooms = 240)
            dataStore.write("conf", "new", count = 1, rooms = 1)

            assertEquals(setOf("new0"), fake.names("conf", "Room"))
            assertEquals(setOf("new"), fake.names("conf", "Venue"))
        }

        test("importingAgainKeepsEntitiesWithTheSameId") {
            dataStore.write("conf", "same", count = 1201)
            dataStore.write("conf", "same", count = 1201)

            assertEquals(1201, fake.names("conf", "Session").size)
            assertEquals(1201, fake.names("conf", "Speaker").size)
            assertEquals(1, fake.names("conf", "Room").size)
        }

        test("theConferenceStaysCompleteWhileImportingAgain") {
            dataStore.write("conf", "same", count = 1201)

            fake.onChange = {
                assertEquals(1201, fake.names("conf", "Session").size)
                assertEquals(1201, fake.names("conf", "Speaker").size)
            }
            dataStore.write("conf", "same", count = 1201)
        }

        test("importingKeepsOtherConferences") {
            dataStore.write("other", "other", count = 2)
            dataStore.write("conf", "new", count = 1)

            assertEquals(setOf("other0", "other1"), fake.names("other", "Session"))
            assertEquals(setOf("other0"), fake.names("other", "Room"))
        }
    }
}

private fun DataStore.write(conf: String, prefix: String, count: Int, rooms: Int = 1) = write(
    sessions = List(count) { session("$prefix$it", speaker = "$prefix$it", room = "${prefix}0") },
    rooms = List(rooms) { DRoom(id = "$prefix$it", name = "Room $it") },
    speakers = List(count) { speaker("$prefix$it") },
    partnerGroups = emptyList(),
    venues = listOf(
        DVenue(
            id = prefix,
            name = "Venue",
            address = null,
            latitude = null,
            longitude = null,
            description = emptyMap(),
            imageUrl = null,
            floorPlanUrl = null,
        )
    ),
    config = DConfig(id = conf, name = conf, timeZone = "Europe/Brussels"),
)

private fun session(id: String, speaker: String, room: String) = DSession(
    id = id,
    type = "talk",
    title = "Session $id",
    description = null,
    shortDescription = null,
    language = null,
    start = LocalDateTime(2027, 1, 30, 10, 0),
    end = LocalDateTime(2027, 1, 30, 11, 0),
    complexity = null,
    feedbackId = null,
    tags = emptyList(),
    rooms = listOf(room),
    speakers = listOf(speaker),
    links = emptyList(),
)

private fun speaker(id: String) = DSpeaker(
    id = id,
    name = "Speaker $id",
    bio = null,
    tagline = null,
    company = null,
    companyLogoUrl = null,
    city = null,
    links = emptyList(),
    photoUrl = null,
)
