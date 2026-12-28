package dev.johnoreilly.confetti.ui

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.window.core.layout.WindowSizeClass
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.panels.ChildPanels
import com.arkivanov.decompose.extensions.compose.experimental.panels.ChildPanelsAnimators
import com.arkivanov.decompose.extensions.compose.experimental.stack.ChildStack
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimator
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade as fadePage
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import dev.johnoreilly.confetti.decompose.ConferencesComponent
import kotlin.coroutines.cancellation.CancellationException
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.agent_assistant
import confetti.shared.generated.resources.bookmarks
import confetti.shared.generated.resources.schedule
import confetti.shared.generated.resources.speakers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.johnoreilly.confetti.decompose.AppComponent
import dev.johnoreilly.confetti.decompose.ConferenceComponent
import dev.johnoreilly.confetti.decompose.DefaultAppComponent
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.PaneComponent
import dev.johnoreilly.confetti.ui.bookmarks.BookmarksUI
import dev.johnoreilly.confetti.ui.component.LoadingView
import dev.johnoreilly.confetti.ui.component.ShrinkToFit
import dev.johnoreilly.confetti.ui.search.SearchUI
import dev.johnoreilly.confetti.ui.sessions.SessionDetailsUI
import dev.johnoreilly.confetti.ui.sessions.SessionsUI
import dev.johnoreilly.confetti.ui.settings.SettingsUI
import dev.johnoreilly.confetti.ui.speakers.SpeakerDetailsUI
import dev.johnoreilly.confetti.ui.speakers.SpeakersUI
import dev.johnoreilly.confetti.ui.venue.VenueUI
import dev.johnoreilly.confetti.utils.currentWindowSizeClass
import dev.johnoreilly.confetti.utils.isCompact
import dev.johnoreilly.confetti.utils.isExpanded
import org.jetbrains.compose.resources.stringResource

@Composable
context(components: ConferenceComponents)
fun App(component: DefaultAppComponent) {
    Children(
        stack = component.stack,
        animation = stackAnimation(animator = fade() + scale())
    ) {
        when (val child = it.instance) {
            is AppComponent.Child.Initializing -> LoadingView()
            is AppComponent.Child.Onboarding -> OnboardingUI(child.component)
            is AppComponent.Child.Conferences -> {
                PrepareConferences(child.component)
                ConferenceListView(child.component)
            }
            is AppComponent.Child.Conference -> ConferenceView(child.component)
        }
    }
}

/**
 * Prepares the listed conferences' components while the list is open, so the one picked opens
 * complete (its designs chosen and readied) rather than readying them as its screens first draw.
 */
@Composable
context(components: ConferenceComponents)
private fun PrepareConferences(component: ConferencesComponent) {
    val state by component.uiState.subscribeAsState()
    val conferences = (state as? ConferencesComponent.Success)?.conferenceListByYear?.values?.flatten()?.map { it.id }.orEmpty()
    LaunchedEffect(conferences) {
        for (conference in conferences) {
            try {
                components.prepare(conference)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Readied as its screens draw instead.
            }
        }
    }
}

@OptIn(ExperimentalDecomposeApi::class)
@Composable
context(components: ConferenceComponents)
fun ConferenceView(component: ConferenceComponent) {
    val hasRoomForTwoPanes = currentWindowSizeClass().isExpanded
    LaunchedEffect(component, hasRoomForTwoPanes) { component.setTwoPanes(hasRoomForTwoPanes) }

    val panes by component.panes.subscribeAsState()
    val details = panes.details?.instance
    components.ConferenceTheme(component.conference, component.conferenceThemeColor) {
        ChildPanels(
            panels = component.panes,
            mainChild = { ListPane(it.instance, component, details.takeIf { panes.mode == ChildPanelsMode.DUAL }) },
            detailsChild = { DetailPane(it.instance, component, isBesideList = panes.mode == ChildPanelsMode.DUAL) },
            // Between the panes too.
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            layout = remember(details != null) { ListDetailLayout(hasDetails = details != null) },
            animators = remember {
                ChildPanelsAnimators(
                    main = { _, mode, _, isPredictiveBack -> paneAnimator(mode, isPredictiveBack) },
                    details = { _, mode, _, isPredictiveBack -> paneAnimator(mode, isPredictiveBack) },
                )
            },
            predictiveBackParams = { screenPredictiveBack(component.backHandler, component::onBackClicked) },
        )
    }
}

/** A pane opens over the other as any screen does; beside it, it is just there. */
@OptIn(ExperimentalDecomposeApi::class)
private fun paneAnimator(mode: ChildPanelsMode, isPredictiveBack: Boolean): StackAnimator? =
    if (mode == ChildPanelsMode.SINGLE) screenAnimator(isPredictiveBack) else null

/** The list shown, with [detailsBeside] what was opened from it when that is in a pane of its own. */
@OptIn(ExperimentalDecomposeApi::class)
@Composable
context(components: ConferenceComponents)
private fun ListPane(pane: PaneComponent, component: ConferenceComponent, detailsBeside: PaneComponent?) {
    val windowSizeClass = currentWindowSizeClass().let { if (detailsBeside != null) it.listPane() else it }
    val openDetail = detailsBeside?.stack?.subscribeAsState()?.value?.items?.first()?.configuration

    CompositionLocalProvider(LocalOpenDetail provides openDetail) {
        ChildStack(
            stack = pane.stack,
            modifier = Modifier.clipToBounds(),
            animation = screenAnimation(pane.backHandler, component::onBackClicked),
        ) {
            PageView(it.instance, component, windowSizeClass)
        }
    }
}

@OptIn(ExperimentalDecomposeApi::class)
@Composable
context(components: ConferenceComponents)
private fun DetailPane(pane: PaneComponent, component: ConferenceComponent, isBesideList: Boolean) {
    ChildStack(
        stack = pane.stack,
        modifier = Modifier.clipToBounds(),
        animation = screenAnimation(
            backHandler = pane.backHandler,
            onBack = component::onBackClicked,
            // Beside a list, a page takes another's place rather than coming over the whole window.
            animator = { isPredictiveBack -> if (isBesideList) fadePage() else screenAnimator(isPredictiveBack) },
        ),
    ) {
        PageView(it.instance, component, currentWindowSizeClass())
    }
}

/** A page, in a pane of [windowSizeClass]. */
@Composable
context(components: ConferenceComponents)
private fun PageView(child: ConferenceComponent.Child, component: ConferenceComponent, windowSizeClass: WindowSizeClass) {
    when (child) {
        is ConferenceComponent.Child.Home -> HomeView(child.component, windowSizeClass)
        is ConferenceComponent.Child.SessionDetails -> SessionDetailsUI(child.component)
        is ConferenceComponent.Child.SpeakerDetails -> SpeakerDetailsUI(child.component)
        is ConferenceComponent.Child.Venue ->
            VenueUI(
                component = child.component,
                windowSizeClass = windowSizeClass,
                topBarNavigationIcon = {
                    IconButton(onClick = component::onBackClicked) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )

        is ConferenceComponent.Child.Settings -> {
            child.component?.let { childComponent ->
                SettingsUI(childComponent, component::onBackClicked)
            }
        }

        is ConferenceComponent.Child.Agent -> {
            ConferenceAgentView(
                component = child.component,
                onCloseClick = component::onBackClicked
            )
        }

        is ConferenceComponent.Child.Search -> {
            SearchUI(
                component = child.component,
                windowSizeClass = windowSizeClass,
                onBackClick = component::onBackClicked,
            )
        }
    }
}


@Composable
context(components: ConferenceComponents)
fun HomeView(
    component: HomeComponent,
    /** Of the pane this is in, which is not the whole window while something is open beside it. */
    windowSizeClass: WindowSizeClass = currentWindowSizeClass(),
) {
    val shouldShowNavRail = !currentWindowSizeClass().isCompact
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = remember { HazeState() }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        // The rail and the insets around it are clear: without this they show the window's own colour,
        // not the conference's.
        Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (shouldShowNavRail) {
                NavigationRail(component)
            }

            val agentEnabled by produceState(initialValue = false) {
                value = component.isAgentEnabled()
            }

            val topBarNavigationIcon: @Composable () -> Unit = {
                if (agentEnabled) {
                    IconButton(onClick = component::onAgentClicked) {
                        Icon(
                            imageVector = Icons.Filled.Assistant,
                            contentDescription = stringResource(Res.string.agent_assistant),
                        )
                    }
                }
            }

            val topBarActions: @Composable RowScope.() -> Unit = {
                IconButton(onClick = { component.onSearchClicked() }) {
                    Icon(Icons.Outlined.Search, contentDescription = "search")
                }
            }

            Scaffold(
                bottomBar = {
                    if (!shouldShowNavRail) {
                        HazeBottomBar(hazeState = hazeState) {
                            BottomBarItems(component)
                        }
                    }
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0.dp)
            ) { innerPadding ->
                val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val bottomPadding = if (!shouldShowNavRail) {
                    innerPadding.calculateBottomPadding()
                } else {
                    navigationBarsPadding
                }
                CompositionLocalProvider(
                    LocalBottomNavigationPadding provides bottomPadding
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                    ) {

                        Children(stack = component.stack) {
                            when (val child = it.instance) {
                                is HomeComponent.Child.Sessions ->
                                    SessionsUI(
                                        component = child.component,
                                        windowSizeClass = windowSizeClass,
                                        topBarNavigationIcon = topBarNavigationIcon,
                                        topBarActions = topBarActions,
                                        snackbarHostState = snackbarHostState
                                    )

                                is HomeComponent.Child.Speakers ->
                                    SpeakersUI(
                                        component = child.component,
                                        windowSizeClass = windowSizeClass,
                                        topBarNavigationIcon = topBarNavigationIcon,
                                        topBarActions = topBarActions,
                                    )

                                is HomeComponent.Child.Bookmarks ->
                                    BookmarksUI(
                                        component = child.component,
                                        windowSizeClass = windowSizeClass,
                                        topBarNavigationIcon = topBarNavigationIcon,
                                        topBarActions = topBarActions,
                                    )

                                is HomeComponent.Child.Account ->
                                    dev.johnoreilly.confetti.ui.account.AccountUI(
                                        component = child.component,
                                        windowSizeClass = windowSizeClass,
                                        topBarNavigationIcon = topBarNavigationIcon,
                                        topBarActions = topBarActions,
                                    )
                            }
                        }

                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationRail(component: HomeComponent) {
    NavigationRail(
        modifier = Modifier.safeDrawingPadding(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        NavigationButtons(component = component) { isSelected, icon, text, badgeCount, onClick ->
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.12f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "NavRailItemScale"
            )
            NavigationRailItem(
                selected = isSelected,
                onClick = onClick,
                icon = {
                    Box(modifier = Modifier.scale(scale)) {
                        BadgedBox(
                            badge = {
                                if (badgeCount > 0) {
                                    Badge {
                                        val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                                        Text(badgeText)
                                    }
                                }
                            }
                        ) {
                            icon()
                        }
                    }
                },
                label = { NavigationLabel(text) },
            )
        }
    }
}


@Composable
fun HazeBottomBar(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    NavigationBar(
        modifier = modifier.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = rememberHazeBlurStyle(
                background = MaterialTheme.colorScheme.surface,
                tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                radius = 25.dp,
            )
        ),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = 0.dp,
        containerColor = Color.Transparent,
        content = content,
    )
}

@Composable
private fun RowScope.BottomBarItems(component: HomeComponent) {
    NavigationButtons(component = component) { isSelected, icon, text, badgeCount, onClick ->
        val scale by animateFloatAsState(
            targetValue = if (isSelected) 1.12f else 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "NavItemScale"
        )
        NavigationBarItem(
            selected = isSelected,
            onClick = onClick,
            icon = {
                Box(modifier = Modifier.scale(scale)) {
                    BadgedBox(
                        badge = {
                            if (badgeCount > 0) {
                                Badge {
                                    val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                                    Text(badgeText)
                                }
                            }
                        }
                    ) {
                        icon()
                    }
                }
            },
            label = { NavigationLabel(text) },
        )
    }
}


/**
 * A tab's name in the conference's typeface: the one its theme gives titles, as Material's label
 * styles keep the default. It shrinks to stay on one line where a wide typeface or a large font
 * size wouldn't fit.
 */
@Composable
private fun NavigationLabel(text: String) {
    val style = LocalTextStyle.current.copy(fontFamily = MaterialTheme.typography.titleSmall.fontFamily)
    Text(
        text = text,
        style = style,
        maxLines = 1,
        autoSize = ShrinkToFit(min = 8.sp, max = style.fontSize, lines = 1),
    )
}

@Composable
private fun <T> T.NavigationButtons(
    component: HomeComponent,
    content: @Composable T.(
        isSelected: Boolean,
        icon: @Composable () -> Unit,
        text: String,
        badgeCount: Int,
        onClick: () -> Unit,
    ) -> Unit,
) {
    val stack by component.stack.subscribeAsState()
    val activeChild = stack.active.instance
    val upcomingBookmarksCount by component.upcomingBookmarksCount.collectAsStateWithLifecycle(initialValue = 0)

    content(
        activeChild is HomeComponent.Child.Sessions,
        {
            Icon(
                imageVector = if (activeChild is HomeComponent.Child.Sessions) Icons.Filled.CalendarToday else Icons.Outlined.CalendarToday,
                contentDescription = stringResource(Res.string.schedule),
            )
        },
        stringResource(Res.string.schedule),
        0,
        component::onSessionsTabClicked,
    )

    content(
        activeChild is HomeComponent.Child.Speakers,
        {
            Icon(
                imageVector = if (activeChild is HomeComponent.Child.Speakers) Icons.Filled.People else Icons.Outlined.People,
                contentDescription = stringResource(Res.string.speakers),
            )
        },
        stringResource(Res.string.speakers),
        0,
        component::onSpeakersTabClicked,
    )

    content(
        activeChild is HomeComponent.Child.Bookmarks,
        {
            Icon(
                imageVector = if (activeChild is HomeComponent.Child.Bookmarks) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks,
                contentDescription = stringResource(Res.string.bookmarks),
            )
        },
        stringResource(Res.string.bookmarks),
        upcomingBookmarksCount,
        component::onBookmarksTabClicked,
    )

    val isAccountSelected = activeChild is HomeComponent.Child.Account
    val userPhotoUrl = component.user?.photoUrl
    content(
        isAccountSelected,
        {
            if (userPhotoUrl != null) {
                AsyncImage(
                    model = userPhotoUrl,
                    contentDescription = "Account",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = if (isAccountSelected) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle,
                    contentDescription = "Account",
                )
            }
        },
        "Account",
        0,
        component::onAccountTabClicked,
    )
}
