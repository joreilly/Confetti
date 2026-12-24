package dev.johnoreilly.confetti.wear.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import dev.johnoreilly.confetti.R

/**
 * What a screen reader finds on a placeholder: "Loading…" when [announced], otherwise nothing.
 * Announce one placeholder on a screen, so that it's heard once and not for every empty card.
 */
@Composable
fun Modifier.loadingSemantics(announced: Boolean = true): Modifier {
    val loading = stringResource(R.string.loading)
    return clearAndSetSemantics { if (announced) contentDescription = loading }
}
