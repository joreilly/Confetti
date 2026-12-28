package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import com.russhwolf.settings.ExperimentalSettingsApi
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.decompose.ColorStyle
import dev.johnoreilly.confetti.decompose.DefaultSettingsComponent
import dev.johnoreilly.confetti.decompose.DarkThemeConfig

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

    MaterialExpressiveTheme(colorScheme, MotionScheme.expressive(), content = content)
}

/**
 * The settings the app's themes follow, which each platform's root provides. Null where there are
 * none, as in previews and screenshot tests.
 */
val LocalAppSettings = staticCompositionLocalOf<AppSettings?> { null }

/**
 * Settings-aware wrapper around [ConferenceMaterialTheme]. Reads the user's
 * theme preferences from [LocalAppSettings] and forwards them as
 * plain parameters, so the theme function itself stays free of DI.
 *
 * Falls back to defaults where no settings are provided (previews, screenshot tests).
 */
@OptIn(ExperimentalSettingsApi::class)
@Composable
fun ConferenceMaterialThemeFromSettings(
    seedColorString: String?,
    content: @Composable () -> Unit,
) {
    val appSettings = LocalAppSettings.current
    if (appSettings == null) {
        ConferenceMaterialTheme(seedColorString, content = content)
        return
    }

    val useDynamicColor by appSettings.settings.getBooleanFlow("useDynamicColorKey", false)
        .collectAsStateWithLifecycle(false)
    val darkThemeConfigString by appSettings.settings.getStringFlow(
        "darkThemeConfigKey",
        DarkThemeConfig.FOLLOW_SYSTEM.toString()
    ).collectAsStateWithLifecycle(DarkThemeConfig.FOLLOW_SYSTEM.toString())
    val colorStyleString by appSettings.settings.getStringFlow(
        DefaultSettingsComponent.colorStyleKey,
        ColorStyle.Default.name
    ).collectAsStateWithLifecycle(ColorStyle.Default.name)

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
