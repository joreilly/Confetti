package dev.johnoreilly.confetti.tv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.tv.RoomStatus
import dev.johnoreilly.confetti.tv.TvSession
import dev.johnoreilly.confetti.tv.TvSpeaker
import dev.johnoreilly.confetti.tv.livery.LiveryTvComponents
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient

private val now = LocalDateTime.parse("2026-05-21T10:40")

private fun session(id: String, title: String, room: String, start: String, end: String, vararg speakers: String) = TvSession(
    id = id, title = title, room = room,
    startsAt = LocalDateTime.parse("2026-05-21T$start"), endsAt = LocalDateTime.parse("2026-05-21T$end"),
    speakers = speakers.map { TvSpeaker(it, photoUrl = null) },
)

internal val rooms = listOf(
    RoomStatus(
        "Auditorium",
        session("1", "What's new in Kotlin 2.4", "Auditorium", "10:30", "11:15", "Alex Kotlin"),
        session("2", "Compose Multiplatform in production", "Auditorium", "11:30", "12:15", "Jane Doe"),
    ),
    RoomStatus(
        "Room A",
        session("3", "Building adaptive apps with Compose", "Room A", "10:20", "11:00", "Jane Doe", "John Smith"),
        session("4", "Coroutines deep dive", "Room A", "11:20", "12:00", "Sam Flow"),
    ),
    RoomStatus("Room B", null, session("5", "Testing on Android", "Room B", "11:20", "12:00", "Robo Lectric")),
)

@Composable
private fun Hallway(conference: String, components: TvComponents, rooms: List<RoomStatus> = dev.johnoreilly.confetti.tv.ui.rooms) {
    ConfettiTvTheme {
        CompositionLocalProvider(LocalTvComponents provides components) {
            Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
                HallwayDisplay(conference, rooms, now)
            }
        }
    }
}

/** The hallway display's room cards with the TV's own session lines (Livery off). */
@Preview(device = "spec:width=960dp,height=540dp,dpi=320")
@Composable
private fun HallwayNativePreview() = Hallway("kotlinconf2026", NativeTvComponents)

/** The same, with Livery on: each room's session in KotlinConf's session design, from the bundled catalog. */
@Preview(device = "spec:width=960dp,height=540dp,dpi=320")
@Composable
private fun HallwayLiveryKotlinConfPreview() {
    val context = LocalContext.current
    val components = remember(context) {
        LiveryTvComponents(confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false))
    }
    Hallway("kotlinconf2026", components)
}

/** Two rooms: cards wide enough (over 280dp) for the series' in-app session designs. */
@Preview(device = "spec:width=960dp,height=540dp,dpi=320")
@Composable
private fun HallwayLiveryTwoRoomsPreview() {
    val context = LocalContext.current
    val components = remember(context) {
        LiveryTvComponents(confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false))
    }
    Hallway("kotlinconf2026", components, rooms.take(2))
}
