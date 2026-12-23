package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.height
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.modifier.width
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.linearGradient
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteShape
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs

/*
 * The picture a chat or a social site shows for a shared session link (`confetti/session-link@1`),
 * drawn by the backend (livery/link-images) and never by the app. Often seen no wider than a phone's chat bubble,
 * so the type is large and there is little of it. One layout; a [LinkLook] is what differs, taken
 * from that conference's cards. Nothing moves: a still of an animation is whatever frame it caught.
 */

/** Livery's `snapshot` surface, a picture and not a screen, in the conference's own colours. */
private const val LINK_IMAGE =
    """{ "surface": "snapshot", "rcApiLevel": 7, "profiles": ["androidx"], "theme": "baked:light", "size": { "minWidthDp": 600, "maxWidthDp": 600, "minHeightDp": 315, "maxHeightDp": 315 } }"""

/** What a conference's link picture takes from its cards. */
private class LinkLook(
    val colors: @Composable () -> BrandColors,
    val background: RemoteModifier.(BrandColors) -> RemoteModifier = { c -> background(c.surface) },
    /** Along the top or the side of the picture. */
    val mark: @Composable (BrandColors) -> Unit,
    /** The conference's name and the time. */
    val accent: (BrandColors) -> RemoteColor = { it.primary },
    val ink: (BrandColors) -> RemoteColor = { it.onSurface },
    val muted: (BrandColors) -> RemoteColor = { it.muted },
    val titleWeight: FontWeight = FontWeight.Bold,
    /**
     * Three lines of it fit above the speakers in the server's Noto fonts, whose lines are taller
     * than most. Smaller for a wide face, or one with taller lines still.
     */
    val titleSize: Int = 32,
    val frame: RemoteShape = RemoteCircleShape,
)

@Composable
private fun TopBar(color: RemoteColor) {
    RemoteBox(RemoteModifier.fillMaxWidth().height(10.rdp).background(color)) {}
}

private val ConfettiLink = LinkLook(colors = { brandColors(Confetti) }, mark = { c -> TopBar(c.primary) })

/** droidcon's green rule down the side, green on black in Space Mono. */
private val DroidconLink = LinkLook(
    colors = { brandColors(Droidcon) },
    mark = { c -> RemoteBox(RemoteModifier.width(10.rdp).fillMaxSize().background(c.primary)) {} },
    titleSize = 28,
    frame = RemoteRoundedCornerShape(6.rdp),
)

/** KotlinConf's gradient, corner to corner. */
private val KotlinConfLink = LinkLook(
    colors = { brandColors(KotlinConf) },
    background = { c ->
        background(
            RemoteBrush.linearGradient(
                colors = listOf(c.primary, c.secondary, c.tertiary),
                start = RemoteOffset(0f.rf, 0f.rf),
                end = RemoteOffset(SessionLinkContract.WIDTH_DP.rdp.toPx(), SessionLinkContract.HEIGHT_DP.rdp.toPx()),
            ),
        )
    },
    mark = {},
    accent = { it.onPrimary },
    ink = { it.onPrimary },
    muted = { it.onPrimary },
    titleWeight = FontWeight.ExtraBold,
    // Poppins' lines are half as tall again as its type: three any larger push the speakers off the picture.
    titleSize = 28,
)

/** Android Makers' printed programme: navy on cream under the coral band. */
private val AndroidMakersLink = LinkLook(colors = { lookColors(AndroidMakersLook) }, mark = { c -> TopBar(c.primary) })

/** DevFest's four colours along the top. */
private val DevFestLink = LinkLook(colors = { lookColors(DevFestLook) }, mark = { c -> ColourBar(c, height = 10) })

val SessionLinkDesigns: List<DesignDef> = listOf(
    sessionLink(Confetti, "Confetti", "default", ConfettiLink),
    sessionLink(Droidcon, "droidcon", "default", DroidconLink),
    sessionLink(KotlinConf, "KotlinConf", "kotlinconf", KotlinConfLink),
    // In the base catalog, for the conferences their audience matches, as their other designs are.
    sessionLink(AndroidMakersLook, "Android Makers", "androidmakers", AndroidMakersLink, id = "androidmakers"),
    sessionLink(DevFestLook, "DevFest", "devfest", DevFestLink, id = "devfest"),
)

/** [id]: null for a series' own design, else the look's name, also its variant and its conferences' id prefix. */
private fun sessionLink(brand: ConferenceBrand, title: String, example: String, look: LinkLook, id: String? = null) = DesignDef(
    "${id ?: brand.series}-session-link", SessionLinkContract, brand, "$title session link preview", example,
    listOf(TemplateDef("link", LINK_IMAGE, SessionLinkContract.WIDTH_DP, SessionLinkContract.HEIGHT_DP) {
        with(ContractScope(SessionLinkContract, brand)) { SessionLink(look) }
    }),
    // Costs the apps nothing: each downloads only what its own surfaces draw, and this is on none.
    install = "Always",
    variant = id ?: "default",
    audience = id?.let { mapOf(ConferenceSeries.CONFERENCE_FACT to "$it*") }.orEmpty(),
)

@Composable
context(_: ContractScope<SessionLinkContract>)
private fun SessionLink(look: LinkLook) {
    val c = look.colors()
    val backdrop = look.background
    val room = text { room }
    val speakers = text { speakers }
    RemoteBox(modifier = RemoteModifier.fillMaxSize().backdrop(c)) {
        look.mark(c)
        RemoteColumn(RemoteModifier.fillMaxSize().padding(start = 40.rdp, top = 30.rdp, end = 36.rdp, bottom = 24.rdp)) {
            Label(text { conference }, look.accent(c), size = 20, weight = FontWeight.SemiBold)
            Label(
                text { title }, look.ink(c), size = look.titleSize, weight = look.titleWeight, maxLines = 3,
                modifier = RemoteModifier.padding(top = 6.rdp),
            )
            // Takes what is left, so the last lines sit at the bottom under a short title too.
            RemoteBox(RemoteModifier.weight(1f.rf)) {}
            Label(
                text { time } + room.isNotEmpty.select(" · ".rs + room, "".rs), look.muted(c), size = 18, weight = FontWeight.Medium,
            )
            RemoteRow(
                modifier = RemoteModifier.fillMaxWidth().padding(top = 10.rdp).visibility(speakers.isNotEmpty.visibleIf()),
                verticalAlignment = RemoteAlignment.CenterVertically,
                horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
            ) {
                Photos(look, c)
                Label(speakers, look.ink(c), size = 18, weight = FontWeight.SemiBold, maxLines = 2, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}

/** The speakers' photos that are bound; none, and the names start the line. */
@Composable
context(_: ContractScope<SessionLinkContract>)
private fun Photos(look: LinkLook, c: BrandColors) {
    val count = inputInt(SessionLinkContract.photoCount)
    SessionLinkContract.photos.forEachIndexed { i, photo ->
        RemoteBox(
            modifier = RemoteModifier
                .visibility(count.isGreaterThan(i.ri).visibleIf())
                .size(52.rdp, 52.rdp).clip(look.frame).background(look.accent(c)),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteImage(
                bitmap = inputImage(photo),
                contentDescription = null,
                modifier = RemoteModifier.size(47.rdp, 47.rdp).clip(look.frame).background(c.surface),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
    }
}
