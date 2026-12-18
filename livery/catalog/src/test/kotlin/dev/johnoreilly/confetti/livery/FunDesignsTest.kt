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
 * John O'Reilly's Kotlin Multiplatform talks draw their conference's card with the platforms
 * orbiting it, picked by `session=<id>` as the app asks for it, in the catalog the conference
 * draws; every other session keeps its catalog's own design.
 */
class FunDesignsTest {
    private val inApp = PlayerCapabilities("in-app", maxRcApiLevel = 7, profiles = setOf("androidx"))

    private fun manifest(catalog: String): Manifest {
        val dir = File(requireNotNull(System.getProperty("livery.channels")) { "run through Gradle" }, catalog)
        return Json { ignoreUnknownKeys = true }.decodeFromString(Manifest.serializer(), dir.resolve("manifest.json").readText())
    }

    /** The session card a talk draws: its id first, then the series' design, as the app asks. */
    private fun design(catalog: String, series: String, session: String, conference: String? = null): String? {
        fun query(tags: Map<String, String>) = TemplateQuery(
            SessionContract.ref, inApp, widthDp = 360, tags = mapOf(ConferenceSeries.TAG to series) + tags,
            facts = conference?.let(ConferenceSeries::facts).orEmpty(),
        )
        return TemplateSelector.selectFirst(manifest(catalog), listOf(query(mapOf("session" to session)), query(emptyMap())))?.value?.designId
    }

    @Test fun droidconTalksDrawTheOrbit() {
        for (session in KmpTalks.getValue("droidcon")) {
            assertEquals("droidcon-session-kmp-talk-${session.lowercase()}", design("droidcon", "droidcon", session))
        }
    }

    @Test fun kotlinConfTalksDrawTheOrbit() {
        for (session in KmpTalks.getValue("kotlinconf")) {
            assertEquals("kotlinconf-session-kmp-talk-$session", design("kotlinconf", "kotlinconf", session))
        }
    }

    @Test fun androidMakersTalksDrawTheOrbitInAndroidMakersLook() {
        val base = ConferenceSeries.BASE
        assertEquals("androidmakers-session-kmp-talk-584849", design(base, base, "584849", "androidmakers2024"))
        assertEquals("androidmakers-session-kmp-talk-864450", design(base, base, "864450", "androidmakers2025"))
    }

    @Test fun otherSessionsKeepTheirCatalogsDesign() {
        assertEquals("droidcon-session", design("droidcon", "droidcon", "some-other-talk"))
        assertEquals("kotlinconf-session", design("kotlinconf", "kotlinconf", "some-other-talk"))
        assertEquals("androidmakers-session", design(ConferenceSeries.BASE, ConferenceSeries.BASE, "some-other-talk", "androidmakers2025"))
        assertEquals("confetti-session", design(ConferenceSeries.BASE, ConferenceSeries.BASE, "some-other-talk", "fosdem2025"))
    }
}
