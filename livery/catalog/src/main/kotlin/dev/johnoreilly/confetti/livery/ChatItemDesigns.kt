package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.border
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

/*
 * A session or speaker under an answer in the assistant's chat (`confetti/chat-item@1`): each
 * conference's own session and speaker cards made small, one line of when and where over the title,
 * so the answer above still leads. They share the layout, and a [ChatItemLook] is what differs: the
 * surface, how the time is set, and the photo's frame, each taken from that conference's cards.
 */

/** What a conference's small cards take from its large ones: its chat items, and its schedule cards ([ScheduleCardDesigns]). */
internal class ChatItemLook(
    val colors: @Composable () -> BrandColors,
    val titleWeight: FontWeight,
    val surface: RemoteModifier.(BrandColors) -> RemoteModifier,
    val time: @Composable (RemoteString, BrandColors) -> Unit,
    /** The frame's shape, the photo's inside it, and what shows between them. */
    val frame: RemoteShape,
    val photo: RemoteShape = frame,
    val framed: (RemoteModifier.(BrandColors) -> RemoteModifier)? = null,
)

/** The base card: tonal, with the time in the conference's colour. */
internal val ConfettiChatItem = ChatItemLook(
    colors = { brandColors(Confetti) },
    titleWeight = FontWeight.SemiBold,
    surface = { c -> clip(RemoteRoundedCornerShape(12.rdp)).background(c.surface) },
    time = { time, c -> Label(time, c.primary, size = 11, weight = FontWeight.SemiBold) },
    frame = RemoteCircleShape,
)

/** droidcon's green rule down the side, Space Mono and square framed photo. */
internal val DroidconChatItem = ChatItemLook(
    colors = { brandColors(Droidcon) },
    titleWeight = FontWeight.Bold,
    surface = { c ->
        clip(RemoteRoundedCornerShape(6.rdp)).background(c.primary).padding(start = 3.rdp).background(c.surface)
    },
    time = { time, c -> Label(time, c.primary, size = 11) },
    frame = RemoteRoundedCornerShape(5.rdp),
    photo = RemoteRoundedCornerShape(3.rdp),
    framed = { c -> background(c.primary) },
)

/** KotlinConf's purple outline, time pill and gradient ring. */
internal val KotlinConfChatItem = ChatItemLook(
    colors = { brandColors(KotlinConf) },
    titleWeight = FontWeight.Bold,
    surface = { c ->
        clip(RemoteRoundedCornerShape(16.rdp)).background(c.surface).border(1.5f.rdp, c.primary, RemoteRoundedCornerShape(16.rdp))
    },
    time = { time, c ->
        RemoteBox(RemoteModifier.clip(RemoteCircleShape).background(c.primary).padding(horizontal = 8.rdp, vertical = 1.rdp)) {
            Label(time, c.onPrimary, size = 11, weight = FontWeight.SemiBold)
        }
    },
    frame = RemoteCircleShape,
    framed = { c -> background(kotlinGradient(c, drift = false)) },
)

/** Android Makers' fine outline, the time on the ticket stub's coral tint, and its coral ring. */
internal val AndroidMakersChatItem = ChatItemLook(
    colors = { lookColors(AndroidMakersLook) },
    titleWeight = FontWeight.Bold,
    surface = { c -> outlined(c, corner = 14) },
    time = { time, c ->
        RemoteBox(
            RemoteModifier.clip(RemoteRoundedCornerShape(5.rdp)).background(tint(AndroidMakersLook.primary, 0.24f)).padding(horizontal = 6.rdp, vertical = 1.rdp),
        ) { Label(time, c.onSurface, size = 11) } // coral text is too faint on a dark card
    },
    frame = RemoteCircleShape,
    framed = { c -> background(c.primary) },
)

/** DevFest's fine outline, and its four dots before the time. */
internal val DevFestChatItem = ChatItemLook(
    colors = { lookColors(DevFestLook) },
    titleWeight = FontWeight.SemiBold,
    surface = { c -> outlined(c, corner = 12) },
    time = { time, c ->
        Dots(c, size = 4)
        Label(time, c.onSurface, size = 11) // the look's fixed blue is too faint on a dark card
    },
    frame = RemoteCircleShape,
)

private fun RemoteModifier.outlined(c: BrandColors, corner: Int): RemoteModifier {
    val shape = RemoteRoundedCornerShape(corner.rdp)
    return clip(shape).background(c.surface).border(1.rdp, c.onSurface.copy(alpha = 0.14f.rf), shape)
}

val ChatItemDesigns: List<DesignDef> = listOf(
    chatItem(Confetti, "Confetti", "default", ConfettiChatItem),
    chatItem(Droidcon, "droidcon", "default", DroidconChatItem),
    chatItem(KotlinConf, "KotlinConf", "kotlinconf", KotlinConfChatItem),
    // In the base catalog, for the conferences their audience matches, as their other designs are.
    chatItem(AndroidMakersLook, "Android Makers", "androidmakers", AndroidMakersChatItem, id = "androidmakers"),
    chatItem(DevFestLook, "DevFest", "devfest", DevFestChatItem, id = "devfest"),
)

/** [id]: null for a series' own design, else the look's name, also its variant and its conferences' id prefix. */
private fun chatItem(brand: ConferenceBrand, title: String, example: String, look: ChatItemLook, id: String? = null) = DesignDef(
    "${id ?: brand.series}-chat-item", ChatItemContract, brand, "$title chat item", example,
    // Tall enough for a two-line title and a summary at its limit, in the widest of the faces.
    listOf(TemplateDef("in-app", IN_APP_CHAT, 340, 300) {
        with(ContractScope(ChatItemContract, brand)) { ChatItem(look) }
    }),
    variant = id ?: "default",
    audience = id?.let { mapOf(ConferenceSeries.CONFERENCE_FACT to "$it*") }.orEmpty(),
)

@Composable
context(_: ContractScope<ChatItemContract>)
private fun ChatItem(look: ChatItemLook) {
    val c = look.colors()
    val surface = look.surface
    val title = text { title }
    val time = text { time }
    val detail = text { detail }
    val summary = text { summary }
    val expanded = flag { expanded }
    val person = flag { person }
    RemoteRow(modifier = RemoteModifier.fillMaxWidth().surface(c).clickable(action { open }).padding(start = 12.rdp)) {
        RemoteBox(RemoteModifier.visibility(person.visibleIf()).padding(top = 8.rdp, end = 10.rdp, bottom = 8.rdp)) {
            Photo(look, c)
        }
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(top = 8.rdp, bottom = 8.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(2.rdp),
        ) {
            RemoteRow(
                modifier = RemoteModifier.fillMaxWidth().visibility(time.isNotEmpty.visibleIf()),
                verticalAlignment = RemoteAlignment.CenterVertically,
                horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
            ) {
                look.time(time, c)
                Label(detail, c.muted, size = 11, weight = FontWeight.Medium, modifier = RemoteModifier.weight(1f.rf))
            }
            Label(title, c.onSurface, size = 14, weight = look.titleWeight, maxLines = 2)
            Label(detail, c.muted, size = 12, weight = FontWeight.Normal, modifier = RemoteModifier.visibility(time.isNotEmpty.not().visibleIf()))
            Label(
                summary, c.onSurface, size = 12, weight = FontWeight.Normal, maxLines = 12,
                modifier = RemoteModifier.visibility(expanded.visibleIf()).padding(top = 4.rdp),
            )
        }
        RemoteBox(
            modifier = RemoteModifier
                .visibility(summary.isNotEmpty.visibleIf())
                .size(48.rdp, 48.rdp)
                .widgetAction(action { toggle }, expanded.select("Show less about ".rs, "Show more about ".rs) + title),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteBox(RemoteModifier.size(12.rdp, 7.rdp).chevron(expanded, c.muted)) {}
        }
    }
}

/** The speaker's photo, in the frame the conference's speaker card draws it in. */
@Composable
context(_: ContractScope<ChatItemContract>)
private fun Photo(look: ChatItemLook, c: BrandColors) {
    val framed = look.framed
    val frame = RemoteModifier.size(PHOTO_SIZE.rdp, PHOTO_SIZE.rdp).clip(look.frame)
    val inner = if (framed == null) PHOTO_SIZE else PHOTO_SIZE - 4
    RemoteBox(modifier = if (framed == null) frame else frame.framed(c), contentAlignment = RemoteAlignment.Center) {
        RemoteImage(
            bitmap = image(inner) { photo },
            contentDescription = null,
            modifier = RemoteModifier.size(inner.rdp, inner.rdp).clip(look.photo).background(c.surface).silhouette(c.muted),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
    }
}

private const val PHOTO_SIZE = 38

/** A head and shoulders under the photo: what shows while it loads, or for a speaker without one. */
internal fun RemoteModifier.silhouette(color: RemoteColor): RemoteModifier = drawWithContent {
    val paint = RemotePaint { this.color = color.copy(alpha = 0.45f.rf) }
    drawCircle(paint, width * 0.18f, RemoteOffset(width / 2f, height * 0.38f))
    drawCircle(paint, width * 0.34f, RemoteOffset(width / 2f, height * 0.98f))
    drawContent()
}

/** A down arrow, up while [expanded]. Drawn, since not every catalog face has the glyph. */
private fun RemoteModifier.chevron(expanded: RemoteBoolean, color: RemoteColor): RemoteModifier = drawWithContent {
    val paint = RemotePaint {
        this.color = color
        style = RemotePaintingStyle.Stroke
        strokeWidth = 2.rdp.toPx()
    }
    val ends = expanded.select(height, 0f.rf)
    val tip = RemoteOffset(width / 2f, expanded.select(0f.rf, height))
    drawLine(paint, RemoteOffset(0f.rf, ends), tip)
    drawLine(paint, tip, RemoteOffset(width, ends))
}
