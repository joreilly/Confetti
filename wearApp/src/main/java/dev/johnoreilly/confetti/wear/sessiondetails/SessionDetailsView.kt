package dev.johnoreilly.confetti.wear.sessiondetails

import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewLargeRound
import androidx.wear.compose.ui.tooling.preview.WearPreviewSmallRound
import dev.johnoreilly.confetti.presentation.SessionDetailsUiState
import ee.schimke.composeai.preview.ScrollMode
import ee.schimke.composeai.preview.ScrollingPreview
import dev.johnoreilly.confetti.wear.components.bodyTextItems
import dev.johnoreilly.confetti.wear.components.bodyTextModifier
import dev.johnoreilly.confetti.wear.components.ScreenHeader
import dev.johnoreilly.confetti.wear.components.SessionSpeakerChip
import dev.johnoreilly.confetti.wear.preview.ConfettiPreviewScaffold
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import kotlinx.datetime.toJavaLocalDateTime
import java.time.format.DateTimeFormatter

context(components: WearComponents)
@Composable
fun SessionDetailView(
    uiState: SessionDetailsUiState,
    columnState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    navigateToSpeaker: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("eeee HH:mm") }
    val transformationSpec = rememberTransformationSpec()
    ScreenScaffold(
        modifier = modifier,
        scrollState = columnState,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(columnState)
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = columnState,
            contentPadding = contentPadding,
        ) {
            when (uiState) {
                is SessionDetailsUiState.Success -> {
                    val session = uiState.sessionDetails

                    // The title and the time: one slot, the conference's design where it has one.
                    item {
                        val headerModifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding
                            )
                        components.SessionHeader(
                            conference = uiState.conference,
                            session = session,
                            modifier = headerModifier,
                        ) {
                            Column(headerModifier) {
                                ScreenHeader(
                                    modifier = Modifier.fillMaxWidth(),
                                    text = session.title,
                                    transformation = SurfaceTransformation(transformationSpec),
                                )
                                val time = remember(session.startsAt) {
                                    timeFormatter.format(session.startsAt.toJavaLocalDateTime())
                                }
                                Text(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                    text = time,
                                )
                            }
                        }
                    }

                    session.sessionDescription?.let { description ->
                        bodyTextItems(
                            text = description,
                            transformationSpec = transformationSpec,
                            keyPrefix = "description",
                        )
                    }

                    items(session.speakers) { speaker ->
                        SessionSpeakerChip(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(
                                    ButtonDefaults.minimumVerticalListContentPadding
                                ),
                            speaker = speaker.sessionSpeakerDetails,
                            navigateToSpeaker = navigateToSpeaker,
                            transformation = SurfaceTransformation(transformationSpec),
                        )
                    }
                }

                else -> {}
            }
        }
    }
}

@WearPreviewLargeRound
@WearPreviewSmallRound
@ScrollingPreview(modes = [ScrollMode.END, ScrollMode.LONG])
@Composable
fun SessionDetailViewPreview() {
    ConfettiPreviewScaffold {
        SessionDetailView(
            uiState = SessionDetailsUiState.Success(
                conference = TestFixtures.conference,
                sessionDetails = TestFixtures.sessionDetails,
            ),
            navigateToSpeaker = {},
        )
    }
}
