package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rccreation.compose.modifier.role
import ee.schimke.composeai.rccreation.compose.modifier.contentDescription
import ee.schimke.composeai.rccreation.compose.modifier.clearAndSetSemantics
import ee.schimke.composeai.rccreation.compose.modifier.RemoteRole
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.text.RemoteTextAlign
import ee.schimke.composeai.rccreation.compose.text.RemoteTextOverflow
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.livery.protocol.ThemeRoles
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.radialGradient
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.layout.RemoteText
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.alpha
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteDp
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.state.sin
import ee.schimke.composeai.rccreation.compose.text.RemoteFontFamily
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/** The brand as named values: what a theme pack overrides, with the brand as initial values. */
class BrandColors(
    val primary: RemoteColor,
    val onPrimary: RemoteColor,
    val secondary: RemoteColor,
    val tertiary: RemoteColor,
    val surface: RemoteColor,
    val onSurface: RemoteColor,
    val muted: RemoteColor,
)

@Composable
fun brandColors(brand: ConferenceBrand): BrandColors = BrandColors(
    primary = themeColor(ThemeRoles.PRIMARY, brand.primary),
    onPrimary = themeColor(ThemeRoles.ON_PRIMARY, brand.onPrimary),
    secondary = themeColor(ThemeRoles.SECONDARY, brand.secondary),
    tertiary = themeColor(ThemeRoles.TERTIARY, brand.tertiary),
    surface = themeColor(ThemeRoles.SURFACE, brand.surface),
    onSurface = themeColor(ThemeRoles.ON_SURFACE, brand.onSurface),
    muted = themeColor(ThemeRoles.ON_SURFACE_VARIANT, brand.muted),
)

/**
 * A look in a shared catalog (the base one): the page and its type are the theme roles, which
 * follow the app's light or dark scheme, and the accents are [look]'s own, fixed, so they stay
 * the conference's whatever the scheme around the slot.
 */
@Composable
fun lookColors(look: ConferenceBrand): BrandColors {
    val roles = brandColors(look)
    return BrandColors(
        primary = RemoteColor(look.primary.toArgb()),
        onPrimary = RemoteColor(look.onPrimary.toArgb()),
        secondary = RemoteColor(look.secondary.toArgb()),
        tertiary = RemoteColor(look.tertiary.toArgb()),
        surface = roles.surface,
        onSurface = roles.onSurface,
        muted = roles.muted,
    )
}

/**
 * [color] at [alpha], as a fixed colour: a look's tints of its own accents. (`copy(alpha)` on a
 * fixed colour isn't always applied by the player, so a look writes its tints out.)
 */
fun tint(color: Color, alpha: Float): RemoteColor = RemoteColor(color.copy(alpha = alpha).toArgb())

// Remote Compose's Component.Visibility values.
internal const val GONE = 0
internal const val VISIBLE = 1

fun RemoteBoolean.visibleIf(): RemoteInt = select(VISIBLE.ri, GONE.ri)

/**
 * One soft light in a [meshGlows] background: a radial glow of [color] fading to clear, centred
 * at ([x], [y]) dp and orbiting that point by [drift] dp once every [periodSeconds].
 */
class Glow(
    val color: RemoteColor,
    val x: Float,
    val y: Float,
    val radius: Float,
    val drift: Float = 40f,
    val periodSeconds: Float = 30f,
    val phase: Float = 0f,
)

/**
 * A mesh-gradient look without a custom shader (Remote Compose has none, only linear, radial and
 * sweep gradients): radial glows layered over the card's own background, each on a slow ellipse
 * on the document's animation clock. Meant to be barely noticed: low-alpha colours and periods of 20–40 s,
 * so it reads as a living surface, not an animation. Costs nothing on the app side.
 */
fun RemoteModifier.meshGlows(glows: List<Glow>): RemoteModifier = glows.fold(this) { m, g ->
    val t = RemoteTimeVariables.animationTime * (2f * Math.PI.toFloat() / g.periodSeconds) + g.phase
    m.background(
        RemoteBrush.radialGradient(
            colors = listOf(g.color, g.color.copy(alpha = 0f.rf)),
            // In dp: capture uses the host's density (GenerateCatalog), so toPx() is an expression the
            // player evaluates, and the mesh sits the same on every screen.
            center = RemoteOffset(px(cos(t) * g.drift + g.x), px(sin(t) * (g.drift * 0.6f) + g.y)),
            radius = px(g.radius.rf),
        ),
    )
}

private fun px(dp: RemoteFloat): RemoteFloat = RemoteDp(dp).toPx()

/** 0.45…1.0, once every ~1.5 s, on the document's animation clock: no recomposition, no re-capture. */
fun pulse(): RemoteFloat = sin(RemoteTimeVariables.animationTime * 4f) * 0.275f + 0.725f

@Composable
fun Label(
    text: RemoteString,
    color: RemoteColor,
    size: Int = 12,
    weight: FontWeight = FontWeight.Bold,
    modifier: RemoteModifier = RemoteModifier,
    maxLines: Int = 1,
    /** Null: the start, as every label but a centred one wants. */
    align: RemoteTextAlign? = null,
) {
    val family = LocalTemplateScope.current.font()
    RemoteText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.rsp,
        fontWeight = RemoteFontWeight(weight.weight),
        fontFamily = family?.let { RemoteFontFamily.Named(it.removePrefix("system:")) } ?: RemoteFontFamily.Default,
        overflow = RemoteTextOverflow.Ellipsis,
        maxLines = maxLines,
        textAlign = align,
    )
}

/** Shared by agenda rows and widgets. The host decides how many lines fit. */
@Composable
internal fun SessionTitle(
    color: RemoteColor,
    size: Int = 16,
    weight: FontWeight = FontWeight.Bold,
    maxLines: Int = 2,
    align: RemoteTextAlign? = null,
    modifier: RemoteModifier = RemoteModifier,
) = Label(input(SessionContract.title), color, size, weight, modifier, maxLines = maxLines, align = align)

@Composable
internal fun SessionRoom(
    color: RemoteColor,
    modifier: RemoteModifier = RemoteModifier,
    size: Int = 12,
    prefix: String = "",
) {
    val room = input(SessionContract.room)
    Label(if (prefix.isEmpty()) room else prefix.rs + room, color, size, FontWeight.Medium, modifier)
}

// A single accessible action, independent of the visible breakpoint, ellipsis and image labels.
internal fun RemoteModifier.widgetAction(action: RemoteAction, label: RemoteString): RemoteModifier =
    clickable(action).clearAndSetSemantics {
        role = RemoteRole.Button
        contentDescription = label
    }

/** The bookmark button's tap, read out as what it does rather than as the star or heart it draws. */
internal fun RemoteModifier.bookmarkAction(action: RemoteAction, bookmarked: RemoteBoolean): RemoteModifier =
    widgetAction(action, bookmarked.select("Remove bookmark".rs, "Add bookmark".rs))

/** A speaker's photo, which opens full screen: read out as whose it is, as Confetti's own page does. */
internal fun RemoteModifier.photoAction(action: RemoteAction, name: RemoteString): RemoteModifier =
    widgetAction(action, "Photo of ".rs + name)

/** Share the agenda card surface, with a static status and one tap for the whole widget. */
@Composable
internal fun LauncherSession(
    surface: RemoteModifier,
    c: BrandColors,
    titleWeight: FontWeight = FontWeight.Bold,
    horizontalPadding: Int = 12,
) {
    val C = SessionContract
    val live = inputBool(C.live)
    val status = live.select("Now".rs, "Next".rs)
    val time = input(C.time)
    val room = input(C.room)
    val speakers = input(C.speakers)
    val summary = status + ", ".rs + time + ", ".rs + input(C.title) +
        room.isNotEmpty.select(", ".rs + room, "".rs) + speakers.isNotEmpty.select(", ".rs + speakers, "".rs)
    RemoteColumn(
        modifier = surface.widgetAction(emit(C.open), summary)
            .padding(horizontal = horizontalPadding.rdp, vertical = 8.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(2.rdp, RemoteAlignment.CenterVertically),
    ) {
        Label(time, c.primary, size = 11, weight = FontWeight.SemiBold)
        SessionTitle(c.onSurface, size = 14, weight = titleWeight)
        RemoteRow(
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(5.rdp),
        ) {
            WidgetPill(status, c.primary, c.onPrimary)
            val separator = (room.isNotEmpty and speakers.isNotEmpty).select(" · ".rs, "".rs)
            Label(
                room + separator + speakers, c.muted, size = 11, weight = FontWeight.Medium,
                modifier = RemoteModifier.weight(1f.rf), maxLines = 2,
            )
        }
    }
}

/** A small filled pill of [text]: a session status or an agenda slot. */
@Composable
internal fun WidgetPill(text: RemoteString, background: RemoteColor, content: RemoteColor, modifier: RemoteModifier = RemoteModifier) {
    RemoteBox(
        modifier = modifier
            .clip(RemoteRoundedCornerShape(50.rdp))
            .background(background)
            .padding(horizontal = 6.rdp, vertical = 1.rdp),
    ) {
        Label(text, content, size = 10)
    }
}

/** The longest `speakers` line that fits beside the bookmark button on a phone in every look's type. */
private const val SPEAKER_LINE_CHARS = 30

/**
 * A session's speakers on one line, each its own link: `openSpeaker` with that speaker's `id`, so
 * tapping one of two speakers opens that one (the card's own tap still opens the session). Side by
 * side, each link has room for a 48dp touch target above and below it; on lines of their own, one
 * name's target covered the next.
 *
 * Names too long for one line ([SPEAKER_LINE_CHARS]) are plain text that wraps: in a row, the ones
 * after a long name are squeezed to "…" (a flow row would wrap them, but it's newer than the players
 * the catalog serves). The session's page has a link for each. One speaker is always a link.
 */
@Composable
fun SpeakerLinks(color: RemoteColor, size: Int = 13, weight: FontWeight = FontWeight.Normal, modifier: RemoteModifier = RemoteModifier) {
    val list = SessionContract.speakerList
    val count = listCount(list)
    val names = input(SessionContract.speakers)
    val wrapped = names.length.isGreaterThan(SPEAKER_LINE_CHARS.ri) and count.isGreaterThan(1.ri)
    RemoteColumn(modifier = modifier) {
        RemoteRow(RemoteModifier.visibility(wrapped.select(GONE.ri, VISIBLE.ri))) {
            for (i in 0 until list.max) {
                val shown = RemoteModifier.visibility(count.isGreaterThan(i.ri).visibleIf())
                // The gap is padding: some players trim a trailing space.
                if (i > 0) Label(",".rs, color, size = size, weight = weight, modifier = shown.clearAndSetSemantics {}.padding(end = 4.rdp))
                Label(
                    listText(list, i, SessionContract.speakerName), color, size = size, weight = weight, maxLines = 2,
                    modifier = shown.clickable(emit(SessionContract.openSpeaker, listText(list, i, SessionContract.speakerId))),
                )
            }
        }
        Label(names, color, size = size, weight = weight, maxLines = 2, modifier = RemoteModifier.visibility(wrapped.visibleIf()))
    }
}

/** A break's glyph: ☕ for a break between talks, 🎉 for a party, ⓘ for anything else (registration). */
@Composable
fun BreakIcon(color: RemoteColor, size: Int = 18) {
    val c = BreakContract
    Label(inputBool(c.coffee).select("☕".rs, inputBool(c.social).select("🎉".rs, "ⓘ".rs)), color, size = size, weight = FontWeight.Normal)
}

/** A pill that only shows while [live] is true, breathing on the player's clock. */
@Composable
fun LivePill(live: RemoteBoolean, background: RemoteColor, content: RemoteColor, text: String = "LIVE") {
    RemoteBox(
        modifier = RemoteModifier
            .visibility(live.visibleIf())
            .alpha(pulse())
            .clip(RemoteRoundedCornerShape(50.rdp))
            .background(background)
            .padding(horizontal = 8.rdp, vertical = 2.rdp),
    ) {
        Label(text.rs, content, size = 11)
    }
}

/** A small rounded tag. */
@Composable
fun Chip(
    text: RemoteString,
    background: RemoteColor,
    content: RemoteColor,
    corner: Int = 50,
    modifier: RemoteModifier = RemoteModifier,
) {
    RemoteBox(
        modifier = modifier
            .clip(RemoteRoundedCornerShape(corner.rdp))
            .background(background)
            .padding(horizontal = 10.rdp, vertical = 4.rdp),
    ) {
        Label(text, content, size = 12, weight = FontWeight.SemiBold)
    }
}
