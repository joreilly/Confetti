package dev.johnoreilly.confetti.livery

import androidx.compose.ui.graphics.Color

/**
 * A conference's look as data. Every colour here is the *preview* (initial) value of a named
 * value in the document, so a theme pack (catalog/themes/<series>.json) can change it later
 * without re-capturing: that's the knob an admin's agent turns first.
 */
data class ConferenceBrand(
    /** The `series` tag on every design, which the app queries by. */
    val series: String,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val tertiary: Color,
    val surface: Color,
    val onSurface: Color,
    val muted: Color,
    /**
     * The typeface every label is set in: a family in the series catalog's `fonts/fonts.json`
     * (shipped with the templates, so it draws the same on every device) or `system:<family>`.
     * Null: the platform's default.
     */
    val fontFamily: String?,
)

/**
 * Confetti's own look, for every conference without a catalog of its own: the app's Material
 * colours (the theme packs set them per mode), the platform's default typeface.
 */
val Confetti = ConferenceBrand(
    series = ConferenceSeries.BASE,
    primary = Color(0xFF8C4190), // Confetti purple (Purple40)
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFA23F16), // Orange40
    tertiary = Color(0xFF006781), // Blue40
    surface = Color(0xFFEDDEE8),
    onSurface = Color(0xFF201A1B),
    muted = Color(0xFF7F747C),
    fontFamily = null,
)

/** Every brand with a catalog; conference brands join in their own PRs. */
val Droidcon = ConferenceBrand(
    series = "droidcon",
    primary = Color(0xFF3DDC84), // Android green
    onPrimary = Color(0xFF0E1116),
    secondary = Color(0xFFB4F54A),
    tertiary = Color(0xFF4285F4),
    surface = Color(0xFF0E1116),
    onSurface = Color(0xFFF5F7FA),
    muted = Color(0xFF9AA4B2),
    // Terminal-flavoured, to go with the green-on-black.
    fontFamily = "Space Mono",
)

val KotlinConf = ConferenceBrand(
    series = "kotlinconf",
    primary = Color(0xFF7F52FF), // Kotlin purple
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFC811E2),
    tertiary = Color(0xFFE54857),
    surface = Color(0xFF19191C),
    onSurface = Color(0xFFFFFFFF),
    muted = Color(0xFFC7C2D6),
    // Geometric and round, to go with the soft corners and the gradient.
    fontFamily = "Poppins",
)

/**
 * Android Makers on the base catalog: the page and type follow the app's light or dark scheme
 * (the base catalog's slots take the conference's Material colours), the programme's coral, navy
 * and teal stay its own.
 */
val AndroidMakersLook = ConferenceBrand(
    series = ConferenceSeries.BASE,
    primary = Color(0xFFE4572E), // coral
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF17255A), // deep navy
    tertiary = Color(0xFF1B998B), // teal
    surface = Color(0xFFFFF6EC), // cream
    onSurface = Color(0xFF17255A),
    muted = Color(0xFF5C6382),
    fontFamily = null,
)

/** DevFest on the base catalog: Google's four colours as fixed accents, the page the app's own. */
val DevFestLook = ConferenceBrand(
    series = ConferenceSeries.BASE,
    primary = Color(0xFF1A73E8), // blue
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFEA4335), // red
    tertiary = Color(0xFF34A853), // green
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF202124),
    muted = Color(0xFF5F6368),
    fontFamily = null,
)

/** Every brand with a catalog of its own (the looks above live in the base one). */
val AllBrands: List<ConferenceBrand> = listOf(Confetti, Droidcon, KotlinConf)
