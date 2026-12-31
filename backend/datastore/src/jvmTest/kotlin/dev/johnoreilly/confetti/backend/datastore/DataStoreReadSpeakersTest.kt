package dev.johnoreilly.confetti.backend.datastore

import kotlin.test.Test
import kotlin.test.assertEquals

class DataStoreReadSpeakersTest {
    private val dataStore = DataStore(FakeDatastore())

    @Test
    fun everySpeakerOfALargeConferenceIsReadOnce() = assertReadsSpeakers(count = 1216)

    @Test
    fun exactly500SpeakersAreRead() = assertReadsSpeakers(count = 500)

    @Test
    fun aConferenceWithoutSpeakersHasNone() = assertReadsSpeakers(count = 0)

    private fun assertReadsSpeakers(count: Int) {
        val ids = List(count) { "speaker$it" }
        dataStore.writeSpeakers("conf", ids)
        dataStore.writeSpeakers("other", listOf("someone else"))

        assertEquals(ids.sorted(), dataStore.readSpeakers("conf").map { it.id }.sorted())
    }

    private fun DataStore.writeSpeakers(conf: String, ids: List<String>) = write(
        sessions = emptyList(),
        rooms = emptyList(),
        speakers = ids.map {
            DSpeaker(
                id = it,
                name = "Name of $it",
                bio = null,
                tagline = null,
                company = null,
                companyLogoUrl = null,
                city = null,
                links = emptyList(),
                photoUrl = null,
            )
        },
        partnerGroups = emptyList(),
        venues = emptyList(),
        config = DConfig(id = conf, name = conf, timeZone = "Europe/Brussels"),
    )
}
