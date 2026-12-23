package dev.johnoreilly.confetti.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.share_copied
import confetti.shared.generated.resources.share_failed
import confetti.shared.generated.resources.share_image
import confetti.shared.generated.resources.share_link
import confetti.shared.generated.resources.share_more_speakers
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SessionSpeakerDetails
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.share.toSharedCard
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import ee.schimke.livery.share.CardSharer
import ee.schimke.livery.share.ShareAs
import ee.schimke.livery.share.ShareResult
import ee.schimke.livery.share.cardSnapshot
import ee.schimke.livery.share.rememberCardSharer
import ee.schimke.livery.share.rememberCardSnapshot
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Shares a session: shows its card in the conference's look, and sends it as that picture or as a
 * link. A receiving app draws one or the other, so the person picks (see Livery's "Sharing cards").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SessionShareSheet(conference: String, conferenceName: String?, session: SessionDetails, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        SessionShare(conference, conferenceName, session)
    }
}

/** The sheet's content: the card as it will be sent, and the two ways to send it. */
@Composable
context(components: ConferenceComponents)
fun SessionShare(
    conference: String,
    conferenceName: String?,
    session: SessionDetails,
    sharer: CardSharer = rememberCardSharer(),
) {
    val snapshot = rememberCardSnapshot()
    val scope = rememberCoroutineScope()
    val background = MaterialTheme.colorScheme.surface
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ShareResult?>(null) }

    fun share(shareAs: ShareAs) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                // Opaque: apps that turn the picture into a JPEG draw clear corners black.
                val png = snapshot.capturePng(background = background)
                result = sharer.share(session.toSharedCard(conference, conferenceName, png), shareAs)
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .clip(MaterialTheme.shapes.large)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
        ) {
            SessionShareCard(conference, conferenceName, session, Modifier.cardSnapshot(snapshot))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { share(ShareAs.Image) }, enabled = !busy) { Text(stringResource(Res.string.share_image)) }
            OutlinedButton(onClick = { share(ShareAs.Link) }, enabled = !busy) { Text(stringResource(Res.string.share_link)) }
        }
        // The platform's share sheet speaks for itself; a copy shows nothing unless we say so.
        val message = when (result) {
            ShareResult.Copied -> Res.string.share_copied
            ShareResult.Failed -> Res.string.share_failed
            ShareResult.Opened, null -> null
        }
        message?.let {
            Text(
                stringResource(it),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * A session as a picture that stands by itself: which conference, the talk and its speakers in the
 * conference's own designs, and where it came from. The same at any screen or text size, so what
 * is sent doesn't depend on whose phone sent it.
 */
@Composable
context(components: ConferenceComponents)
fun SessionShareCard(conference: String, conferenceName: String?, session: SessionDetails, modifier: Modifier = Modifier) {
    val description = listOfNotNull(conferenceName, session.title).joinToString(", ")
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
        Column(
            modifier = modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .pictureOnly(description)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            conferenceName?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            components.SessionHeader(SessionHeaderModel(conference, session, onRoomClick = null))
            session.speakers.take(MAX_SPEAKERS).forEach { speaker ->
                components.ChatItem(speaker.sessionSpeakerDetails.toShareItem(conference))
            }
            if (session.speakers.size > MAX_SPEAKERS) {
                Text(
                    stringResource(Res.string.share_more_speakers, session.speakers.size - MAX_SPEAKERS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Confetti · confetti-app.dev", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What it holds isn't there to tap or to read piece by piece: it is a picture of [description]. */
private fun Modifier.pictureOnly(description: String): Modifier = this
    .clearAndSetSemantics { contentDescription = description }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.pressed != it.previousPressed) it.consume() }
            }
        }
    }

private const val MAX_SPEAKERS = 3

/** A speaker as the conference's small card, with nothing to expand or open. */
private fun SessionSpeakerDetails.toShareItem(conference: String) = ChatItemModel(
    conference = conference,
    id = id,
    title = name,
    time = null,
    detail = listOfNotNull(tagline, company).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null },
    isSpeaker = true,
    photoUrl = avatarUrl(),
    summary = null,
    isExpanded = false,
    onOpen = {},
    onToggle = {},
)

@Preview(widthDp = 411, showBackground = true)
@Composable
internal fun SessionSharePreview() {
    MaterialTheme {
        ComponentsPreview {
            SessionShare("kotlinconf2023", "KotlinConf 2023", sessionDetails, sharer = { _, _ -> ShareResult.Opened })
        }
    }
}
