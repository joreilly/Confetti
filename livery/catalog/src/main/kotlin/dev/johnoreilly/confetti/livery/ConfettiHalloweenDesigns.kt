package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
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
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.PI

/*
 * Spooky Halloween seasonal variants for the base Confetti catalog (`variant = "halloween"`,
 * `automatic = false`). Activated only during `seasons/halloween.json` (or when forced on from
 * Developer Settings → Seasonal variant), alongside the `halloween-light` / `halloween-dark`
 * Material 3 theme packs.
 */

private val MidnightBg = Color(0xFF1A1128)
private val PumpkinGlow = Color(0xFFFF6D00)
private val EctoplasmPurple = Color(0xFF9C4DFF)
private val HarvestMoon = Color(0xFFFFD180)
private val Parchment = Color(0xFFFFF3E0)

val ConfettiHalloweenDesigns: List<DesignDef> = listOf(
    DesignDef(
        id = "confetti-halloween-header",
        contract = ConferenceContract,
        brand = Confetti,
        title = "Confetti Halloween header",
        example = "default",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 250) {
            with(ContractScope(ConferenceContract, Confetti)) { ConfettiHalloweenHeader() }
        }),
        variant = "halloween",
        automatic = false,
        forkedFrom = "confetti-header",
    ),
    DesignDef(
        id = "confetti-halloween-session",
        contract = SessionContract,
        brand = Confetti,
        title = "Confetti Halloween session",
        example = "default",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 150) {
            with(ContractScope(SessionContract, Confetti)) { ConfettiHalloweenSession() }
        }),
        variant = "halloween",
        automatic = false,
        forkedFrom = "confetti-session",
    ),
    DesignDef(
        id = "confetti-halloween-speaker",
        contract = SpeakerContract,
        brand = Confetti,
        title = "Confetti Halloween speaker",
        example = "default",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 130) {
            with(ContractScope(SpeakerContract, Confetti)) { ConfettiHalloweenSpeaker() }
        }),
        variant = "halloween",
        automatic = false,
        forkedFrom = "confetti-speaker",
    ),
    DesignDef(
        id = "confetti-halloween-break",
        contract = BreakContract,
        brand = Confetti,
        title = "Confetti Halloween break",
        example = "default",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 76) { ConfettiHalloweenBreak() }),
        variant = "halloween",
        automatic = false,
        forkedFrom = "confetti-break",
    ),
)

/** Harvest moon and gently drifting ember sparks in the header's upper-right sky. */
private fun RemoteDrawScope.spookyNightSky() {
    val t = RemoteTimeVariables.animationTime
    val dp = 1.rdp.toPx()
    val moonCenter = RemoteOffset(width - dp * 38f, dp * 36f)
    // Outer moon halo + bright harvest moon + crescent shadow.
    drawCircle(RemotePaint { color = tint(PumpkinGlow, 0.18f) }, dp * 30f, moonCenter)
    drawCircle(RemotePaint { color = tint(HarvestMoon, 0.85f) }, dp * 16f, moonCenter)
    drawCircle(RemotePaint { color = tint(MidnightBg, 0.92f) }, dp * 13f, RemoteOffset(width - dp * 32f, dp * 31f))
    // Drifting firefly / lantern embers.
    val emberPaint = RemotePaint { color = tint(HarvestMoon, 0.55f) }
    val emberSpecs = listOf(
        Triple(0.18f, 0.25f, 0f),
        Triple(0.46f, 0.18f, 1.7f),
        Triple(0.72f, 0.68f, 3.1f),
        Triple(0.86f, 0.55f, 4.4f),
    )
    for ((fx, fy, phase) in emberSpecs) {
        val angle = t * (2f * PI.toFloat() / 9f) + phase
        val ex = width * fx + cos(angle) * (dp * 8f)
        val ey = height * fy + sin(angle * 1.3f) * (dp * 6f)
        drawCircle(emberPaint, dp * 2.2f, RemoteOffset(ex, ey))
    }
}

@Composable
context(_: ContractScope<ConferenceContract>)
fun ConfettiHalloweenHeader() {
    val midnight = tint(MidnightBg, 1f)
    val pumpkin = tint(PumpkinGlow, 1f)
    val parchment = tint(Parchment, 1f)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(4.rdp))
            .background(midnight)
            .border(1.rdp, tint(PumpkinGlow, 0.55f), RemoteRoundedCornerShape(4.rdp))
            .meshGlows(listOf(
                Glow(tint(PumpkinGlow, 0.35f), x = 310f, y = 20f, radius = 180f, periodSeconds = 22f),
                Glow(tint(EctoplasmPurple, 0.38f), x = 35f, y = 200f, radius = 190f, periodSeconds = 28f, phase = 2f),
            ))
            .drawWithContent {
                spookyNightSky()
                drawContent()
            }
            .padding(20.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
            Label("🎃".rs, pumpkin, size = 14)
            Label(text { dates }, tint(HarvestMoon, 0.95f), size = 13, weight = FontWeight.Medium)
            LivePill(flag { live }, pumpkin, midnight, text = "Live")
        }
        Label(text { name }, parchment, size = 28, weight = FontWeight.Bold, maxLines = 2)
        Label(text { tagline }, tint(Parchment, 0.85f), size = 15, weight = FontWeight.Normal, maxLines = 2)
        Label(text { location }, tint(HarvestMoon, 0.8f), size = 13, weight = FontWeight.Medium)
        val ticketsUrl = text { ticketsUrl }
        RemoteBox(
            modifier = RemoteModifier
                .visibility(ticketsUrl.isNotEmpty.visibleIf())
                .padding(top = 8.rdp)
                .clip(RemoteRoundedCornerShape(4.rdp))
                .background(pumpkin)
                .clickable(action({ tickets }, ticketsUrl))
                .padding(horizontal = 16.rdp, vertical = 6.rdp),
        ) { Label("Get tickets".rs, midnight, size = 13, weight = FontWeight.Bold) }
    }
}

@Composable
context(_: ContractScope<SessionContract>)
fun ConfettiHalloweenSession() {
    val c = colors()
    val bookmarked = flag { bookmarked }
    val live = flag { live }
    val shape = RemoteRoundedCornerShape(4.rdp)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(1.5f.rdp, liveOutline(live, onAirOutline(live), otherwise = c.primary.copy(alpha = 0.32f.rf)), shape)
            .drawWithContent {
                drawContent()
                dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.4f.rf), cornerDp = 4)
            }
            .clickable(action { open }),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(start = 16.rdp, top = 12.rdp, end = 8.rdp, bottom = 12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(text { time }, c.primary, size = 12, weight = FontWeight.Bold)
                OnAirPill(live)
                Label(text { room }, c.muted, size = 12, weight = FontWeight.Medium, modifier = RemoteModifier.weight(1f.rf))
            }
            Label(text { title }, c.onSurface, size = 16, weight = FontWeight.SemiBold, maxLines = 6)
            SpeakerLinks(c.muted, size = 13)
            Chip(text { tag }, c.secondary.copy(alpha = 0.18f.rf), c.secondary, corner = 4)
        }
        RemoteBox(
            modifier = RemoteModifier.visibility(flag { bookmarkable }.visibleIf()).padding(8.rdp).size(40.rdp, 40.rdp).bookmarkAction(action { bookmark }, bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("🎃".rs, "☆".rs), bookmarked.select(c.primary, c.muted), size = 20)
        }
    }
}

@Composable
context(_: ContractScope<SpeakerContract>)
fun ConfettiHalloweenSpeaker() {
    val c = colors()
    val shape = RemoteRoundedCornerShape(4.rdp)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(1.rdp, c.primary.copy(alpha = 0.32f.rf), shape)
            .clickable(action { open })
            .padding(12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        RemoteImage(
            bitmap = image { photo },
            contentDescription = null,
            modifier = RemoteModifier
                .size(64.rdp, 64.rdp)
                .clip(RemoteCircleShape)
                .border(2.rdp, c.primary.copy(alpha = 0.75f.rf), RemoteCircleShape),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { name }, c.onSurface, size = 18, weight = FontWeight.SemiBold, maxLines = 2)
            Label(text { tagline }, c.muted, size = 13, weight = FontWeight.Normal, maxLines = 2)
            Label(text { sessions }, c.primary, size = 12, weight = FontWeight.Bold)
        }
    }
}

@Composable
fun ConfettiHalloweenBreak() {
    val C = BreakContract
    val c = brandColors(Confetti)
    val shape = RemoteRoundedCornerShape(4.rdp)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(1.rdp, c.primary.copy(alpha = 0.32f.rf), shape)
            .padding(horizontal = 16.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        val coffee = inputBool(C.coffee)
        val social = inputBool(C.social)
        RemoteBox(
            modifier = RemoteModifier
                .size(40.rdp, 40.rdp)
                .clip(shape)
                .background(c.primary.copy(alpha = 0.16f.rf))
                .drawWithContent {
                    drawContent()
                    breakEffects(coffee, social, steam = c.primary.copy(alpha = 0.7f.rf))
                },
            contentAlignment = RemoteAlignment.Center,
        ) { BreakIcon(c.primary) }
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(input(C.title), c.onSurface, size = 15, weight = FontWeight.SemiBold)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                LivePill(inputBool(C.live), c.primary, c.onPrimary, text = "Now")
                Label(input(C.time) + "  ·  ".rs + input(C.room), c.muted, size = 12, weight = FontWeight.Normal, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}
