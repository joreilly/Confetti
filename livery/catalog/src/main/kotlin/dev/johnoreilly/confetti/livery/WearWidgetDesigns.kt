package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rcwidget.RcWearContainer
import ee.schimke.composeai.rccreation.compose.state.RemoteValue
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteDp
import ee.schimke.composeai.rccreation.compose.state.RemoteConfiguration
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.capture.RemoteDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.text.RemoteTextAlign
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rcwidget.RcWearHost
import ee.schimke.composeai.rcwidget.creation.RcWearBackground
import ee.schimke.composeai.rcwidget.creation.RcWearBand
import ee.schimke.composeai.rcwidget.creation.RcWearDecoratedContainer
import ee.schimke.composeai.rcwidget.creation.RcWearEdge
import ee.schimke.composeai.rcwidget.creation.RcWearGlow

/*
 * The session card as a Wear widget (Glance Wear, `wear-widget` targets): the next session the
 * user bookmarked, in each series' look. One design per container: a small one (the time and the
 * title) and a large one (with the room and the speakers).
 *
 * The container is the watch's: the template reads its padding, corner radius and fill
 * from named values the watch writes in, so one capture fits a Pixel's squircle and a Galaxy's
 * stadium. What tells one conference from another at a glance is the container's background,
 * drawn inside the watch's own shape: Confetti's three accents as glows, droidcon's green rule and
 * outline, KotlinConf's brand gradient as glows and a gradient edge.
 *
 * A widget is drawn from a document with its theme baked in (the series' dark pack, a watch is
 * dark), so the backgrounds use the dark pack's colours directly; the text still reads the theme's
 * named roles, so a refreshed pack recolours it.
 */

/** A series' Wear widget: its container's background, and what goes before its times. */
class WearWidgetStyle(
    val brand: ConferenceBrand,
    val background: RcWearBackground,
    val timePrefix: String = "",
    /** The time's colour: the primary, unless that is the background's own (KotlinConf's purple). */
    val timeColor: (BrandColors) -> RemoteColor = { it.primary },
    /** What the series draws in the container beside its background's layers. */
    val art: WearWidgetArt = WearWidgetArt.None,
    /** A line of the series' face, in font sizes. The platform's default is the shortest of them. */
    val lineHeight: Float = 1.2f,
)

/**
 * A series' illustration in its widget's container, as its Wear designs draw it (WearBackdrops.kt
 * in :livery:wear-designs): along the container's top and bottom edges, in its vertical padding, so
 * it stays clear of the text and inside a stadium's flat edges as well as a squircle's.
 */
enum class WearWidgetArt {
    None,

    /** Confetti in the theme's three accents, scattered along the top and bottom edges. */
    Confetti,

    /** droidcon's dot matrix, as a row along the bottom edge fading out to either side. */
    DotRow,
}

private fun Color.alpha(a: Float) = copy(alpha = a)

/** Confetti's own: its three accents (the dark pack's pink, orange and blue) as glows from the corners. */
val ConfettiWearWidget = WearWidgetStyle(
    brand = Confetti,
    art = WearWidgetArt.Confetti,
    background = RcWearBackground(
        base = Color(0xFF2D2530),
        layers = listOf(
            RcWearGlow(listOf(Color(0xFFFFA8FF).alpha(0.40f), Color.Transparent), x = 1.05f, y = -0.15f, radius = 0.55f),
            RcWearGlow(listOf(Color(0xFF5DD4FC).alpha(0.30f), Color.Transparent), x = -0.05f, y = 1.15f, radius = 0.45f),
            RcWearGlow(listOf(Color(0xFFFFB599).alpha(0.25f), Color.Transparent), x = 0.75f, y = 1.2f, radius = 0.3f),
        ),
    ),
)

/** droidcon: the site's near-black, a green rule down the start edge and a thin green outline. */
val DroidconWearWidget = WearWidgetStyle(
    brand = Droidcon,
    art = WearWidgetArt.DotRow,
    background = RcWearBackground(
        base = Color(0xFF0E1116),
        layers = listOf(
            RcWearGlow(listOf(Color(0xFF3DDC84).alpha(0.14f), Color.Transparent), x = 1f, y = 0f, radius = 0.6f),
            RcWearBand(Color(0xFF3DDC84), RcWearBand.Side.Start, thicknessDp = 4f),
        ),
        // Preblend the edge so the Wear renderer cannot carry its alpha into image labels.
        edge = RcWearEdge(listOf(Color(0xFF247347)), widthDp = 1f),
    ),
    timePrefix = "> ",
    lineHeight = 1.49f,
)

/** KotlinConf: the brand gradient (purple, magenta, coral) as glows, and round the edge. */
val KotlinConfWearWidget = WearWidgetStyle(
    brand = KotlinConf,
    background = RcWearBackground(
        base = Color(0xFF19191C),
        layers = listOf(
            RcWearGlow(listOf(Color(0xFF7F52FF).alpha(0.60f), Color.Transparent), x = 1f, y = 0f, radius = 0.8f),
            RcWearGlow(listOf(Color(0xFFC811E2).alpha(0.40f), Color.Transparent), x = 0f, y = 1f, radius = 0.6f),
            RcWearGlow(listOf(Color(0xFFE54857).alpha(0.30f), Color.Transparent), x = 1f, y = 1.1f, radius = 0.4f),
        ),
        edge = RcWearEdge(listOf(Color(0xFF7F52FF), Color(0xFFC811E2), Color(0xFFE54857), Color(0xFF7F52FF)), widthDp = 1.5f),
    ),
    // The purple glow is the primary: the time is the pack's lavender over it.
    timeColor = { it.muted },
    lineHeight = 1.5f,
)

/**
 * The session card (`confetti/session@1`) as a Wear widget in [style]. A tap opens the session; a
 * widget's taps carry no arguments the document builds, and `open` takes none (the app knows which
 * session the widget shows).
 */
@Composable
fun SessionWearWidget(style: WearWidgetStyle, size: WearWidgetSize) {
    val C = SessionContract
    val c = brandColors(style.brand)
    val summary = inputBool(C.live).select("Now, ".rs, "".rs) + input(C.title) + ", ".rs + input(C.time) + ", ".rs +
        input(C.room) + ", ".rs + input(C.speakers)
    WearWidgetFrame(
        style, size, modifier = RemoteModifier.widgetAction(emit(C.open), summary),
        fullBleed = size == WearWidgetSize.Large,
    ) {
        when (size) {
            // Short slots may have only 24 dp left after host insets.
            WearWidgetSize.Small -> WidgetBreakpoint(contentHeight(verticalPadding(size)), 34) { tall ->
                RemoteColumn(
                    modifier = RemoteModifier.fillMaxSize().padding(horizontal = 2.rdp),
                    verticalArrangement = RemoteArrangement.Center,
                ) {
                    if (!tall) {
                        Label(input(C.time) + " · ".rs + input(C.title), c.onSurface, size = 12, modifier = RemoteModifier.fillMaxWidth())
                    } else {
                        Label(style.timePrefix.rs + input(C.time), style.timeColor(c), size = 12, weight = FontWeight.SemiBold)
                        SessionTitle(c.onSurface, size = 14, maxLines = 1, modifier = RemoteModifier.fillMaxWidth())
                    }
                }
            }
            WearWidgetSize.Large -> LargeSession(style, c)
        }
    }
}

internal fun verticalPadding(size: WearWidgetSize) = RemoteDp.createNamedRemoteDp(
    RcWearContainer.VERTICAL_PADDING, wearDefaults(size).verticalPaddingDp, RemoteValue.Domain.User,
)

// The host frame is known before measurement. Reading a component's own size starts at zero
// and animates from the wrong branch, leaving the first frame of a static widget empty.
// Express the safe height in text units. A larger system font leaves fewer lines available.
internal fun contentHeight(inset: RemoteDp) =
    (RemoteConfiguration.windowHeight - inset - inset) / max(1f.rf, RemoteDensity.Host.fontScale)

// Wear OS 7 can paint a blank document for a StateLayout, even with just one active
// branch. Select the same layouts with visibility so the host only measures the one it shows.
@Composable
private fun WidgetBreakpoint(dimension: RemoteDp, threshold: Int, content: @Composable (Boolean) -> Unit) {
    RemoteBox(RemoteModifier.fillMaxSize()) {
        val large = dimension.toPx().isGreaterThanOrEqualTo(threshold.rdp.toPx())
        RemoteBox(RemoteModifier.fillMaxSize().visibility(large.visibleIf())) { content(true) }
        RemoteBox(RemoteModifier.fillMaxSize().visibility((!large).visibleIf())) { content(false) }
    }
}

/** The middle of a stadium is wider than the safe area at its curved ends. */
@Composable
private fun LargeSession(style: WearWidgetStyle, c: BrandColors) {
    val defaults = RcWearHost.Default.large
    val side = RemoteDp.createNamedRemoteDp(RcWearContainer.HORIZONTAL_PADDING, defaults.horizontalPaddingDp, RemoteValue.Domain.User)
    val vertical = verticalPadding(WearWidgetSize.Large)
    // Leave room for the lower corners at the third title line. A squircle keeps its 8 dp inset.
    val middle = min(side, 14.rdp)
    RemoteBox(RemoteModifier.fillMaxSize().padding(middle, vertical)) {
        val height = contentHeight(vertical)
        WidgetBreakpoint(RemoteConfiguration.windowWidth - middle - middle, NARROW_DP) { wide ->
            if (!wide) {
                NarrowLarge(style, c, endInset = side - middle, height = height)
            } else {
                WidgetBreakpoint(height, WIDE_TALL_DP) { tall ->
                    WideLarge(style, c, speakers = tall, height = height)
                }
            }
        }
    }
}

/**
 * A series' Wear widget container: the watch's own shape (its corner radius, read from the named
 * value the container reads too), filled with [style]'s background and illustration, and
 * host padding around [content] unless [fullBleed] lets the layout set its own insets.
 * [overlay] spans the entire container for controls such as Now & Next's step chevrons.
 */
@Composable
fun WearWidgetFrame(
    style: WearWidgetStyle,
    size: WearWidgetSize,
    modifier: RemoteModifier = RemoteModifier,
    overlay: @Composable () -> Unit = {},
    fullBleed: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = brandColors(style.brand)
    val defaults = wearDefaults(size)
    // The watch's own corner radius (the same named value the container reads), so the illustration
    // is cut to the host's shape: a squircle's 26 dp, a stadium's 999.
    val corner = RemoteDp.createNamedRemoteDp(RcWearContainer.CORNER_RADIUS, defaults.cornerRadiusDp, RemoteValue.Domain.User)
    val base = RemoteColor(style.background.base)
    val frame = RemoteModifier
        .fillMaxSize()
        .clip(RemoteRoundedCornerShape(corner))
    RemoteBox(modifier = frame.then(modifier)) {
        // AndroidX binds canvas operations to the last layout it decoded. Keep decoration
        // on childless layers so a label cannot inherit the background or its clip.
        // A standalone RemoteCanvas shifts successive rotations on Wear OS 7. Draw the
        // illustration in the background box so both garlands stay outside the text.
        RemoteBox(RemoteModifier.fillMaxSize().drawWithContent {
            drawRect(RemotePaint { color = base })
            art(style.art, c)
            drawContent()
        }) {}
        RcWearDecoratedContainer(
            background = style.background.copy(base = Color.Transparent),
            fill = RemoteColor.createNamedRemoteColor(RcWearContainer.COLOR, Color.Transparent.toArgb(), RemoteValue.Domain.User),
            cornerRadius = corner,
        ) {}
        if (fullBleed) {
            content()
        } else {
            val side = RemoteDp.createNamedRemoteDp(RcWearContainer.HORIZONTAL_PADDING, defaults.horizontalPaddingDp, RemoteValue.Domain.User)
            val vertical = verticalPadding(size)
            RemoteBox(RemoteModifier.fillMaxSize().padding(side, vertical)) { content() }
        }
        overlay()
    }
}

internal fun wearDefaults(size: WearWidgetSize) =
    if (size == WearWidgetSize.Large) RcWearHost.Default.large else RcWearHost.Default.small

// Leave room for the final glyphs and ellipsis when the Wear renderer draws bold text
// wider than it measured. The centred layout already has insets on both sides.
private const val TITLE_END_INSET_DP = 16

/** Below this content width a large container gets the narrow layout. */
private const val NARROW_DP = 150

/** The content height a wide layout needs for the speakers' line too (a squircle's 92 dp, not 80). */
private const val WIDE_TALL_DP = 90

/** The content height a narrow layout needs for a three-line title (a stadium's 104 dp, not 88). */
private const val NARROW_TALL_DP = 100

/** A title [lines] long at [size] sp, for a content height of [heightDp] or more. */
private class TitleFit(val lines: Int, val size: Int, val heightDp: Float)

/**
 * The first of [fits] that [height] has room for (the last, when none does), each drawn only when
 * it is that one. A title is measured before what follows it, so one too long for a tall face or a
 * large system font would cut the room off instead of shortening itself.
 */
@Composable
private fun FittedTitle(height: RemoteFloat, fits: List<TitleFit>, title: @Composable (TitleFit, RemoteModifier) -> Unit) {
    var taken: RemoteBoolean? = null
    fits.forEachIndexed { i, fit ->
        val room = height.isGreaterThanOrEqualTo(fit.heightDp.rdp.toPx())
        val free = taken?.not()
        val shown = when {
            free == null -> room
            i == fits.lastIndex -> free
            else -> room and free
        }
        title(fit, RemoteModifier.fillMaxWidth().visibility(shown.visibleIf()))
        taken = taken?.or(room) ?: room
    }
}

/** The time (and whether it's on now), the title on up to two lines, the room, and the [speakers]. */
@Composable
private fun WideLarge(style: WearWidgetStyle, c: BrandColors, speakers: Boolean, height: RemoteDp) {
    val C = SessionContract
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().padding(start = 2.rdp, end = TITLE_END_INSET_DP.rdp),
        verticalArrangement = RemoteArrangement.Center,
    ) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(6.rdp)) {
            val live = inputBool(C.live)
            NowPill(live, c.primary, c.onPrimary)
            // "Now" stands in for the series' prefix, so the time keeps its line at 150 dp.
            Label(live.select("".rs, style.timePrefix.rs) + input(C.time), style.timeColor(c), size = 12, weight = FontWeight.SemiBold)
        }
        if (speakers) {
            SessionTitle(c.onSurface, size = 13, modifier = RemoteModifier.fillMaxWidth())
        } else {
            // Beside the title: the time at 12 sp and the room at 11.
            fun fit(lines: Int, size: Int) = TitleFit(lines, size, (12 + lines * size + 11) * style.lineHeight)
            FittedTitle(height.toPx(), listOf(fit(2, 14), fit(2, 12), fit(1, 14))) { t, shown ->
                SessionTitle(c.onSurface, size = t.size, maxLines = t.lines, modifier = shown)
            }
        }
        SessionRoom(c.muted, size = 11)
        if (speakers) Label(input(C.speakers), c.muted, size = 11, weight = FontWeight.Normal)
    }
}

/**
 * Centre the time and room inside the watch's original insets. Only the title extends
 * into the side padding, in fewer and smaller lines the less [height] there is.
 */
@Composable
private fun NarrowLarge(style: WearWidgetStyle, c: BrandColors, endInset: RemoteDp, height: RemoteDp) {
    val C = SessionContract
    val live = inputBool(C.live)
    // Beside the title: the time and the room at 11 sp, and "Now" (10 sp in a pill) while it's on.
    val pill = 10 * style.lineHeight + 2
    val available = height.toPx() - live.select(pill.rdp.toPx(), 0.rdp.toPx())
    fun fit(lines: Int, size: Int, atLeast: Int = 0) =
        TitleFit(lines, size, maxOf((11 + lines * size + 11) * style.lineHeight, atLeast - pill))
    val fits = listOf(fit(3, 14, NARROW_TALL_DP), fit(3, 12, NARROW_TALL_DP), fit(2, 12), fit(2, 11), fit(1, 12))
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize(),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
        verticalArrangement = RemoteArrangement.Center,
    ) {
        val ends = RemoteModifier.padding(horizontal = endInset)
        RemoteColumn(modifier = ends, horizontalAlignment = RemoteAlignment.CenterHorizontally) {
            // The time says enough where even one line of title leaves no room for it.
            NowPill(live and available.isGreaterThanOrEqualTo(fits.last().heightDp.rdp.toPx()), c.primary, c.onPrimary)
            Label(input(C.time), style.timeColor(c), size = 11, weight = FontWeight.SemiBold)
        }
        FittedTitle(available, fits) { t, shown ->
            SessionTitle(c.onSurface, size = t.size, maxLines = t.lines, align = RemoteTextAlign.Center, modifier = shown)
        }
        SessionRoom(c.muted, ends, size = 11)
    }
}

/** "Now", while the session runs: still, as a widget has no clock to pulse with. */
@Composable
private fun NowPill(live: RemoteBoolean, background: RemoteColor, content: RemoteColor) {
    WidgetPill("Now".rs, background, content, RemoteModifier.visibility(live.visibleIf()))
}

/** [art] across the whole container, in the theme's accents. */
private fun RemoteDrawScope.art(art: WearWidgetArt, c: BrandColors) {
    when (art) {
        WearWidgetArt.None -> {}
        WearWidgetArt.Confetti -> {
            // A garland along each edge, centred: inside a stadium's flat edges too.
            val top = 4.5f.rdp.toPx()
            val bottom = height - 4.5f.rdp.toPx()
            piece(c.primary, 0.30f, top, strip = true, angle = 35f)
            piece(c.tertiary, 0.40f, top, strip = false)
            piece(c.secondary, 0.50f, top, strip = true, angle = -20f)
            piece(c.primary, 0.60f, top, strip = false)
            piece(c.tertiary, 0.70f, top, strip = true, angle = 60f)
            piece(c.secondary, 0.35f, bottom, strip = false)
            piece(c.primary, 0.45f, bottom, strip = true, angle = -40f)
            piece(c.tertiary, 0.55f, bottom, strip = false)
            piece(c.secondary, 0.65f, bottom, strip = true, angle = 25f)
        }
        WearWidgetArt.DotRow -> {
            val y = height - 4.5f.rdp.toPx()
            val step = 7.rdp.toPx()
            for (i in -5..5) {
                val alpha = 0.55f - 0.1f * kotlin.math.abs(i)
                if (alpha <= 0f) continue
                drawCircle(RemotePaint { color = c.primary.copy(alpha = alpha.rf) }, 1.2f.rdp.toPx(), RemoteOffset(width / 2f + step * i.toFloat(), y))
            }
        }
    }
}

/** A piece of confetti at [x] (a fraction of the width) and [y]: a dot, or a strip turned by [angle]. */
private fun RemoteDrawScope.piece(color: RemoteColor, x: Float, y: RemoteFloat, strip: Boolean, angle: Float = 0f) {
    val cx = width * x
    val paint = RemotePaint { this.color = color.copy(alpha = 0.85f.rf) }
    if (!strip) {
        drawCircle(paint, 2.2f.rdp.toPx(), RemoteOffset(cx, y))
    } else {
        val w = 7.rdp.toPx()
        val h = 2.6f.rdp.toPx()
        rotate(angle.rf, RemoteOffset(cx, y)) {
            drawRect(paint, RemoteOffset(cx - w / 2f, y - h / 2f), RemoteSize(w, h))
        }
    }
}
