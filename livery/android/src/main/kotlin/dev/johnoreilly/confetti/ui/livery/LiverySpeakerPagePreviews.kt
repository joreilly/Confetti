package dev.johnoreilly.confetti.ui.livery

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.preview.martinBonninSpeaker
import dev.johnoreilly.confetti.ui.speakers.SpeakerDetailsView

/*
 * A speaker's whole page in each conference's look: the header and section designs on the page they
 * sit on, in its own colours, which a picture of one design alone doesn't show.
 */

@Preview(name = "Light", widthDp = 400, heightDp = 860)
@Preview(name = "Dark", widthDp = 400, heightDp = 860, uiMode = UI_MODE_NIGHT_YES)
internal annotation class SpeakerPagePreviews

@SpeakerPagePreviews
@Composable
internal fun LiverySpeakerPageConfettiPreview() = LiverySpeakerPagePreview("fosdem2026", themeColor = "0xFF8C4190")

@SpeakerPagePreviews
@Composable
internal fun LiverySpeakerPageKotlinConfPreview() = LiverySpeakerPagePreview("kotlinconf2026")

@SpeakerPagePreviews
@Composable
internal fun LiverySpeakerPageDroidconPreview() = LiverySpeakerPagePreview("droidconlondon2026")

@SpeakerPagePreviews
@Composable
internal fun LiverySpeakerPageAndroidMakersPreview() = LiverySpeakerPagePreview("androidmakers2026", themeColor = "0xFFE4572E")

@SpeakerPagePreviews
@Composable
internal fun LiverySpeakerPageDevFestPreview() = LiverySpeakerPagePreview("devfestlondon2026", themeColor = "0xFF1A73E8")

@Composable
private fun LiverySpeakerPagePreview(conference: String, themeColor: String? = null) = LiveryPreviewColumn(conference) { components ->
    components.ConferenceTheme(conference, themeColor) {
        with(components) {
            SpeakerDetailsView(
                conference = conference, speaker = martinBonninSpeaker, isLoggedIn = true,
                navigateToSession = {}, popBack = {}, onSocialLinkClicked = {},
            )
        }
    }
}
