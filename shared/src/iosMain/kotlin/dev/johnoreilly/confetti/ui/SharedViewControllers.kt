package dev.johnoreilly.confetti.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.ComposeUIViewController
import dev.johnoreilly.confetti.presentation.ConferencesComponent
import dev.johnoreilly.confetti.di.IosGraph
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.ui.sessions.SessionDetailViewShared
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import platform.UIKit.UIViewController

fun SessionDetailsViewController(graph: IosGraph, conference: String, session: SessionDetails, conferenceThemeColor: String?, onSpeakerClick: (speakerId: String) -> Unit): UIViewController =
    ComposeUIViewController {
        WithConferenceComponents(graph) {
            contextOf<ConferenceComponents>().ConferenceTheme(conference, conferenceThemeColor) {
                SessionDetailViewShared(conference, session, onSpeakerClick)
            }
        }
    }


fun ConferenceListViewController(component: ConferencesComponent): UIViewController =

    ComposeUIViewController {
        MaterialTheme {
            ConferenceListView(component)
        }
    }
