package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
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

/** [IN_APP], preferred over it where both can play: Livery picks the narrower range of sizes. */
private const val IN_APP_PHOTOS = """{ "surface": "in-app", "rcApiLevel": 7, "profiles": ["androidx"], "size": { "minWidthDp": 280, "minHeightDp": 1 } }"""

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

/** The longest `speakers` line whose two buttons fit side by side on a phone, beside the bookmark button. */
private const val PAIR_CHARS = 21

/**
 * A session's speakers, each opening their page. One or two are a [SpeakerButton] each: side by
 * side when the names together are at most [pairChars] long, else on lines of their own. More are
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
    pairChars: Int = PAIR_CHARS,
    modifier: RemoteModifier = RemoteModifier,
) {
    if (!LocalSpeakerPhotos.current) return SpeakerLinks(color, size, weight, modifier)
    val C = SessionContract
    val count = listCount(C.speakerList)
    val many = count.isGreaterThan(NAMED.ri)
    @Composable fun open(i: Int) = emit(C.openSpeaker, listText(C.speakerList, i, C.speakerId))
    val stacked = input(C.speakers).length.isGreaterThan(pairChars.ri)
    @Composable fun named(i: Int, photoDp: Int) = SpeakerButton(
        look, c, listText(C.speakerList, i, C.speakerName), inputImage(C.photos[i]), open(i), photoDp = photoDp,
        modifier = RemoteModifier.visibility(count.isGreaterThan(i.ri).visibleIf()),
    )
    RemoteColumn(modifier.padding(top = 4.rdp)) {
        RemoteRow(
            RemoteModifier.visibility((many or stacked).select(GONE.ri, VISIBLE.ri)),
            horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) { for (i in 0 until NAMED) named(i, photoDp = 28) }
        // 40dp buttons 8dp apart, so each has a 48dp touch target that doesn't overlap the other's.
        RemoteColumn(
            RemoteModifier.visibility(many.select(GONE.ri, stacked.visibleIf())),
            verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
        ) { for (i in 0 until NAMED) named(i, photoDp = 36) }
        RemoteColumn(RemoteModifier.fillMaxWidth().visibility(many.visibleIf())) {
            RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                for (i in 0 until C.speakerList.max) {
                    SpeakerPhotoButton(
                        look, c, listText(C.speakerList, i, C.speakerName), inputImage(C.photos[i]), open(i),
                        modifier = RemoteModifier.visibility(count.isGreaterThan(i.ri).visibleIf()),
                    )
                }
            }
            Label(input(C.speakers), color, size = size, weight = weight, maxLines = 2, modifier = RemoteModifier.padding(top = 4.rdp))
        }
    }
}
