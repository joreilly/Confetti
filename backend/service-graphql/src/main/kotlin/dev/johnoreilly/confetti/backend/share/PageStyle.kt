package dev.johnoreilly.confetti.backend.share

import dev.johnoreilly.confetti.livery.ConferenceLook
import dev.johnoreilly.confetti.livery.ConferenceLook.Colors
import dev.johnoreilly.confetti.livery.LinkImages
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.bodyValueAndAwait
import org.springframework.web.reactive.function.server.buildAndAwait
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val logger = LoggerFactory.getLogger(PageStyle::class.java)

/** The colours and typeface of a conference's pages, light and dark. */
class PageStyle(val light: Colors, val dark: Colors, private val fonts: List<Pair<String, ConferenceLook.Font>> = emptyList()) {
  /** Custom properties for the page's stylesheet, and the typeface's files. */
  fun css(): String = buildString {
    for ((url, font) in fonts) {
      append("@font-face{font-family:Conference;src:url(\"$url\");font-weight:${font.weight};")
      append("font-style:${if (font.italic) "italic" else "normal"};font-display:swap}\n")
    }
    append(":root{color-scheme:light dark;--brand-font:${if (fonts.isEmpty()) "" else "Conference,"}$SYSTEM_FONT;${light.properties()}}\n")
    append("@media (prefers-color-scheme:dark){:root{${dark.properties()}}}")
  }

  private fun Colors.properties() =
    "--primary:${primary.css()};--primary-text:${readable(primary, onSurface, surface).css()};--on-primary:${onPrimary.css()};--secondary:${secondary.css()};--tertiary:${tertiary.css()};" +
      "--surface:${surface.css()};--on-surface:${onSurface.css()};--muted:${muted.css()}"

  companion object {
    const val SYSTEM_FONT = "system-ui,-apple-system,\"Segoe UI\",Roboto,sans-serif"
    private const val DEFAULT = 0x6750A4
    private const val READABLE = 4.5

    /** [look] where the conference has a catalog of its own, else one made from its [themeColor]. */
    fun of(conference: String, themeColor: String?, look: ConferenceLook?): PageStyle {
      if (look != null) return PageStyle(look.light, look.dark, look.fonts.map { fontUrl(conference, it) to it })
      val seed = parseColor(themeColor) ?: DEFAULT
      return PageStyle(derived(seed, dark = false), derived(seed, dark = true))
    }

    // Under /images/, which confetti-app.dev already sends to this service.
    private fun fontUrl(conference: String, font: ConferenceLook.Font) =
      "/images/font/${with(SessionSharePage) { conference.urlSegment() }}/${font.sha256}"

    /** `#RRGGBB`, or `0xAARRGGBB` as the importers write it. */
    internal fun parseColor(color: String?): Int? =
      color?.let { Regex("(?:#|0[xX][0-9a-fA-F]{2})?([0-9a-fA-F]{6})").matchEntire(it) }?.groupValues?.get(1)?.toInt(16)

    /** The seed on a page tinted with it. */
    private fun derived(seed: Int, dark: Boolean): Colors {
      val surface = mix(if (dark) 0x141316 else 0xFFFFFF, seed, if (dark) 0.08 else 0.06)
      val ink = if (dark) 0xECE6EC else 0x1C1B1F
      val primary = readable(seed, ink, surface)
      return Colors(
        primary = primary,
        onPrimary = if (contrast(0xFFFFFF, primary) >= contrast(0x141316, primary)) 0xFFFFFF else 0x141316,
        secondary = primary,
        tertiary = primary,
        surface = surface,
        onSurface = ink,
        muted = mix(ink, surface, 0.25),
      )
    }

    /** [color] moved towards [ink] only as far as it takes to be read as text on [surface]. */
    internal fun readable(color: Int, ink: Int, surface: Int): Int =
      (0..20).map { mix(color, ink, it / 20.0) }.firstOrNull { contrast(it, surface) >= READABLE } ?: ink

    private fun mix(from: Int, to: Int, amount: Double): Int = listOf(16, 8, 0).fold(0) { color, shift ->
      val a = from shr shift and 0xFF
      val b = to shr shift and 0xFF
      color or ((a + (b - a) * amount).roundToInt() shl shift)
    }

    /** WCAG's contrast ratio. */
    internal fun contrast(a: Int, b: Int): Double =
      (max(luminance(a), luminance(b)) + 0.05) / (min(luminance(a), luminance(b)) + 0.05)

    private fun luminance(color: Int): Double {
      fun channel(shift: Int) = ((color shr shift and 0xFF) / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
      return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    internal fun Int.css() = "#" + toString(16).padStart(6, '0')
  }
}

/** The conference's look for its page, or null: only an extra, so whatever goes wrong with it, the page is served. */
suspend fun LinkImages.pageLook(conference: String): ConferenceLook? = try {
  look(conference)
} catch (e: CancellationException) {
  throw e
} catch (e: Exception) {
  logger.warn("No look for {}", conference, e)
  null
}

/** A file of the typeface a page's [PageStyle] names. Named by its contents, so kept for good. */
suspend fun LinkImages.pageFont(conference: String, sha256: String): ServerResponse {
  val font = font(conference, sha256) ?: return ServerResponse.notFound().buildAndAwait()
  return ServerResponse.ok()
    .contentType(MediaType("font", "ttf"))
    .header("Cache-Control", "public, max-age=31536000, immutable")
    .bodyValueAndAwait(font)
}
