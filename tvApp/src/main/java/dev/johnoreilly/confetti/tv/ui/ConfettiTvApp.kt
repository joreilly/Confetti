package dev.johnoreilly.confetti.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.johnoreilly.confetti.tv.KioskConfig
import dev.johnoreilly.confetti.tv.KioskSettings
import dev.johnoreilly.confetti.tv.TvClock
import dev.johnoreilly.confetti.tv.TvConference
import dev.johnoreilly.confetti.tv.TvRepository

private sealed interface Screen {
    data object ChooseConference : Screen
    data class ChooseDisplay(val conference: TvConference) : Screen
    data class Display(val config: KioskConfig) : Screen
}

/**
 * Set-up happens once with the remote: pick a conference, then the hallway display (every room)
 * or one room's display. The choice is saved, so the TV comes straight back to it after a restart.
 * Back on a display returns to set-up.
 */
@Composable
fun ConfettiTvApp(repository: TvRepository, settings: KioskSettings, clock: TvClock) {
    var screen: Screen by remember {
        mutableStateOf(settings.load()?.let { Screen.Display(it) } ?: Screen.ChooseConference)
    }

    ConfettiTvTheme {
        when (val current = screen) {
            Screen.ChooseConference -> ChooseConferenceScreen(
                repository = repository,
                onConferenceChosen = { screen = Screen.ChooseDisplay(it) },
            )

            is Screen.ChooseDisplay -> {
                BackHandler { screen = Screen.ChooseConference }
                ChooseDisplayScreen(
                    conference = current.conference,
                    repository = repository,
                    onDisplayChosen = { room ->
                        val config = KioskConfig(current.conference.id, current.conference.name, room)
                        settings.save(config)
                        screen = Screen.Display(config)
                    },
                )
            }

            is Screen.Display -> {
                BackHandler {
                    settings.clear()
                    screen = Screen.ChooseConference
                }
                DisplayScreen(config = current.config, repository = repository, clock = clock)
            }
        }
    }
}
