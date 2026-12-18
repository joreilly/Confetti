package dev.johnoreilly.confetti.wear.bookmarks

import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

context(components: WearComponents)
@Composable
fun BookmarksRoute(
    component: BookmarksComponent,
) {
    val uiState by component.uiState.collectAsStateWithLifecycle()

    BookmarksScreen(
        uiState = uiState,
        sessionSelected = {
            component.onSessionClicked(it)
        },
        // Removing from this list isn't wired to the account yet (the list is a one-shot
        // network query and would not update), so don't offer an Unbookmark that does nothing.
        addBookmark = null,
        removeBookmark = null,
    )
}