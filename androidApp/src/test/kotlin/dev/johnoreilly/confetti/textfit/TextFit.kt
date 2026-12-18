package dev.johnoreilly.confetti.textfit

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.text.TextLayoutResult

/**
 * How much of a text must show. Truncation is sometimes the design (a session title gets two lines,
 * then "…"); what a test catches is text cut before it had the room its design promised, such as a
 * name cut to "droi dc…" or a date cut to "10".
 */
sealed interface Fit {
    /** All of it, always: names, dates, times, rooms. */
    data object Whole : Fit

    /** At least [lines] full lines before it may be cut. */
    data class AfterLines(val lines: Int) : Fit
}

/** One text that was cut sooner than its [Fit] allows. */
data class Truncation(val text: String, val shown: String, val lines: Int, val fit: Fit) {
    override fun toString() = "\"$text\" showed \"$shown\" on $lines line(s), but must show ${
        when (fit) {
            Fit.Whole -> "all of it"
            is Fit.AfterLines -> "${fit.lines} full line(s) before it is cut"
        }
    }"
}

/**
 * Every text on screen measured as Compose laid it out (its real lines, ellipsis and overflow, not
 * pixels), checked against [fitOf]: by default [Fit.Whole], so a text a test doesn't mention must
 * show in full. Empty when everything fits.
 */
fun SemanticsNodeInteractionsProvider.truncations(fitOf: (text: String) -> Fit = { Fit.Whole }): List<Truncation> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .mapNotNull { node -> node.layout()?.let { check(it, fitOf) } }

private fun SemanticsNode.layout(): TextLayoutResult? {
    val results = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    // A node without its own text (a merged parent) has nothing to measure.
    return results.firstOrNull()?.takeIf { config.getOrNull(SemanticsProperties.Text) != null }
}

private fun check(layout: TextLayoutResult, fitOf: (String) -> Fit): Truncation? {
    val text = layout.layoutInput.text.text
    if (text.isBlank()) return null
    val lastLine = layout.lineCount - 1
    // Not hasVisualOverflow: it is also true when a wrap-content text is narrower than the width it
    // was measured against, which cuts nothing.
    val cut = layout.didOverflowHeight || layout.isLineEllipsized(lastLine) ||
        layout.getLineEnd(lastLine, visibleEnd = true) < text.trimEnd().length
    if (!cut) return null
    // The lines that fully show: a line cut by the height it was given doesn't count.
    val shownLines = (0..lastLine).count { layout.getLineBottom(it) <= layout.size.height + 0.5f }
    val shownEnd = if (shownLines == 0) 0 else layout.getLineEnd(shownLines - 1, visibleEnd = true)
    val fit = fitOf(text)
    val ok = when (fit) {
        Fit.Whole -> false
        is Fit.AfterLines -> shownLines >= fit.lines
    }
    return if (ok) null else Truncation(text, text.take(shownEnd) + "…", shownLines, fit)
}
