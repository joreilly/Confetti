package dev.johnoreilly.confetti.livery

import android.content.Context
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.ui.livery.previewLiveryHttpClient
import kotlinx.datetime.LocalDateTime

/** Bundled templates and a fixed clock for the launcher and Glance Wear preview renderers. */
fun widgetPreviewStyling(context: Context) =
    confettiLiveryStyling(context, previewLiveryHttpClient(), refresh = false)

fun widgetPreviewSession(conference: String = "preview") = NextSession.Session(
    conference,
    sessionDetails.copy(title = "Building adaptive apps with Compose", room = sessionDetails.room?.copy(name = "Hall 1")),
    LocalDateTime.parse("2023-04-13T14:10"),
)
