package dev.johnoreilly.confetti.wear.speakerdetails

import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextDefaults
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.placeholder
import androidx.wear.compose.material3.rememberPlaceholderState
import androidx.wear.compose.ui.tooling.preview.WearPreviewLargeRound
import androidx.wear.compose.ui.tooling.preview.WearPreviewSmallRound
import coil3.compose.SubcomposeAsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ee.schimke.composeai.preview.ScrollMode
import ee.schimke.composeai.preview.ScrollingPreview
import dev.johnoreilly.confetti.decompose.SpeakerDetailsComponent
import dev.johnoreilly.confetti.decompose.SpeakerDetailsUiState
import dev.johnoreilly.confetti.ui.icons.ConfettiIcons
import dev.johnoreilly.confetti.ui.icons.Person
import dev.johnoreilly.confetti.wear.components.InspectionSpeakerImage
import dev.johnoreilly.confetti.wear.components.bodyTextItems
import dev.johnoreilly.confetti.wear.components.bodyTextModifier
import dev.johnoreilly.confetti.wear.components.SectionHeader
import dev.johnoreilly.confetti.wear.preview.ConfettiPreviewScaffold
import dev.johnoreilly.confetti.wear.preview.TestFixtures

context(components: WearComponents)
@Composable
fun SpeakerDetailsRoute(
    component: SpeakerDetailsComponent,
) {
    val uiState by component.uiState.collectAsStateWithLifecycle()
    SpeakerDetailsView(uiState)
}

context(components: WearComponents)
@Composable
fun SpeakerDetailsView(
    uiState: SpeakerDetailsUiState,
    modifier: Modifier = Modifier,
    columnState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
) {
    val placeholderState = rememberPlaceholderState(uiState is SpeakerDetailsUiState.Loading)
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
            if (uiState is SpeakerDetailsUiState.Loading) {
                item {
                    Icon(
                        imageVector = ConfettiIcons.Person,
                        contentDescription = "",
                        modifier = Modifier
                            .graphicsLayer {
                                with(transformationSpec) {
                                    applyContainerTransformation(scrollProgress)
                                }
                            }
                            .transformedHeight(this, transformationSpec)
                            .size(80.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }

                item {
                    SectionHeader(
                        text = "",
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .height(24.dp)
                            .placeholder(placeholderState),
                        transformation = SurfaceTransformation(transformationSpec),
                    )
                }

                item {
                    Text(
                        text = "",
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                with(transformationSpec) {
                                    applyContainerTransformation(scrollProgress)
                                }
                            }
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                TextDefaults.minimumTopListContentPadding,
                                TextDefaults.minimumBottomListContentPadding,
                            )
                            .padding(horizontal = 30.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .height(24.dp)
                            .placeholder(placeholderState)
                    )
                }

                item {
                    Text(
                        modifier = bodyTextModifier(transformationSpec),
                        text = ""
                    )
                }
            } else {
                val success = uiState as? SpeakerDetailsUiState.Success
                val speaker = success?.details

                // The photo, the name and the tagline: one slot, the conference's design where it
                // has one.
                item {
                    val headerModifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                    val native = @Composable {
                        Column(headerModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                            // The photo is decorative: the SectionHeader immediately below already
                            // announces the speaker's name, so labelling the image with it too made a
                            // screen reader read the name twice — DuplicateSpeakableTextCheck flagged it.
                            // Null on every slot also keeps the a11y tree stable: which of
                            // loading/error/success has settled when the tree is scanned is a race, so a
                            // name on only some of them made the finding appear and disappear between runs.
                            SubcomposeAsyncImage(
                                model = speaker?.photoUrl,
                                contentDescription = null,
                                loading = {
                                    // Catalog/@Preview render (LocalInspectionMode): Coil can't fetch the
                                    // photo, so show the bundled speaker photo (or a placeholder) rather
                                    // than a stuck spinner.
                                    if (LocalInspectionMode.current) {
                                        InspectionSpeakerImage(
                                            photoUrl = speaker?.photoUrl,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            shape = RoundedCornerShape(16.dp),
                                        )
                                    } else {
                                        CircularProgressIndicator()
                                    }
                                },
                                error = {
                                    Icon(
                                        imageVector = ConfettiIcons.Person,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(RoundedCornerShape(16.dp)),
                                    )
                                },
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            SectionHeader(
                                modifier = Modifier.fillMaxWidth(),
                                text = speaker?.name ?: "",
                                transformation = SurfaceTransformation(transformationSpec),
                            )
                            if (speaker == null || speaker.tagline != null) {
                                Text(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    text = speaker?.tagline ?: "",
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    if (success == null || speaker == null) {
                        native()
                    } else {
                        components.SpeakerHeader(success.conference, speaker, headerModifier, native)
                    }
                }

                speaker?.bio?.let { bio ->
                    bodyTextItems(
                        text = bio,
                        transformationSpec = transformationSpec,
                        keyPrefix = "bio",
                    )
                }
            }
        }
    }
}

@WearPreviewLargeRound
@WearPreviewSmallRound
@ScrollingPreview(modes = [ScrollMode.END, ScrollMode.LONG])
@Composable
fun SpeakerDetailsViewPreview() {
    ConfettiPreviewScaffold {
        SpeakerDetailsView(
            uiState = SpeakerDetailsUiState.Success(
                conference = TestFixtures.conference,
                details = TestFixtures.JohnOreillySpeakerDetails,
            )
        )
    }
}
