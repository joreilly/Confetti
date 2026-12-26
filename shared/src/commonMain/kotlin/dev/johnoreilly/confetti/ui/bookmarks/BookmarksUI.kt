package dev.johnoreilly.confetti.ui.bookmarks

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.foundation.layout.RowScope
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.bookmarks
import dev.johnoreilly.confetti.presentation.BookmarksComponent
import dev.johnoreilly.confetti.ui.HomeScaffold
import org.jetbrains.compose.resources.stringResource

@Composable
context(components: ConferenceComponents)
fun BookmarksUI(
    component: BookmarksComponent,
    windowSizeClass: WindowSizeClass,
    topBarNavigationIcon: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
) {
    val loading by component.loading.collectAsStateWithLifecycle(initialValue = true)
    val pastSessions by component.pastSessions.collectAsStateWithLifecycle(initialValue = emptyMap())
    val upcomingSessions by component.upcomingSessions.collectAsStateWithLifecycle(initialValue = emptyMap())
    val bookmarks by component.bookmarks.collectAsStateWithLifecycle(initialValue = emptySet())

    val title = stringResource(Res.string.bookmarks)
    HomeScaffold(
        title = title,
        titleContent = { components.TopBarTitle(component.conference, title) },
        windowSizeClass = windowSizeClass,
        topBarNavigationIcon = topBarNavigationIcon,
        topBarActions = topBarActions,
    ) {
        BookmarksView(
            conference = component.conference,
            navigateToSession = component::onSessionClicked,
            navigateToSpeaker = component::onSpeakerClicked,
            onSignIn = component::onSignInClicked,
            pastSessions = pastSessions,
            upcomingSessions = upcomingSessions,
            bookmarks = bookmarks,
            addBookmark = component::addBookmark,
            removeBookmark = component::removeBookmark,
            loading = loading,
            isLoggedIn = component.isLoggedIn,
        )
    }
}
