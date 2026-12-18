package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.action.valueChangeAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.alpha
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.onTouchDown
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.MutableRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.PI

/*
 * Small, playful touches drawn by the templates alone (no app change, no particle operations):
 *
 * - Breaks: steam rising from a coffee break's cup, party lights circling a social's 🎉.
 * - Live sessions: an "ON AIR" light and a red outline while a talk is on.
 * - Bookmarking: a burst of stars from the bookmark button.
 * - John O'Reilly's Kotlin Multiplatform talks: their conference's own card, with the four
 *   platforms (Android, iOS, desktop, web) orbiting its edge.
 *
 * Every animation is an expression of the document's animation clock, as the KotlinConf gradient
 * and the base header's mesh are, so nothing recomposes and nothing is re-captured.
 */

private val OnAirRed = Color(0xFFE53935)

/** 0 or 1, from a flag: multiplies an effect's size so it only draws while the flag is set. */
private fun RemoteBoolean.asFloat(): RemoteFloat = select(1f.rf, 0f.rf)

// ---------------------------------------------------------------------------------------------
// Live sessions: ON AIR
// ---------------------------------------------------------------------------------------------

/** "● ON AIR" in a red pill, breathing on the player's clock; only while [live]. */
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

/** The outline a live session's card gets: red while [live], clear otherwise. */
fun onAirOutline(live: RemoteBoolean): RemoteColor = live.select(tint(OnAirRed, 0.75f), tint(OnAirRed, 0f))

// ---------------------------------------------------------------------------------------------
// Bookmarking: a burst of stars
// ---------------------------------------------------------------------------------------------

/** How long a bookmark's stars fly, in seconds. */
private const val STAR_BURST_SECONDS = 0.8f

/**
 * The time of the last press on a bookmark button: [bookmarkPress] stores it, [starBurst] draws
 * from it. Starts long before any press, so nothing flies until the first one.
 */
@Composable
fun rememberBookmarkPress(): MutableRemoteFloat = remember { MutableRemoteFloat(-1000f) }

/**
 * Records a press on the bookmark button. A touch, not the click: the click is the app's
 * `toggle-bookmark`, and both fire. (An expression, not the bare time variable: rc-players'
 * player drops an action whose value is a bare variable.)
 */
fun RemoteModifier.bookmarkPress(pressedAt: MutableRemoteFloat): RemoteModifier =
    onTouchDown(valueChangeAction(pressedAt, max(RemoteTimeVariables.animationTime, 0f)))

/**
 * Stars thrown out from ([originX], [originY]) after a press on the bookmark, only once the
 * session is [bookmarked]: un-bookmarking stays quiet. The app flips `bookmarked` a moment after
 * the press, so the burst starts as the star fills in.
 */
fun RemoteDrawScope.starBurst(
    pressedAt: RemoteFloat,
    bookmarked: RemoteBoolean,
    originX: RemoteFloat,
    originY: RemoteFloat,
    colors: List<RemoteColor>,
    stars: Int = 12,
) {
    val elapsed = RemoteTimeVariables.animationTime - pressedAt
    val p = clamp(elapsed / STAR_BURST_SECONDS, 0f, 1f)
    // 1 while flying, shrinking to 0 as the burst ends; 0 before a press and when un-bookmarking.
    val alive = clamp(elapsed * 30f, 0f, 1f) * (1f.rf - p) * bookmarked.asFloat()
    val dp = 1.rdp.toPx()
    // Fast, then easing out: 1 - (1 - p)².
    val travel = (1f.rf - (1f.rf - p) * (1f.rf - p)) * dp * 34f
    for (i in 0 until stars) {
        val angle = (2 * PI * i / stars).toFloat() + fraction(i * 17 + 3) * 0.4f
        val reach = 0.7f + 0.6f * fraction(i * 31 + 7)
        val x = originX + travel * (reach * kotlin.math.cos(angle))
        val y = originY + travel * (reach * kotlin.math.sin(angle))
        val arm = dp * 5f * alive
        val thin = dp * 1.6f * alive
        val paint = RemotePaint { color = colors[i % colors.size] }
        // A sparkle: two thin bars crossing, turning as it flies.
        rotate(p * 180f + i * 30f, RemoteOffset(x, y)) {
            drawRect(paint, RemoteOffset(x - arm, y - thin / 2f), RemoteSize(arm * 2f, thin))
            drawRect(paint, RemoteOffset(x - thin / 2f, y - arm), RemoteSize(thin, arm * 2f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Breaks: steam and party lights
// ---------------------------------------------------------------------------------------------

/**
 * Over a break's 40dp icon: three wisps of steam rising from the cup while [coffee], and coloured
 * lights circling the 🎉 while [social] (and not a coffee break).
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
    val lights = listOf(Color(0xFFE4572E), Color(0xFFFFC145), Color(0xFF1B998B), Color(0xFF7F52FF), Color(0xFFEA4C89))
    for ((i, light) in lights.withIndex()) {
        val a = t * 1.6f + (2 * PI * i / lights.size).toFloat()
        val x = cx + cos(a) * (dp * 15f)
        val y = cy + sin(a) * (dp * 15f)
        drawCircle(RemotePaint { color = tint(light, 1f) }, dp * 2.2f * lightsOn, RemoteOffset(x, y))
    }
}

// ---------------------------------------------------------------------------------------------
// John O'Reilly's Kotlin Multiplatform talks: the platforms orbiting the card
// ---------------------------------------------------------------------------------------------

/** Android, iOS, desktop (Kotlin's purple) and web: the platforms a KMP talk is about. */
private val PlatformColors = listOf(Color(0xFF3DDC84), Color(0xFF0A84FF), Color(0xFF7F52FF), Color(0xFFF7A41D))

/** Seconds for one dot to go once round the card. */
private const val ORBIT_SECONDS = 12f

/**
 * [content] as it is, with four dots, one per platform, chasing each other round its edge. They
 * run just inside the card ([inset] dp from it, clear of its [corner]s), so they never cover the
 * card's own text.
 */
@Composable
fun MultiplatformOrbit(corner: Int, inset: Float = 6f, content: @Composable () -> Unit) {
    RemoteBox(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(corner.rdp))
            .drawWithContent {
                drawContent()
                platformOrbit(corner, inset)
            },
    ) { content() }
}

private fun RemoteDrawScope.platformOrbit(corner: Int, inset: Float) {
    val dp = 1.rdp.toPx()
    // Clear of the rounded corners: a dot at the corner of a smaller rectangle would be clipped.
    val i = dp * maxOf(inset, corner * 0.45f)
    val w = width - i * 2f
    val h = height - i * 2f
    val perimeter = (w + h) * 2f
    for ((k, platform) in PlatformColors.withIndex()) {
        // Distance round the card, clockwise from the top left; the four dots a quarter apart.
        val s = (RemoteTimeVariables.animationTime / ORBIT_SECONDS * perimeter + perimeter * (k / 4f)) % perimeter
        // Along the top, down the right, back along the bottom, up the left, as one expression.
        val x = i + clamp(s, 0f.rf, w) - clamp(s - (w + h), 0f.rf, w)
        val y = i + clamp(s - w, 0f.rf, h) - clamp(s - (w * 2f + h), 0f.rf, h)
        drawCircle(RemotePaint { color = tint(platform, 1f) }, dp * 3f, RemoteOffset(x, y))
    }
}

/** A repeatable fraction in [0, 1) for [seed]: the same scatter on every capture. */
private fun fraction(seed: Int): Float = ((seed * 0x9E3779B1L) and 0xFFFF).toFloat() / 0x10000

/**
 * John O'Reilly's Kotlin Multiplatform talks (Sessionize's ids, which Confetti keeps as session
 * ids), by the catalog their conference draws. Not the talks about Confetti itself, which have
 * designs of their own, nor sessions he shared (office hours).
 */
val KmpTalks: Map<String, List<String>> = mapOf(
    // droidcon London 2022 and 2025, Berlin and Lisbon 2024, Italy 2025, USA 2026.
    "droidcon" to listOf("365661", "999716", "678441", "672374", "UNBN8W", "1218612"),
    // KotlinConf 2024, 2025 and 2026.
    "kotlinconf" to listOf("664992", "784566", "1074938"),
    // Android Makers 2024 and 2025: the base catalog, drawing Android Makers' look.
    "androidmakers" to listOf("584849", "864450"),
)

/** A design per talk: the conference's own session card, orbited ([MultiplatformOrbit]). */
val KmpTalkDesigns: List<DesignDef> = KmpTalks.flatMap { (series, sessions) ->
    sessions.map { session ->
        val id = session.lowercase()
        when (series) {
            "droidcon" -> DesignDef(
                "droidcon-session-kmp-talk-$id", SessionContract, Droidcon, "droidcon: a Kotlin Multiplatform talk", "default",
                templates = listOf(TemplateDef("in-app", IN_APP, 360, 150) { MultiplatformOrbit(corner = 6) { DroidconSession() } }),
                variant = "kmp-talk-$id",
                tags = mapOf("session" to session),
            )
            "kotlinconf" -> DesignDef(
                "kotlinconf-session-kmp-talk-$id", SessionContract, KotlinConf, "KotlinConf: a Kotlin Multiplatform talk", "kotlinconf",
                templates = listOf(TemplateDef("in-app", IN_APP, 360, 170) { MultiplatformOrbit(corner = 20) { KotlinConfSession() } }),
                variant = "kmp-talk-$id",
                tags = mapOf("session" to session),
            )
            else -> DesignDef(
                "androidmakers-session-kmp-talk-$id", SessionContract, AndroidMakersLook, "Android Makers: a Kotlin Multiplatform talk", "androidmakers",
                templates = listOf(TemplateDef("in-app", IN_APP, 360, 160) {
                    MultiplatformOrbit(corner = 16) { with(ContractScope(SessionContract, AndroidMakersLook)) { AndroidMakersSession() } }
                }),
                variant = "kmp-talk-$id",
                // The session tag alone, as KotlinConf's keynote: an audience would rank this design
                // ahead of the series' default for every Android Makers session, not just this one.
                tags = mapOf("session" to session),
            )
        }
    }
}
