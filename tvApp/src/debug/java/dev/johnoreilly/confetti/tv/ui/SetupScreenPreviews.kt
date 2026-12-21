package dev.johnoreilly.confetti.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.tv.TvConference
import kotlinx.datetime.LocalDate

private fun conference(name: String, vararg days: String) =
    TvConference(id = name.lowercase().replace(' ', '-'), name = name, days = days.map(LocalDate::parse))

private val conferences = listOf(
    conference("droidcon London 2026", "2026-12-10", "2026-12-11"),
    conference("DevFest Lyon 2026", "2026-12-04"),
    conference("Droidcon India 2026", "2026-11-20"),
    conference("Android Dev Summit Extended London 2026", "2026-10-28"),
    conference("droidcon Lisbon 2026", "2026-10-20", "2026-10-21"),
    conference("next.app devCon Berlin 2026", "2026-10-07", "2026-10-09"),
    conference("droidcon USA 2026", "2026-07-16", "2026-07-17"),
    conference("KotlinConf 2026", "2026-05-20", "2026-05-22"),
    conference("AndroidMakers by droidcon 2026", "2026-04-09", "2026-04-10"),
)

@Composable
private fun ChooseConference() {
    ConfettiTvTheme {
        SetupScaffold(
            title = "Choose a conference",
            subtitle = "This TV will keep showing its agenda. Press Back on the display to change it.",
        ) {
            ConferenceChoices(conferences, onConferenceChosen = {})
        }
    }
}

/** A 1080p TV: 960×540dp at xhdpi. */
@Preview(device = "spec:width=960dp,height=540dp,dpi=320")
@Composable
private fun ChooseConferenceTvPreview() = ChooseConference()

/** A narrow window (the activity render, a phone-sized emulator): fewer columns, names still whole. */
@Preview(widthDp = 500, heightDp = 1000)
@Composable
private fun ChooseConferenceNarrowPreview() = ChooseConference()
