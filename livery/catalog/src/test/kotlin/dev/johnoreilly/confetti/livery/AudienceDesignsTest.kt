package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateSelector
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.PlayerCapabilities
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json

/**
 * Designs made for some conferences, in the base catalog: picked by the facts every slot sends
 * (ConferenceSeries.facts), ahead of the base design, and never for an app that sends none.
 */
class AudienceDesignsTest {
    private fun manifest(series: String): Manifest {
        val dir = File(requireNotNull(System.getProperty("livery.channels")) { "run through Gradle" }, series)
        return Json { ignoreUnknownKeys = true }.decodeFromString(Manifest.serializer(), dir.resolve("manifest.json").readText())
    }

    private val manifest: Manifest by lazy { manifest(ConferenceSeries.BASE) }

    // As the app's player (LiveryStyling.InApp): it runs particle systems and the experimental operations.
    private val inApp = PlayerCapabilities("in-app", maxRcApiLevel = 7, profiles = setOf("androidx", "experimental"), features = setOf("particles"))

    /** As the app asks: each [specific] tag set first, then the series' own (LiveryStyling's queries). */
    private fun design(
        contract: ConfettiContract,
        conference: String?,
        specific: Map<String, String> = emptyMap(),
        series: String = ConferenceSeries.BASE,
        form: String? = null,
    ): String? {
        val facts = conference?.let { ConferenceSeries.facts(it, form) }.orEmpty()
        val m = if (series == ConferenceSeries.BASE) manifest else manifest(series)
        return listOfNotNull(specific.takeIf { it.isNotEmpty() }, emptyMap()).firstNotNullOfOrNull { tags ->
            TemplateSelector.select(m, TemplateQuery(contract.ref, inApp, widthDp = 360, tags = mapOf(ConferenceSeries.TAG to series) + tags, facts = facts))
        }?.designId
    }

    @Test fun aDevFestDrawsTheDevFestDesigns() {
        assertEquals("devfest-session", design(SessionContract, "devfestlyon2026"))
        assertEquals("devfest-header", design(ConferenceContract, "devfestnantes2025"))
        assertEquals("devfest-chat-item", design(ChatItemContract, "devfestnantes2025"))
    }

    @Test fun androidMakersDrawsItsDesigns() {
        assertEquals("androidmakers-session", design(SessionContract, "androidmakers2026"))
        assertEquals("androidmakers-session-header", design(SessionHeaderContract, "androidmakers2026"))
        assertEquals("androidmakers-chat-item", design(ChatItemContract, "androidmakers2026"))
    }

    @Test fun anyOtherConferenceDrawsTheBaseDesign() {
        assertEquals("confetti-session", design(SessionContract, "fosdem2025"))
        assertEquals("confetti-chat-item", design(ChatItemContract, "fosdem2025"))
    }

    @Test fun anAppThatSendsNoFactsDrawsTheBaseDesign() {
        // Every installed app before the facts: the audience keeps the designs off it.
        assertEquals("confetti-session", design(SessionContract, null))
    }

    @Test fun aFormFactorFactLeavesTheConferencesDesign() {
        assertEquals("devfest-session", design(SessionContract, "devfestlyon2026", form = ConferenceSeries.TABLET))
        assertEquals("confetti-session", design(SessionContract, "fosdem2025", form = ConferenceSeries.PHONE))
    }

    @Test fun theConfettiTalksSprinkleConfetti() {
        val talk = mapOf("session" to ANDROIDMAKERS_2023_CONFETTI_TALK)
        assertEquals("androidmakers-session-confetti-talk", design(SessionContract, "androidmakers2023", talk))
        assertEquals("androidmakers-session", design(SessionContract, "androidmakers2023", mapOf("session" to "1")))
        assertEquals(
            "kotlinconf-session-confetti-talk",
            design(SessionContract, "kotlinconf2023", mapOf("session" to KOTLINCONF_2023_CONFETTI_TALK), series = "kotlinconf"),
        )
    }

    @Test fun aPlayerWithParticlesGetsTheParticleBurstAndAnyOtherThePieceByPieceOne() {
        fun template(caps: PlayerCapabilities) = assertNotNull(
            TemplateSelector.select(
                manifest,
                TemplateQuery(
                    SessionContract.ref, caps, widthDp = 360,
                    tags = mapOf(ConferenceSeries.TAG to ConferenceSeries.BASE, "session" to ANDROIDMAKERS_2023_CONFETTI_TALK),
                    facts = ConferenceSeries.facts("androidmakers2023", null),
                ),
            ),
        )
        assertEquals("androidmakers-session-confetti-talk", template(inApp).designId)
        assertEquals(listOf("particles"), template(inApp).features)
        // Every app before it said it runs particles: the same design, its burst drawn piece by piece.
        val older = inApp.copy(features = emptySet())
        assertEquals("androidmakers-session-confetti-talk", template(older).designId)
        assertEquals(emptyList(), template(older).features)
    }

    @Test fun johnOReillyHasHisOwnCardInEveryCatalog() {
        val john = mapOf(ConferenceSeries.SPEAKER_TAG to "0392772c-28d4-47f6-bd39-47d743fb4a81")
        assertEquals("confetti-speaker-creator", design(SpeakerContract, "androidmakers2025", john))
        assertEquals("kotlinconf-speaker-creator", design(SpeakerContract, "kotlinconf2026", john, series = "kotlinconf"))
        assertEquals("droidcon-speaker-creator", design(SpeakerContract, "droidconusa2026", john, series = "droidcon"))
        assertEquals("droidcon-speaker-creator-1", design(SpeakerContract, "droidconitaly2025", mapOf(ConferenceSeries.SPEAKER_TAG to "DZDWL8"), series = "droidcon"))
        assertEquals("androidmakers-speaker", design(SpeakerContract, "androidmakers2025", mapOf(ConferenceSeries.SPEAKER_TAG to "someone-else")))
    }
}
