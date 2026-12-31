package dev.johnoreilly.confetti.ui.speakers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.johnoreilly.confetti.ui.component.ShrinkToFit
import coil3.compose.SubcomposeAsyncImage
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.preview.MobilePreviews
import dev.johnoreilly.confetti.preview.longNameSpeakers
import dev.johnoreilly.confetti.preview.sampleSpeakers


import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.ui.LocalBottomNavigationPadding
import dev.johnoreilly.confetti.ui.markOpenDetail
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.SpeakerCardModel
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.ui.icons.MaterialSymbols
import dev.johnoreilly.confetti.ui.sharedSpeakerPhoto
import dev.johnoreilly.confetti.ui.growsInto

@Composable
context(components: ConferenceComponents)
fun SpeakerGridView(
    conference: String,
    speakers: List<SpeakerDetails>,
    navigateToSpeaker: (id: String) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(components.speakerGridMinCellWidth(conference)),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 16.dp + LocalBottomNavigationPadding.current
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = {
            items(speakers) { speaker ->
                Box(
                    modifier = Modifier
                        .markOpenDetail(ConferencePage.Speaker(speaker.id), outset = 4.dp)
                        .growsInto(ConferencePage.Speaker(speaker.id))
                ) {
                    components.SpeakerCard(SpeakerCardModel(conference, speaker, navigateToSpeaker))
                }
            }
        }
    )
}

/** Confetti's own card for a speaker in the grid. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SpeakerGridItem(speaker: SpeakerDetails, navigateToSpeaker: (id: String) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { navigateToSpeaker(speaker.id) },
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SubcomposeAsyncImage(
                model = speaker.avatarUrl(),
                contentDescription = speaker.name,
                loading = {
                    LoadingIndicator(Modifier.size(32.dp))
                },
                error = {
                    Icon(
                        imageVector = MaterialSymbols.Person,
                        contentDescription = speaker.name,
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .sharedSpeakerPhoto(speaker.id)
                    .size(80.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = speaker.name,
                // Line height relative to the font size, so it shrinks with ShrinkToFit (16sp/24sp).
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 1.5.em),
                textAlign = TextAlign.Center,
                // Two lines, shrunk to fit whole words; a surname too long even at the smallest
                // size (a large font scale in a narrow cell) wraps onto a third rather than being cut.
                maxLines = 3,
                autoSize = ShrinkToFit(min = 12.sp, max = MaterialTheme.typography.titleMedium.fontSize, lines = 2),
                overflow = TextOverflow.Ellipsis
            )
            speaker.tagline?.let { company ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = company,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@MobilePreviews
@Composable
internal fun SpeakerGridViewLoadedPreview() {
    ComponentsPreview {
        SpeakerGridView(
            conference = "kotlinconf2023",
            speakers = sampleSpeakers,
            navigateToSpeaker = {},
        )
    }
}

/** Long names shrink to fit two lines of whole words. */
@MobilePreviews
@Composable
internal fun SpeakerGridViewLongNamesPreview() {
    ComponentsPreview {
        SpeakerGridView(
            conference = "kotlinconf2023",
            speakers = longNameSpeakers,
            navigateToSpeaker = {},
        )
    }
}

/** At a large font even the smallest size can't fit some surnames: they wrap onto a third line. */
@Preview(name = "Phone (small), font x1.3", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
internal fun SpeakerGridViewLongNamesLargeFontPreview() {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
        SpeakerGridViewLongNamesPreview()
    }
}

@Preview(name = "Empty", widthDp = 411, heightDp = 914, showBackground = true)
@Composable
internal fun SpeakerGridViewEmptyPreview() {
    ComponentsPreview {
        SpeakerGridView(
            conference = "kotlinconf2023",
            speakers = emptyList(),
            navigateToSpeaker = {},
        )
    }
}