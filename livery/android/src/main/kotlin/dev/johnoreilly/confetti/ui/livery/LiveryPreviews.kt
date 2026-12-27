package dev.johnoreilly.confetti.ui.livery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.MartinBonnin
import dev.johnoreilly.confetti.preview.PreviewImages
import dev.johnoreilly.confetti.preview.lightningSession
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.livery.TrackedNativeComponents
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient

/**
 * A conference's session card and home-feed promotion as LiveryComponents draws them, from the
 * module's bundled catalogs only (no network). A conference with no template for the slot draws
 * Confetti's own row, and nothing for the promotion.
 */
@Preview(name = "KotlinConf", widthDp = 400, showBackground = true)
@Composable
internal fun LiveryKotlinConfPreview() = LiveryPreview("kotlinconf2026")

@Preview(name = "droidcon", widthDp = 400, showBackground = true)
@Composable
internal fun LiveryDroidconPreview() = LiveryPreview("droidconlondon2026")

/** The session card of each look: two speakers, then one speaker and bookmarked. */
@Preview(name = "Confetti", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionConfettiPreview() = LiverySessionPreview("fosdem2026")

@Preview(name = "KotlinConf", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionKotlinConfPreview() = LiverySessionPreview("kotlinconf2026")

/** KotlinConf 2026's opening keynote, which has a card of its own. */
@Preview(name = "KotlinConf keynote", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionKeynotePreview() = LiverySessionPreview("kotlinconf2026", sessionId = "1148503")

@Preview(name = "droidcon", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionDroidconPreview() = LiverySessionPreview("droidconlondon2026")

@Preview(name = "Android Makers", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionAndroidMakersPreview() = LiverySessionPreview("androidmakers2026")

@Preview(name = "DevFest", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionDevFestPreview() = LiverySessionPreview("devfestlondon2026")

/** More names than fit on one line: they wrap, as plain text. */
@Preview(name = "KotlinConf, four speakers", widthDp = 400, showBackground = true)
@Composable
internal fun LiverySessionFourSpeakersPreview() = LiveryPreviewColumn { components ->
    SessionCard(components, "kotlinconf2026", sessionDetails.copy(speakers = sessionDetails.speakers + sessionDetails.speakers))
}

@Composable
private fun LiverySessionPreview(conference: String, sessionId: String = sessionDetails.id) = LiveryPreviewColumn { components ->
    SessionCard(components, conference, sessionDetails.copy(id = sessionId))
    val jane = MartinBonnin.copy(id = "jane", sessionSpeakerDetails = MartinBonnin.sessionSpeakerDetails.copy(id = "jane", name = "Jane Doe"))
    val another = lightningSession.copy(id = sessionId, speakers = listOf(jane))
    SessionCard(components, conference, another, isBookmarked = true)
}

@Composable
private fun LiveryPreview(conference: String) = LiveryPreviewColumn { components ->
    SessionCard(components, conference, sessionDetails)
    components.Promo("home.feed", conference, Modifier.fillMaxWidth())
}

@Composable
private fun SessionCard(
    components: LiveryComponents, conference: String, session: SessionDetails, isBookmarked: Boolean = false,
) = components.SessionCard(
    SessionCardModel(
        conference = conference, session = session, now = LocalDateTime.parse("2023-04-13T14:10"),
        isBookmarked = isBookmarked, isLoggedIn = true, trackColor = null, tags = emptyList(),
        sessionSelected = {}, addBookmark = {}, removeBookmark = {}, onNavigateToSignIn = {},
    ),
)

@Composable
internal fun LiveryPreviewColumn(content: @Composable (LiveryComponents) -> Unit) {
    val context = LocalContext.current
    val components = remember(context) {
        LiveryComponents(
            confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false),
            TrackedNativeComponents(arm = SduiExperiment.LIVERY),
        )
    }
    MaterialTheme {
        PreviewImages {
            Column { content(components) }
        }
    }
}
