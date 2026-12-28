package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteFlowRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.ri

/*
 * The speakers on a session card (`confetti/session@1`). A session design is captured twice: with the
 * speakers as buttons with their photos ([SpeakerButton]), which needs the contract's minor 3, and
 * with their names alone ([SpeakerLinks]), for the apps installed before it. An app is only given
 * templates its contracts cover, so each keeps a card in its conference's look.
 */

private val LocalSpeakerPhotos = staticCompositionLocalOf { false }

/**
 * [IN_APP], preferred over it where both can play: Livery picks the narrower range of sizes. The
 * buttons wrap in a flow row, which Remote Compose still counts as experimental, so an app is only
 * given it if it says it plays those operations (`LiveryStyling.InApp`).
 */
private const val IN_APP_PHOTOS = """{ "surface": "in-app", "rcApiLevel": 7, "profiles": ["androidx", "experimental"], "size": { "minWidthDp": 280, "minHeightDp": 1 } }"""

/** A session card's two templates in the app, [heightDp] tall with its speakers' names alone. */
internal fun sessionInApp(heightDp: Int, content: @Composable () -> Unit): List<TemplateDef> = listOf(
    TemplateDef("in-app", IN_APP, 360, heightDp, content = content),
    TemplateDef("in-app-photos", IN_APP_PHOTOS, 360, heightDp + PHOTOS_EXTRA_DP) {
        CompositionLocalProvider(LocalSpeakerPhotos provides true, content = content)
    },
)

/** How much taller the buttons are than the names, with room for the longest title and names, which wrap. */
private const val PHOTOS_EXTRA_DP = 160

/** One or two speakers are named on a button each. */
private const val NAMED = 2

/** The largest a speaker's photo is drawn, in dp: the one size every photo of a card is kept at. */
private const val PHOTO = 36

/**
 * A session's speakers, each opening their page. One or two are a [SpeakerButton] each, side by side
 * where they fit and on lines of their own where they don't, whatever the names, the card's width
 * and the size of the text. More are
 * their photos in a row, with the names in one text under them, since a card can't give four names
 * a line each. In a template without photos, [SpeakerLinks].
 */
@Composable
internal fun SessionSpeakers(
    look: SpeakerButtonLook,
    c: BrandColors,
    size: Int = 13,
    weight: FontWeight = FontWeight.Normal,
    color: RemoteColor = c.muted,
    modifier: RemoteModifier = RemoteModifier,
) {
    if (!LocalSpeakerPhotos.current) return SpeakerLinks(color, size, weight, modifier)
    val C = SessionContract
    val count = listCount(C.speakerList)
    val many = count.isGreaterThan(NAMED.ri)
    @Composable fun open(i: Int) = emit(C.openSpeaker, listText(C.speakerList, i, C.speakerId))
    RemoteColumn(modifier.fillMaxWidth()) {
        // 40dp buttons in 48dp lines, so each has a full touch target that doesn't overlap the next line's.
        RemoteFlowRow(
            RemoteModifier.fillMaxWidth().visibility(many.select(GONE.ri, VISIBLE.ri)),
            horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            for (i in 0 until NAMED) {
                RemoteBox(RemoteModifier.visibility(count.isGreaterThan(i.ri).visibleIf()).padding(vertical = 4.rdp)) {
                    SpeakerButton(look, c, listText(C.speakerList, i, C.speakerName), inputImage(C.photos[i], PHOTO), open(i), photoDp = PHOTO)
                }
            }
        }
        RemoteColumn(RemoteModifier.fillMaxWidth().visibility(many.visibleIf()).padding(top = 4.rdp)) {
            RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                for (i in 0 until C.speakerList.max) {
                    SpeakerPhotoButton(
                        look, c, listText(C.speakerList, i, C.speakerName), inputImage(C.photos[i], PHOTO), open(i),
                        modifier = RemoteModifier.visibility(count.isGreaterThan(i.ri).visibleIf()),
                    )
                }
            }
            Label(input(C.speakers), color, size = size, weight = weight, maxLines = 2, modifier = RemoteModifier.padding(top = 4.rdp))
        }
    }
}
