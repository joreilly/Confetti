package dev.johnoreilly.confetti.livery

import android.content.Context
import dev.johnoreilly.confetti.preview.sessionDetails
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient

/** Bundled templates and a fixed clock for the launcher and Glance Wear preview renderers. */
fun widgetPreviewStyling(context: Context) =
    confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false)

fun widgetPreviewSession(conference: String = "preview") = NextSession.Session(
    conference,
    sessionDetails.copy(title = "Building adaptive apps with Compose", room = sessionDetails.room?.copy(name = "Hall 1")),
    LocalDateTime.parse("2023-04-13T14:10"),
)
