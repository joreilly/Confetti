package dev.johnoreilly.confetti.ui.component

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Text auto-size that shrinks text, in [step]s from [max] down to [min], until it shows in full
 * on at most [lines] lines with every word whole.
 *
 * Unlike [TextAutoSize.StepBased], it counts an ellipsized line, or a word broken across lines, as
 * not fitting. StepBased only shrinks text that overflows its bounds, so a long surname ellipsized
 * at the end of the last line ("Bartholomew Featherstoneha…") is left cut at full size.
 *
 * At [min] the text is laid out as its `Text` says: give that a `maxLines` above [lines] so a word
 * too long even at [min] (a large font scale in a narrow cell) wraps rather than being cut.
 */
data class ShrinkToFit(
    val min: TextUnit,
    val max: TextUnit,
    val lines: Int,
    val step: TextUnit = 1.sp,
) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var size = max.value
        while (size > min.value) {
            if (performLayout(constraints, text, size.sp).fits(text.text)) return size.sp
            size -= step.value
        }
        return min
    }

    private fun TextLayoutResult.fits(text: String): Boolean =
        lineCount <= lines && !didOverflowHeight && !didOverflowWidth &&
            (0 until lineCount).none { isLineEllipsized(it) } &&
            (0 until lineCount - 1).none { line ->
                val end = getLineEnd(line)
                end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
            }
}
