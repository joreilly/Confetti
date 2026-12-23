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
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

/*
 * A session or speaker under an answer in the assistant's chat (`confetti/chat-item@1`). The answer
 * leads, so every series draws the same quiet row, on the chat's background, and only the typeface,
 * the rule's colour and the photo's shape are the conference's own.
 */
val ChatItemDesigns: List<DesignDef> = listOf(
    chatItem(Confetti, "Confetti", "default"),
    chatItem(Droidcon, "droidcon", "default", squarePhoto = true),
    chatItem(KotlinConf, "KotlinConf", "kotlinconf"),
)

private fun chatItem(brand: ConferenceBrand, title: String, example: String, squarePhoto: Boolean = false) = DesignDef(
    "${brand.series}-chat-item", ChatItemContract, brand, "$title chat item", example,
    // Tall enough for a two-line title and a summary at its limit, in the widest of the faces.
    listOf(TemplateDef("in-app", IN_APP_CHAT, 340, 280) {
        with(ContractScope(ChatItemContract, brand)) { ChatItemRow(squarePhoto) }
    }),
)

@Composable
context(_: ContractScope<ChatItemContract>)
private fun ChatItemRow(squarePhoto: Boolean) {
    val c = colors()
    val title = text { title }
    val summary = text { summary }
    val expanded = flag { expanded }
    val photoShape = if (squarePhoto) RemoteRoundedCornerShape(4.rdp) else RemoteCircleShape
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().clickable(action { open }).quoteRule(c.primary).padding(start = 12.rdp),
    ) {
        RemoteBox(RemoteModifier.visibility(flag { person }.visibleIf()).padding(top = 8.rdp, end = 10.rdp)) {
            RemoteImage(
                bitmap = image { photo },
                contentDescription = null,
                modifier = RemoteModifier.size(32.rdp, 32.rdp).clip(photoShape).background(c.muted.copy(alpha = 0.3f.rf)),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(top = 6.rdp, bottom = 6.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(1.rdp),
        ) {
            Label(title, c.onSurface, size = 14, weight = FontWeight.Medium, maxLines = 2)
            Label(text { detail }, c.muted, size = 12, weight = FontWeight.Normal)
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

/** A thin rule down the start edge, as a quote has: rows under one answer join into one line. */
private fun RemoteModifier.quoteRule(color: RemoteColor): RemoteModifier = drawWithContent {
    drawContent()
    drawRect(RemotePaint { this.color = color.copy(alpha = 0.5f.rf) }, RemoteOffset(0f.rf, 0f.rf), RemoteSize(2.rdp.toPx(), height))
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
