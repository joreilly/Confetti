package dev.johnoreilly.confetti.ui.livery

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.ui.LocalDynamicColorInUse
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.compose.material3.LiveryMaterialTheme
import ee.schimke.livery.compose.material3.LiveryThemeState
import ee.schimke.livery.compose.material3.color
import ee.schimke.livery.compose.material3.rememberLiveryThemeState
import ee.schimke.livery.compose.material3.withHeadingFont
import ee.schimke.livery.protocol.ThemeRoles

/*
 * A conference's colours, shapes, and typography for the whole of its screens, not only its slots:
 * Confetti's own composables (top bars, lists, the session and speaker pages) and the Livery
 * designs drawn among them take the same theme, from one source per conference.
 *
 * - The user's dynamic (wallpaper) colours, when they have them on: both sides take those, while
 *   shapes and typography from the active theme pack still apply.
 * - A conference with a catalog of its own (droidcon, KotlinConf) or an active seasonal theme
 *   (e.g. Halloween on the base catalog): its theme pack seeds the Material scheme in place of the
 *   server's `themeColor`, then `LiveryMaterialTheme` overlays its colours, shapes, and typography.
 * - Any other conference (the base catalog, outside seasonal themes): its own `themeColor`, as
 *   Confetti draws it, and the base designs follow that scheme.
 */

/**
 * Around everything shown for [conference]: [native]'s theme overlaid with [catalog]'s active
 * Livery theme pack (including seasonal themes). [catalog] is null where there's none.
 */
@Composable
internal fun LiveryConferenceTheme(
    catalog: LiveryStyling.SeriesCatalog?,
    native: ConferenceComponents,
    conference: String,
    themeColor: String?,
    content: @Composable () -> Unit,
) {
    if (catalog == null) {
        return native.ConferenceTheme(conference, themeColor) {
            CompositionLocalProvider(LocalSlotsFollowMaterial provides true, content = content)
        }
    }
    val forcedSeason = dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions.forcedSeason
    LaunchedEffect(catalog, forcedSeason) { catalog.applyForcedSeason(forcedSeason) }
    val facts = remember(catalog, conference) { catalog.conferenceFacts(conference) }
    val loaded = rememberLiveryThemeState(
        repository = catalog.repository,
        resources = catalog.resources,
        experiments = catalog.experiments,
        facts = facts,
    )
    // Livery reads the theme after the first frame: until then, the one this conference last drew.
    val liveryTheme = if (loaded == LiveryThemeState()) catalog.lastTheme(conference) ?: loaded else loaded
    SideEffect { catalog.keepTheme(conference, loaded) }

    // The base catalog's packs are only drawn in a season: otherwise its conferences keep their own colours.
    val base = catalog.series == ConferenceSeries.BASE
    val active = liveryTheme.takeIf { !base || it.isFromExperiment }
    val fallbackBrandFont = if (base) null else catalog.rememberBrandFont()
    // One path to [content] with a theme pack or without: a season that loads, starts or ends while a
    // screen is open recolours it, and never rebuilds it (which would lose what it remembers).
    native.ConferenceTheme(conference, active?.seedColor?.toSeed() ?: themeColor) {
        LiveryMaterialTheme(
            theme = active?.forMode(darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f),
            applyColors = !LocalDynamicColorInUse.current,
            surfaceIsCard = true,
            fallbackHeadingFont = fallbackBrandFont,
        ) {
            CompositionLocalProvider(LocalSlotsFollowMaterial provides base, content = content)
        }
    }
}

internal fun Typography.withHeadingFamily(family: FontFamily): Typography = withHeadingFont(family)

/**
 * [this] with the [pack]'s roles that come with their pairing: primary on onPrimary, and the text
 * colours on a surface. The inverse of Livery's `toLiveryTheme()`, which sends a card's colour
 * (`surfaceContainerHigh`) as `theme.surface`: so the pack's `surface` (Confetti's is a tint) is
 * that container here, and Material's page surfaces, derived from the same seed, stay. secondary and
 * tertiary are left out: a pack has no `onSecondary` or `onTertiary` to keep their content legible.
 */
internal fun ColorScheme.withThemePack(pack: Bindings): ColorScheme = copy(
    primary = pack.color(ThemeRoles.PRIMARY) ?: primary,
    onPrimary = pack.color(ThemeRoles.ON_PRIMARY) ?: onPrimary,
    surfaceContainerHigh = pack.color(ThemeRoles.SURFACE) ?: surfaceContainerHigh,
    onSurface = pack.color(ThemeRoles.ON_SURFACE) ?: onSurface,
    onBackground = pack.color(ThemeRoles.ON_SURFACE) ?: onBackground,
    onSurfaceVariant = pack.color(ThemeRoles.ON_SURFACE_VARIANT) ?: onSurfaceVariant,
)

/** As `ConferenceMaterialTheme` reads a seed: `0xAARRGGBB`. */
internal fun Color.toSeed(): String = "0x" + toArgb().toUInt().toString(16).uppercase().padStart(8, '0')
