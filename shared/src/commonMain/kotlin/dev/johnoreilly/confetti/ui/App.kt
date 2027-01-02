package dev.johnoreilly.confetti.ui

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.ChildStack
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade as fadePage
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation as pageAnimation
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.stack.ChildStack
import dev.johnoreilly.confetti.decompose.ConferencesComponent
import dev.johnoreilly.confetti.ui.icons.MaterialSymbols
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
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.DefaultAppComponent
import dev.johnoreilly.confetti.decompose.HomeComponent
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
    // Expressive motion and shapes, in the colours of the theme around the app or of a conference.
    MaterialExpressiveTheme(MaterialTheme.colorScheme, MotionScheme.expressive()) {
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

/**
 * A conference's pages. A wide window shows what was opened from a list beside it, marked in the
 * list; any other, all of them on one stack.
 */
@OptIn(ExperimentalDecomposeApi::class)
@Composable
context(components: ConferenceComponents)
fun ConferenceView(component: ConferenceComponent) {
    val windowSizeClass = currentWindowSizeClass()
    val twoPanes = windowSizeClass.isExpanded
    LaunchedEffect(component, twoPanes) { component.setTwoPanes(twoPanes) }

    val panes by component.panes.subscribeAsState()
    val lists by panes.main.instance.stack.subscribeAsState()
    val details = panes.details?.instance?.stack?.subscribeAsState()?.value
    val beside = details.takeIf { twoPanes }

    components.ConferenceTheme(component.conference, component.conferenceThemeColor) {
        ListDetailLayout(
            list = {
                CompositionLocalProvider(LocalOpenDetail provides beside?.items?.first()?.configuration) {
                    GrowingPages(
                        stack = if (details == null || twoPanes) lists else lists + details,
                        animation = { pageBack, scope ->
                            predictiveBackAnimation(
                                backHandler = component.backHandler,
                                onBack = component::onBackClicked,
                                growsFromItem = { it is ConferenceComponent.Child.SessionDetails || it is ConferenceComponent.Child.SpeakerDetails },
                                pageBack = pageBack,
                                scope = scope,
                            )
                        },
                    ) { child ->
                        PageView(child, component, if (beside != null) windowSizeClass.listPane() else windowSizeClass)
                    }
                }
            },
            detail = beside?.let {
                {
                    // One page takes another's place, rather than coming over the whole window.
                    ChildStack(stack = it, animation = pageAnimation(fadePage())) { page ->
                        PageView(page.instance, component, windowSizeClass)
                    }
                }
            },
        )
    }
}

private operator fun <C : Any, T : Any> ChildStack<C, T>.plus(above: ChildStack<C, T>): ChildStack<C, T> =
    ChildStack(active = above.active, backStack = items + above.backStack)

/** A page, in a pane of [windowSizeClass]. */
@Composable
context(components: ConferenceComponents)
private fun PageView(child: ConferenceComponent.Child, component: ConferenceComponent, windowSizeClass: WindowSizeClass) {
    when (child) {
        is ConferenceComponent.Child.Home -> HomeView(child.component, windowSizeClass)
        is ConferenceComponent.Child.SessionDetails -> SessionDetailsUI(child.component, Modifier.grownFromItem(ConferencePage.Session(child.sessionId)))
        is ConferenceComponent.Child.SpeakerDetails -> SpeakerDetailsUI(child.component, Modifier.grownFromItem(ConferencePage.Speaker(child.speakerId)))
        is ConferenceComponent.Child.Venue ->
            VenueUI(
                component = child.component,
                windowSizeClass = windowSizeClass,
                topBarNavigationIcon = {
                    IconButton(onClick = component::onBackClicked) {
                        Icon(MaterialSymbols.ArrowBack, contentDescription = "Back")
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
fun HomeView(component: HomeComponent, windowSizeClass: WindowSizeClass = currentWindowSizeClass()) {
    // The window's, not the pane's: beside what was opened from it, the home page keeps its rail.
    val shouldShowNavRail = !currentWindowSizeClass().isCompact
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = remember { HazeState() }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        // The rail and the insets around it are clear: without this they show the window's own colour,
        // not the conference's.
        Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (shouldShowNavRail) {
                HomeNavigationRail(component)
            }

            val agentEnabled by produceState(initialValue = false) {
                value = component.isAgentEnabled()
            }

            val topBarNavigationIcon: @Composable () -> Unit = {
                if (agentEnabled) {
                    IconButton(onClick = component::onAgentClicked) {
                        Icon(
                            imageVector = MaterialSymbols.Assistant,
                            contentDescription = stringResource(Res.string.agent_assistant),
                        )
                    }
                }
            }

            val topBarActions: @Composable RowScope.() -> Unit = {
                IconButton(onClick = { component.onSearchClicked() }) {
                    Icon(MaterialSymbols.Search, contentDescription = "search")
                }
            }

            Scaffold(
                // The rail keeps clear of its side, so the page beside it doesn't leave the room again.
                modifier = if (shouldShowNavRail) {
                    Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                } else {
                    Modifier
                },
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
private fun HomeNavigationRail(component: HomeComponent) {
    val insets = railInsets(tabs = 4)
    WideNavigationRail(
        // Its own side only: a cutout at the other end is the page's to keep clear of.
        windowInsets = insets.windowInsets,
        arrangement = insets.arrangement,
        colors = WideNavigationRailDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        NavigationButtons(component) { isSelected, icon, text, badgeCount, onClick ->
            WideNavigationRailItem(
                selected = isSelected,
                onClick = onClick,
                icon = { NavigationIcon(isSelected, badgeCount, icon) },
                label = { NavigationLabel(text) },
                railExpanded = false,
            )
        }
    }
}


@Composable
fun HazeBottomBar(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    ShortNavigationBar(
        modifier = modifier.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = rememberHazeBlurStyle(
                background = MaterialTheme.colorScheme.surface,
                tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                radius = 25.dp,
            )
        ),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        containerColor = Color.Transparent,
        content = content,
    )
}

@Composable
private fun BottomBarItems(component: HomeComponent) {
    NavigationButtons(component) { isSelected, icon, text, badgeCount, onClick ->
        ShortNavigationBarItem(
            selected = isSelected,
            onClick = onClick,
            icon = { NavigationIcon(isSelected, badgeCount, icon) },
            label = { NavigationLabel(text) },
        )
    }
}

/** A tab's [icon], larger while it is selected, with how many of its things are to come. */
@Composable
private fun NavigationIcon(isSelected: Boolean, badgeCount: Int, icon: @Composable () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1.0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "NavigationIconScale",
    )
    Box(modifier = Modifier.scale(scale)) {
        BadgedBox(
            badge = {
                if (badgeCount > 0) {
                    Badge { Text(if (badgeCount > 99) "99+" else badgeCount.toString()) }
                }
            },
        ) {
            icon()
        }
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
private fun NavigationButtons(
    component: HomeComponent,
    content: @Composable (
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
                imageVector = if (activeChild is HomeComponent.Child.Sessions) MaterialSymbols.CalendarTodayFilled else MaterialSymbols.CalendarToday,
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
                imageVector = if (activeChild is HomeComponent.Child.Speakers) MaterialSymbols.PeopleFilled else MaterialSymbols.People,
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
                imageVector = if (activeChild is HomeComponent.Child.Bookmarks) MaterialSymbols.BookmarksFilled else MaterialSymbols.Bookmarks,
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
                    imageVector = if (isAccountSelected) MaterialSymbols.AccountCircleFilled else MaterialSymbols.AccountCircle,
                    contentDescription = "Account",
                )
            }
        },
        "Account",
        0,
        component::onAccountTabClicked,
    )
}
