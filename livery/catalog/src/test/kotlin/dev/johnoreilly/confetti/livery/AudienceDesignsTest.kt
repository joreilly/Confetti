package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateSelector
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.PlayerCapabilities
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

/**
 * Designs made for some conferences, in the base catalog: picked by the facts every slot sends
 * (ConferenceSeries.facts), ahead of the base design, and never for an app that sends none.
 */
class AudienceDesignsTest {
    private val manifest: Manifest by lazy {
        val dir = File(requireNotNull(System.getProperty("livery.channels")) { "run through Gradle" }, ConferenceSeries.BASE)
        Json { ignoreUnknownKeys = true }.decodeFromString(Manifest.serializer(), dir.resolve("manifest.json").readText())
    }

    private val inApp = PlayerCapabilities("in-app", maxRcApiLevel = 7, profiles = setOf("androidx"))

    private fun design(contract: ConfettiContract, conference: String?): String? = TemplateSelector.select(
        manifest,
        TemplateQuery(
            contract.ref, inApp, widthDp = 360, tags = mapOf(ConferenceSeries.TAG to ConferenceSeries.BASE),
            facts = conference?.let(ConferenceSeries::facts).orEmpty(),
        ),
    )?.designId

    @Test fun aDevFestDrawsTheDevFestDesigns() {
        assertEquals("devfest-session", design(SessionContract, "devfestlyon2026"))
        assertEquals("devfest-header", design(ConferenceContract, "devfestnantes2025"))
    }

    @Test fun androidMakersDrawsItsDesigns() {
        assertEquals("androidmakers-session", design(SessionContract, "androidmakers2026"))
        assertEquals("androidmakers-session-header", design(SessionHeaderContract, "androidmakers2026"))
    }

    @Test fun anyOtherConferenceDrawsTheBaseDesign() {
        assertEquals("confetti-session", design(SessionContract, "fosdem2025"))
    }

    @Test fun anAppThatSendsNoFactsDrawsTheBaseDesign() {
        // Every installed app before the facts: the audience keeps the designs off it.
        assertEquals("confetti-session", design(SessionContract, null))
    }
}
