package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import com.russhwolf.settings.ExperimentalSettingsApi
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.decompose.ColorStyle
import dev.johnoreilly.confetti.decompose.DefaultSettingsComponent
import dev.johnoreilly.confetti.decompose.DarkThemeConfig
import org.koin.compose.koinInject

/**
 * True inside a conference whose colours are the user's Material 3 dynamic colours rather than the
 * conference's seeded scheme, so components a conference restyles can follow them.
 */
val LocalDynamicColorInUse = staticCompositionLocalOf { false }

@OptIn(ExperimentalStdlibApi::class)
@Composable
fun ConferenceMaterialTheme(
    seedColorString: String?,
    useDynamicColor: Boolean = false,
    darkThemeConfig: DarkThemeConfig = DarkThemeConfig.FOLLOW_SYSTEM,
    colorStyle: ColorStyle = ColorStyle.Default,
    content: @Composable () -> Unit,
) {
    if (useDynamicColor) {
        // The user's dynamic (wallpaper) colours, from the theme around this one: say so, so
        // conference-styled slots take them too instead of the conference's palette.
        CompositionLocalProvider(LocalDynamicColorInUse provides true, content = content)
        return
    }

    // A `@ThemeCatalog` provider has already installed the theme the preview viewer asked for;
    // installing ours over the top would shadow it and pin every theme in the switcher to identical
    // pixels. Stand down, clearing the flag so deliberately nested theming still applies. Always
    // false in production. See [LocalPreviewThemeOverride].
    if (LocalPreviewThemeOverride.current) {
        ConsumePreviewThemeOverride(content)
        return
    }

    val shouldUseDarkTheme = shouldUseDarkTheme(darkThemeConfig)

    var seedColor = Color(0xFF008000)
    seedColorString?.let {
        try {
            seedColor = Color(seedColorString.hexToLong(HexFormat { number.prefix = "0x" }))
        } catch (e: Exception) {
            println(e)
        }
    }
    val colorScheme = rememberDynamicColorScheme(
        primary = seedColor,
        isDark = shouldUseDarkTheme,
        isAmoled = false,
        style = colorStyle.toPaletteStyle(),
    )

    MaterialTheme(colorScheme = colorScheme) {
        // MaterialTheme sets the colour scheme but NOT LocalContentColor — only a Surface does
        // that. Content hosted outside a Surface (or under a Surface whose colour is not a
        // scheme role, e.g. the Android theme's black background) therefore drew its text and
        // icons in the local's default Color.Black, even in the dark scheme: dark text on a
        // dark background on the Choose Conference screen (issue #738). Anchor it to the
        // scheme's onBackground here, mirroring ConfettiTheme; a Surface still overrides this
        // with its own content colour, so content inside one is unchanged.
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
            content()
        }
    }
}

/**
 * Settings-aware wrapper around [ConferenceMaterialTheme]. Reads the user's
 * theme preferences from Koin-provided [AppSettings] and forwards them as
 * plain parameters, so the theme function itself stays free of DI.
 *
 * Falls back to defaults under [LocalInspectionMode] (previews, screenshot
 * tests) where Koin may not be initialised.
 */
@OptIn(ExperimentalSettingsApi::class)
@Composable
fun ConferenceMaterialThemeFromSettings(
    seedColorString: String?,
    content: @Composable () -> Unit,
) {
    if (LocalInspectionMode.current) {
        ConferenceMaterialTheme(seedColorString, content = content)
        return
    }

    val appSettings = koinInject<AppSettings>()
    val useDynamicColor by appSettings.settings.getBooleanFlow("useDynamicColorKey", false)
        .collectAsState(false)
    val darkThemeConfigString by appSettings.settings.getStringFlow(
        "darkThemeConfigKey",
        DarkThemeConfig.FOLLOW_SYSTEM.toString()
    ).collectAsState(DarkThemeConfig.FOLLOW_SYSTEM.toString())
    val colorStyleString by appSettings.settings.getStringFlow(
        DefaultSettingsComponent.colorStyleKey,
        ColorStyle.Default.name
    ).collectAsState(ColorStyle.Default.name)

    ConferenceMaterialTheme(
        seedColorString = seedColorString,
        useDynamicColor = useDynamicColor,
        darkThemeConfig = DarkThemeConfig.valueOf(darkThemeConfigString),
        colorStyle = ColorStyle.fromString(colorStyleString),
        content = content,
    )
}

@Composable
private fun shouldUseDarkTheme(
    darkThemeConfig: DarkThemeConfig?,
): Boolean = when (darkThemeConfig) {
    DarkThemeConfig.FOLLOW_SYSTEM, null -> isSystemInDarkTheme()
    DarkThemeConfig.LIGHT -> false
    DarkThemeConfig.DARK -> true
}

// Vibrant keeps more of a conference's seed colour than TonalSpot, which mutes pale seeds to
// near-grey; Fidelity uses the seed itself for containers.
private fun ColorStyle.toPaletteStyle(): PaletteStyle = when (this) {
    ColorStyle.SUBTLE -> PaletteStyle.TonalSpot
    ColorStyle.VIBRANT -> PaletteStyle.Vibrant
    ColorStyle.EXACT -> PaletteStyle.Fidelity
}
