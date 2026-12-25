package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.Bindings
import ee.schimke.livery.protocol.NamedValue

/** A conference series' look, from its published catalog, for a page that isn't a Livery document. */
class ConferenceLook(val light: Colors, val dark: Colors, val fonts: List<Font>) {
    /** Each 0xRRGGBB. */
    data class Colors(
        val primary: Int,
        val onPrimary: Int,
        val secondary: Int,
        val tertiary: Int,
        val surface: Int,
        val onSurface: Int,
        val muted: Int,
    ) {
        companion object {
            /** Null for a theme pack that leaves one out. */
            fun of(pack: Bindings): Colors? {
                fun role(name: String) = (pack.values["theme.$name"] as? NamedValue.Color)?.let { (it.argb and 0xFFFFFF).toInt() }
                return Colors(
                    primary = role("primary") ?: return null,
                    onPrimary = role("onPrimary") ?: return null,
                    secondary = role("secondary") ?: return null,
                    tertiary = role("tertiary") ?: return null,
                    surface = role("surface") ?: return null,
                    onSurface = role("onSurface") ?: return null,
                    muted = role("onSurfaceVariant") ?: return null,
                )
            }
        }
    }

    /** One face of the typeface: the file is [LinkImages.font]'s. */
    data class Font(val sha256: String, val weight: Int, val italic: Boolean)
}
