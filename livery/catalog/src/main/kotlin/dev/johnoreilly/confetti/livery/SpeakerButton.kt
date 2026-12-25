package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteShape
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * How a conference draws a [SpeakerButton]: the photo's frame is its speaker cards' ([ChatItemLook]).
 * @property tint how much of the conference's colour the button is filled with.
 */
internal class SpeakerButtonLook(val card: ChatItemLook, val shape: RemoteShape = RemoteCircleShape, val tint: Float = 0.12f)

internal val ConfettiSpeakerButton = SpeakerButtonLook(ConfettiChatItem)
internal val DroidconSpeakerButton = SpeakerButtonLook(DroidconChatItem, RemoteRoundedCornerShape(5.rdp))
internal val KotlinConfSpeakerButton = SpeakerButtonLook(KotlinConfChatItem, tint = 0.16f)
internal val AndroidMakersSpeakerButton = SpeakerButtonLook(AndroidMakersChatItem, tint = 0.16f)
internal val DevFestSpeakerButton = SpeakerButtonLook(DevFestChatItem)

/**
 * A speaker, small, for any design that lists a session's speakers: their photo in the conference's
 * frame and their name, on a tint of its colour. All of it is one tap target, [open], as tall as the
 * photo and 4dp more. A silhouette shows while the photo loads, and for a speaker without one.
 *
 * It takes values rather than a contract's inputs, so each contract keeps its own names for them. A
 * contract needs the speaker's name, their id for [open], and a photo, which is a top-level input
 * (one for each speaker): see [ScheduleCardContract].
 */
@Composable
internal fun SpeakerButton(
    look: SpeakerButtonLook,
    c: BrandColors,
    name: RemoteString,
    photo: RemoteImageBitmap,
    open: RemoteAction,
    photoDp: Int = 24,
    modifier: RemoteModifier = RemoteModifier,
) {
    RemoteRow(
        modifier = modifier
            .clip(look.shape)
            .background(c.primary.copy(alpha = look.tint.rf))
            .widgetAction(open, name)
            .padding(start = 2.rdp, top = 2.rdp, end = 10.rdp, bottom = 2.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        SpeakerPhoto(look, c, photo, photoDp)
        Label(name, c.onSurface, size = 12, weight = FontWeight.Medium)
    }
}

/** A [SpeakerButton] of the photo alone, for more speakers than there is room to name: [name] is what a screen reader says. */
@Composable
internal fun SpeakerPhotoButton(
    look: SpeakerButtonLook,
    c: BrandColors,
    name: RemoteString,
    photo: RemoteImageBitmap,
    open: RemoteAction,
    photoDp: Int = 32,
    modifier: RemoteModifier = RemoteModifier,
) {
    RemoteBox(modifier.clip(look.card.frame).widgetAction(open, name)) { SpeakerPhoto(look, c, photo, photoDp) }
}

@Composable
private fun SpeakerPhoto(look: SpeakerButtonLook, c: BrandColors, photo: RemoteImageBitmap, photoDp: Int) {
    val framed = look.card.framed
    val frame = RemoteModifier.size(photoDp.rdp, photoDp.rdp).clip(look.card.frame)
    val inner = if (framed == null) photoDp else photoDp - 3
    RemoteBox(modifier = if (framed == null) frame else frame.framed(c), contentAlignment = RemoteAlignment.Center) {
        RemoteBox(RemoteModifier.size(inner.rdp, inner.rdp).clip(look.card.photo).background(c.surface).silhouette(c.muted)) {
            RemoteImage(
                bitmap = photo,
                contentDescription = null,
                modifier = RemoteModifier.fillMaxSize(),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
    }
}
