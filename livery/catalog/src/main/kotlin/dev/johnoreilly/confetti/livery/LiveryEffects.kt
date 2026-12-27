package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.alpha
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.border
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.PI
import kotlin.math.sqrt

/*
 * Small touches any look's designs can use, drawn by the template alone (no app change):
 *
 * - Bookmarked sessions: a folded "dog-ear" in the card's top corner ([dogEar]).
 * - Live sessions: an outline in the look's live colour ([liveOutline]); the base look's red
 *   "ON AIR" light ([OnAirPill], [onAirOutline]).
 * - Breaks: steam rising from a coffee break's cup, party lights circling a social's 🎉
 *   ([breakEffects], [AnimatedBreakIcon]).
 * - Conference headers: snow falling from 1 December to 6 January ([snowfall]).
 *
 * The dog-ear and outlines are static. The break effects and snow read the document's animation
 * clock, like the base header's mesh; the snow also reads the device's date, so it starts and
 * stops by itself each year.
 */

private val OnAirRed = Color(0xFFE53935)

/** 0 or 1, from a flag: multiplies an effect's size so it only draws while the flag is set. */
private fun RemoteBoolean.asFloat(): RemoteFloat = select(1f.rf, 0f.rf)

// ---------------------------------------------------------------------------------------------
// Bookmarked sessions: a dog-ear
// ---------------------------------------------------------------------------------------------

/**
 * A folded top corner while [bookmarked]: a triangle of [fold] with a smaller one of [flap] in it.
 * Its legs grow with the card's [cornerDp] so a rounded corner doesn't clip it away. Drawn over
 * the card, so call it after `drawContent()`, on a modifier inside the card's clip.
 */
fun RemoteDrawScope.dogEar(bookmarked: RemoteBoolean, fold: RemoteColor, flap: RemoteColor, cornerDp: Int) {
    val dp = 1.rdp.toPx()
    val legDp = 16f + cornerDp * 0.5f
    // A square turned 45° and centred on the corner: the part inside the card is a right triangle
    // with legs of side / √2. Zero-sized when not bookmarked.
    val on = bookmarked.asFloat()
    val side = dp * (legDp * sqrt(2f)) * on
    val corner = RemoteOffset(width, 0f.rf)
    rotate(45f.rf, corner) {
        drawRect(RemotePaint { color = fold }, RemoteOffset(width - side / 2f, side / -2f), RemoteSize(side, side))
        val inner = side * 0.45f
        drawRect(RemotePaint { color = flap }, RemoteOffset(width - inner / 2f, inner / -2f), RemoteSize(inner, inner))
    }
}

// ---------------------------------------------------------------------------------------------
// Live sessions
// ---------------------------------------------------------------------------------------------

/** A card's outline: [live] while the session is on, [otherwise] (clear, by default) when it isn't. */
fun liveOutline(live: RemoteBoolean, color: RemoteColor, otherwise: RemoteColor = color.copy(alpha = 0f.rf)): RemoteColor =
    live.select(color, otherwise)

/** "● ON AIR" in a red light, breathing on the player's clock; only while [live]. The base look's. */
@Composable
fun OnAirPill(live: RemoteBoolean) {
    RemoteBox(
        modifier = RemoteModifier
            .visibility(live.visibleIf())
            .alpha(pulse())
            .clip(RemoteRoundedCornerShape(4.rdp))
            .background(tint(OnAirRed, 1f))
            .padding(horizontal = 6.rdp, vertical = 2.rdp),
    ) {
        Label("● ON AIR".rs, tint(Color.White, 1f), size = 10)
    }
}

/** The base look's outline while the talk is on air: red, clear otherwise. */
fun onAirOutline(live: RemoteBoolean): RemoteColor = live.select(tint(OnAirRed, 0.75f), tint(OnAirRed, 0f))

// ---------------------------------------------------------------------------------------------
// Breaks: steam and party lights
// ---------------------------------------------------------------------------------------------

/** Party lights' colours: Confetti's garland. */
private val PartyLights = listOf(Color(0xFFE4572E), Color(0xFFFFC145), Color(0xFF1B998B), Color(0xFF7F52FF), Color(0xFFEA4C89))

/**
 * Over a break's icon: three wisps of [steam] rising from the cup while [coffee], and coloured
 * lights circling the 🎉 while [social] (and not a coffee break). Centred on the drawing area.
 */
fun RemoteDrawScope.breakEffects(coffee: RemoteBoolean, social: RemoteBoolean, steam: RemoteColor) {
    val t = RemoteTimeVariables.animationTime
    val dp = 1.rdp.toPx()
    val cx = width / 2f
    val cy = height / 2f
    val coffeeOn = coffee.asFloat()
    val lightsOn = social.asFloat() * (1f.rf - coffeeOn)
    val steamPaint = RemotePaint { color = steam }
    for (k in 0 until 3) {
        // Each wisp rises over ~1.7 s, a third of the way behind the last, swaying as it goes.
        val phase = (t * 0.6f + k / 3f) % 1f
        val x = cx + dp * ((k - 1) * 4f) + sin(t * 3f + k * 2f) * (dp * 1.5f)
        val y = cy - dp * 8f - phase * (dp * 10f)
        drawCircle(steamPaint, dp * 1.8f * (1f.rf - phase) * coffeeOn, RemoteOffset(x, y))
    }
    for ((i, light) in PartyLights.withIndex()) {
        val a = t * 1.6f + (2 * PI * i / PartyLights.size).toFloat()
        val x = cx + cos(a) * (dp * 15f)
        val y = cy + sin(a) * (dp * 15f)
        drawCircle(RemotePaint { color = tint(light, 1f) }, dp * 2.2f * lightsOn, RemoteOffset(x, y))
    }
}

/**
 * A break's glyph ([BreakIcon]) in a box with room for [breakEffects] round it: for looks that
 * draw the glyph on its own, without a circle of their own to draw the effects over.
 */
@Composable
fun AnimatedBreakIcon(color: RemoteColor, steam: RemoteColor, size: Int = 20, boxDp: Int = 36) {
    val coffee = inputBool(BreakContract.coffee)
    val social = inputBool(BreakContract.social)
    RemoteBox(
        modifier = RemoteModifier
            .size(boxDp.rdp, boxDp.rdp)
            .drawWithContent {
                drawContent()
                breakEffects(coffee, social, steam)
            },
        contentAlignment = RemoteAlignment.Center,
    ) { BreakIcon(color, size = size) }
}

// ---------------------------------------------------------------------------------------------
// Conference headers: festive snow
// ---------------------------------------------------------------------------------------------

/** From 1 December to 6 January on the device's clock (the player's month runs 1-12). */
fun festiveSeason(): RemoteBoolean {
    val month = RemoteTimeVariables.month
    val day = RemoteTimeVariables.dayOfMonth
    return month.isEqualTo(12.ri) or (month.isEqualTo(1.ri) and day.isLessThanOrEqualTo(6.ri))
}

/** One flake's fixed character: where it starts, how fast it falls and sways, and its size. */
private class Flake(val x: Float, val phase: Float, val fallsPerSecond: Float, val radiusDp: Float, val swayDp: Float, val swaySpeed: Float)

/** Spread out with a fixed seed, so every capture of a design draws the same snow. */
private val Flakes: List<Flake> = kotlin.random.Random(2026).let { r ->
    List(22) {
        Flake(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            // 9-20 s from top to bottom: drifting, not falling.
            fallsPerSecond = 0.05f + r.nextFloat() * 0.06f,
            radiusDp = 1.2f + r.nextFloat() * 1.6f,
            swayDp = 4f + r.nextFloat() * 8f,
            swaySpeed = 0.6f + r.nextFloat() * 0.8f,
        )
    }
}

/**
 * Snow drifting down over a header, in [flake], during the [festiveSeason] only: outside it every
 * flake has no size, so nothing draws. Put it after the header's clip so flakes stay inside.
 */
fun RemoteModifier.snowfall(flake: RemoteColor): RemoteModifier = drawWithContent {
    drawContent()
    val t = RemoteTimeVariables.animationTime
    val dp = 1.rdp.toPx()
    val on = festiveSeason().asFloat()
    val paint = RemotePaint { color = flake }
    val margin = dp * 6f
    for (f in Flakes) {
        val fall = (t * f.fallsPerSecond + f.phase) % 1f
        val y = fall * (height + margin * 2f) - margin
        val x = width * f.x + sin(t * f.swaySpeed + f.phase * 6f) * (dp * f.swayDp)
        drawCircle(paint, dp * f.radiusDp * on, RemoteOffset(x, y))
    }
}

// Pixel Launcher on API 37 clips the outer widget to system_app_widget_background_radius.
internal const val LauncherCornerDp = 24

internal fun RemoteModifier.sessionOutline(
    outline: RemoteColor, cornerDp: Int, launcher: Boolean,
): RemoteModifier {
    val stroke = 1.5f.rdp
    if (!launcher) return border(stroke, outline, RemoteRoundedCornerShape(cornerDp.rdp))

    // Launcher players can centre a border on the bounds and lose its corners to the host clip.
    return drawWithContent {
        drawContent()
        val line = stroke.toPx()
        val inset = line / 2f
        drawRoundRect(
            RemotePaint {
                color = outline
                style = RemotePaintingStyle.Stroke
                strokeWidth = line
            },
            RemoteOffset(inset, inset),
            RemoteSize(width - line, height - line),
            RemoteCornerRadius(cornerDp.rdp.toPx() - inset),
        )
    }
}
