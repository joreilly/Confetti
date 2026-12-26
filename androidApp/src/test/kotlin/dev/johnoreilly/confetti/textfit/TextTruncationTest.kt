package dev.johnoreilly.confetti.textfit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.preview.longNameSpeakers
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.sessions.SessionItemView
import dev.johnoreilly.confetti.ui.speakers.SpeakerGridView
import org.junit.Assert.assertEquals
import org.junit.Assert.fail

/**
 * Confetti's own screens with long but real-world data, at the narrowest phone width up to a
 * tablet's and at a larger font, checked for text cut sooner than its design allows (see [Fit]).
 * Measures Compose's text layout, so it needs no screenshots to compare.
 */
val TextTruncationTest by testSuite {
    robolectricTestSuite<TextTruncationTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            qualifiers = "w900dp-h1200dp"
        },
    )
}

internal class TextTruncationTestContent : RobolectricTestSuiteContent({
    testFixture { TextTruncationTestFixture() } asContextForEach {
        /** The check itself: a cut text is reported, a whole one isn't, and a cut its fit allows isn't. */
        test("findsCutText") {
            compose.setContent {
                MaterialTheme {
                    Column {
                        Text("Bartholomew Featherstonehaugh", Modifier.width(80.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Ana Lu", Modifier.width(80.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("A tagline far too long for its one line", Modifier.width(80.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            val found = compose.truncations { if (it.startsWith("A tagline")) Fit.AfterLines(1) else Fit.Whole }
            assertEquals(listOf("Bartholomew Featherstonehaugh"), found.map { it.text })
        }

        /** A speaker's name shows in full; the tagline under it gets one line, then "…". */
        test("speakerGridShowsWholeNames") {
            checkAcrossSizes(
            fitOf = { text -> if (speakers.any { it.tagline == text }) Fit.AfterLines(1) else Fit.Whole },
        ) {
            with(NativeComponents()) {
                SpeakerGridView(conference = "droidconlondon2026", speakers = speakers, navigateToSpeaker = {})
            }
        }
        }

        /** A session row shows its title, speakers, room and tags in full: none of it is cut. */
        test("sessionRowShowsEverything") {
            checkAcrossSizes(fitOf = { Fit.Whole }) {
            SessionItemView(
                session = sessionDetails.copy(
                    title = "Building adaptive layouts for foldables, tablets and Chromebooks with Compose Multiplatform",
                    room = sessionDetails.room?.copy(name = "Auditorium 1 (Level 2, North Wing)"),
                ),
                sessionSelected = {},
                isBookmarked = false,
                addBookmark = {},
                removeBookmark = {},
                isLoggedIn = true,
            )
        }
        }
    }
})

private class TextTruncationTestFixture : JUnit4RulesContext() {
    val compose = rule(createComposeRule())

    /** Phone (narrow and common), large phone, tablet portrait and landscape. */
    val widths = listOf(320, 360, 411, 600, 840)
    val fontScales = listOf(1f, 1.3f)

    /**
     * Each case drawn in one composition, switched by state (a test can set its content once), and
     * every truncation reported with the width and font scale it happened at.
     */
    fun checkAcrossSizes(fitOf: (String) -> Fit, content: @Composable () -> Unit) {
        var case by mutableStateOf(widths.first() to fontScales.first())
        compose.setContent {
            val (width, scale) = case
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                MaterialTheme {
                    Box(Modifier.requiredSize(width.dp, 1100.dp)) { content() }
                }
            }
        }
        val problems = buildList {
            for (scale in fontScales) for (width in widths) {
                case = width to scale
                compose.waitForIdle()
                compose.truncations(fitOf).forEach { add("${width}dp, font ×$scale: $it") }
            }
        }
        if (problems.isNotEmpty()) fail("Text cut sooner than its design allows:\n" + problems.distinct().joinToString("\n"))
    }

    val speakers = longNameSpeakers
}
