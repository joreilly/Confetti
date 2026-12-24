package dev.johnoreilly.confetti.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.tv.AgendaState
import dev.johnoreilly.confetti.tv.KioskConfig
import dev.johnoreilly.confetti.tv.RoomStatus
import dev.johnoreilly.confetti.tv.TvClock
import dev.johnoreilly.confetti.tv.TvConferenceData
import dev.johnoreilly.confetti.tv.TvRepository
import dev.johnoreilly.confetti.tv.TvSession
import dev.johnoreilly.confetti.tv.agendaAt
import dev.johnoreilly.confetti.tv.laterToday
import dev.johnoreilly.confetti.tv.minutesUntil
import dev.johnoreilly.confetti.tv.progress
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.math.ceil
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A display left running all day: it reloads the schedule every few minutes (keeping the last good
 * copy if the network drops) and works out "now" every 30 seconds.
 */
@Composable
fun DisplayScreen(config: KioskConfig, repository: TvRepository, clock: TvClock) {
    var data by remember(config) { mutableStateOf<TvConferenceData?>(null) }
    var offline by remember(config) { mutableStateOf(false) }
    var firstLoadError by remember(config) { mutableStateOf<String?>(null) }

    LaunchedEffect(config) {
        // Cached data first so a restart shows something at once, then keep it fresh.
        runCatching { repository.conferenceData(config.conferenceId, FetchPolicy.CacheFirst) }
            .onSuccess { data = it }
        while (true) {
            runCatching { repository.conferenceData(config.conferenceId, FetchPolicy.NetworkOnly) }
                .onSuccess { data = it; offline = false; firstLoadError = null }
                .onFailure {
                    offline = true
                    if (data == null) firstLoadError = it.message ?: "network error"
                }
            delay(5.minutes)
        }
    }

    val current = data
    if (current == null) {
        Message(firstLoadError?.let { "Couldn't load the schedule: $it" } ?: "Loading…")
        return
    }

    val timeZone = remember(current.timezone) { TimeZone.of(current.timezone) }
    var now by remember { mutableStateOf(clock.now(timeZone)) }
    LaunchedEffect(timeZone) {
        while (true) {
            now = clock.now(timeZone)
            delay(30.seconds)
        }
    }

    val state = agendaAt(current.sessions, current.rooms, now, onlyRoom = config.room)

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
        Header(
            title = config.room ?: current.name,
            subtitle = if (config.room != null) current.name else "Now and next",
            now = now,
            offline = offline,
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f)) {
            when (state) {
                is AgendaState.Live ->
                    if (config.room != null) {
                        RoomDisplay(config.conferenceId, state.rooms.single(), current.sessions, now)
                    } else {
                        HallwayDisplay(config.conferenceId, state.rooms, now)
                    }

                is AgendaState.BeforeConference -> BigNotice(
                    headline = "${current.name} starts ${formatDate(state.firstSession.startsAt.date)}",
                    detail = "First up at ${formatTime(state.firstSession.startsAt)}: ${state.firstSession.title}",
                )

                is AgendaState.BetweenDays -> BigNotice(
                    headline = "That's all for today",
                    detail = "Back ${formatDate(state.nextSession.startsAt.date)} at " +
                        "${formatTime(state.nextSession.startsAt)}: ${state.nextSession.title}",
                )

                AgendaState.Ended -> BigNotice(
                    headline = "Thanks for coming to ${current.name}",
                    detail = "See you next time!",
                )
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, now: LocalDateTime, offline: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatTime(now), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            if (offline) {
                Text("Offline – showing saved schedule", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Every room's now and next, in a grid sized to fit the screen without scrolling. */
@Composable
internal fun HallwayDisplay(conference: String, rooms: List<RoomStatus>, now: LocalDateTime) {
    val columns = when {
        rooms.size <= 3 -> rooms.size
        rooms.size <= 8 -> ceil(rooms.size / 2.0).toInt()
        else -> 4
    }.coerceAtLeast(1)
    val rows = rooms.chunked(columns)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { RoomCard(conference, it, now, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RoomCard(conference: String, status: RoomStatus, now: LocalDateTime, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            status.room,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val current = status.now
        if (current != null) {
            // The conference's session design where Livery draws one; the TV's own lines otherwise.
            LocalTvComponents.current.SessionCard(conference, current, live = true, Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(
                        listOf("NOW · ${formatTime(current.startsAt)}–${formatTime(current.endsAt)}", current.speakerNames())
                            .filter { it.isNotEmpty() }
                            .joinToString(" · "),
                    )
                    Text(current.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            ProgressBar(progress(current, now))
        } else {
            Label("NOW")
            Text("Free", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        status.next?.let { next ->
            // Read as one item: rooms often share a start time, so the label alone doesn't say which session.
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("NEXT · ${startsIn(next, now)}")
                Text(next.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One room outside its door or on its projector between talks. */
@Composable
private fun RoomDisplay(conference: String, status: RoomStatus, sessions: List<TvSession>, now: LocalDateTime) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(
            Modifier
                .weight(1.6f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val current = status.now
            if (current != null) {
                Label("NOW · ${formatTime(current.startsAt)}–${formatTime(current.endsAt)}")
                Text(current.title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Speakers(current, photoSize = 56.dp)
                Spacer(Modifier.weight(1f))
                ProgressBar(progress(current, now))
            } else {
                val next = status.next
                Label("UP NEXT · ${next?.let { startsIn(it, now) } ?: ""}")
                Text(next?.title ?: "Free", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                next?.let { Speakers(it, photoSize = 56.dp) }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val next = status.next.takeIf { status.now != null }
            if (next != null) {
                Label("NEXT · ${startsIn(next, now)}")
                // The conference's session design where Livery draws one; the TV's own lines otherwise.
                LocalTvComponents.current.SessionCard(conference, next, live = false, Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(next.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        SpeakerNames(next, MaterialTheme.typography.titleMedium)
                    }
                }
            }
            val shown = setOfNotNull(status.now?.id, status.next?.id)
            val later = laterToday(sessions, status.room, now, skip = shown)
            if (later.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Label("LATER TODAY")
                later.take(5).forEach {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(formatTime(it.startsAt), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(it.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun BigNotice(headline: String, detail: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(headline, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(detail, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SpeakerNames(session: TvSession, style: androidx.compose.ui.text.TextStyle) {
    if (session.speakers.isEmpty()) return
    Text(
        session.speakers.joinToString { it.name },
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Speakers(session: TvSession, photoSize: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        session.speakers.take(3).forEach { speaker ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(photoSize).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(speaker.name.initials(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (speaker.photoUrl != null) {
                        AsyncImage(
                            model = speaker.photoUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Text(speaker.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

private fun startsIn(session: TvSession, now: LocalDateTime): String {
    val minutes = minutesUntil(session.startsAt, now)
    return when {
        minutes <= 0 -> "starting now"
        minutes < 60 -> "in $minutes min"
        else -> "at ${formatTime(session.startsAt)}"
    }
}

internal fun formatTime(time: LocalDateTime): String =
    "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"

private fun TvSession.speakerNames() = speakers.joinToString { it.name }

private fun String.initials() =
    split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
