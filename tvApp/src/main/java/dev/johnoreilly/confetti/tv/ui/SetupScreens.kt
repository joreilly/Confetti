package dev.johnoreilly.confetti.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.johnoreilly.confetti.tv.TvConference
import dev.johnoreilly.confetti.tv.TvConferenceData
import dev.johnoreilly.confetti.tv.TvRepository
import kotlinx.datetime.LocalDate

/** Loading, loaded or failed, for the screens that fetch once when shown. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Loaded<T>(val value: T) : Load<T>
    data class Failed(val error: Throwable) : Load<Nothing>
}

@Composable
fun ChooseConferenceScreen(
    repository: TvRepository,
    onConferenceChosen: (TvConference) -> Unit,
) {
    val state by produceState<Load<List<TvConference>>>(Load.Loading, repository) {
        value = runCatching { repository.conferences() }
            .fold({ Load.Loaded(it) }, { Load.Failed(it) })
    }

    SetupScaffold(
        title = "Choose a conference",
        subtitle = "This TV will keep showing its agenda. Press Back on the display to change it.",
    ) {
        LoadContent(state) { conferences ->
            ConferenceChoices(conferences, onConferenceChosen)
        }
    }
}

/** The conferences, newest first, as a grid of cards: each one's full name and its dates. */
@Composable
internal fun ConferenceChoices(conferences: List<TvConference>, onConferenceChosen: (TvConference) -> Unit) {
    ChoiceGrid(
        items = conferences,
        label = { it.name },
        detail = { formatDays(it.days) },
        onClick = onConferenceChosen,
    )
}

@Composable
fun ChooseDisplayScreen(
    conference: TvConference,
    repository: TvRepository,
    onDisplayChosen: (room: String?) -> Unit,
) {
    val state by produceState<Load<TvConferenceData>>(Load.Loading, conference.id) {
        value = runCatching { repository.conferenceData(conference.id) }
            .fold({ Load.Loaded(it) }, { Load.Failed(it) })
    }

    SetupScaffold(
        title = conference.name,
        subtitle = "What should this TV show?",
    ) {
        LoadContent(state) { data ->
            val choices = listOf<String?>(null) + data.rooms
            ChoiceGrid(
                items = choices,
                label = { it ?: "Hallway display" },
                detail = { if (it == null) "Now and next in every room" else "This room's now, next and later" },
                onClick = onDisplayChosen,
            )
        }
    }
}

@Composable
internal fun SetupScaffold(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 58.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.padding(top = 16.dp)) { content() }
    }
}

@Composable
private fun <T> LoadContent(state: Load<T>, content: @Composable (T) -> Unit) {
    when (state) {
        Load.Loading -> Message("Loading…")
        is Load.Failed -> Message("Couldn't load: ${state.error.message ?: "network error"}")
        is Load.Loaded -> content(state.value)
    }
}

@Composable
fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun <T> ChoiceGrid(
    items: List<T>,
    label: (T) -> String,
    detail: (T) -> String,
    onClick: (T) -> Unit,
) {
    val firstItem = remember { FocusRequester() }
    LazyVerticalGrid(
        // As many columns as fit cards wide enough for a conference name at titleLarge: three on a
        // 960dp TV, fewer on a narrower window, so a name is never squeezed to a few letters.
        columns = GridCells.Adaptive(minSize = ChoiceMinWidth),
        contentPadding = PaddingValues(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(items) { index, item ->
            Card(
                onClick = { onClick(item) },
                modifier = Modifier
                    .fillMaxWidth()
                    // Grows for a name that wraps, so the dates under it are never clipped.
                    .heightIn(min = 120.dp)
                    .then(if (index == 0) Modifier.focusRequester(firstItem) else Modifier),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        label(item),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(detail(item), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    // D-pad users need somewhere to start: focus the first choice as soon as the grid appears.
    LaunchedEffect(items) {
        if (items.isNotEmpty()) runCatching { firstItem.requestFocus() }
    }
}

/** The narrowest a choice card gets: wide enough for "droidcon London 2026" on a line or two. */
private val ChoiceMinWidth = 260.dp

private fun formatDays(days: List<LocalDate>): String {
    val first = days.minOrNull() ?: return ""
    val last = days.max()
    return if (first == last) formatDate(first) else "${formatDate(first)} – ${formatDate(last)}"
}

internal fun formatDate(date: LocalDate): String {
    val month = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${date.day} $month ${date.year}"
}
