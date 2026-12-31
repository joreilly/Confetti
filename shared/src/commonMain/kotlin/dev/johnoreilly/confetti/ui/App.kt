package dev.johnoreilly.confetti.ui

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import coil3.compose.AsyncImage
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
import androidx.window.core.layout.WindowSizeClass
import dev.johnoreilly.confetti.decompose.AppScreen
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.decompose.ConferenceNavigation
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.ConferencesComponent
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.HomeTab
import dev.johnoreilly.confetti.decompose.SettingsComponent
import dev.johnoreilly.confetti.di.ViewModels
import dev.johnoreilly.confetti.ui.account.AccountUI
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
import org.jetbrains.compose.resources.stringResource

/** The whole app. [onSignIn] and [onSignOut] show and undo the platform's own sign-in. */
@Composable
context(components: ConferenceComponents)
fun App(
    viewModel: AppViewModel,
    viewModels: ViewModels,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    val currentOnSignIn by rememberUpdatedState(onSignIn)
    val currentOnSignOut by rememberUpdatedState(onSignOut)
    LaunchedEffect(viewModel) {
        viewModel.authRequests.collect { request ->
            when (request) {
                AppViewModel.AuthRequest.SignIn -> currentOnSignIn()
                AppViewModel.AuthRequest.SignOut -> currentOnSignOut()
            }
        }
    }

    // The app's own, not the settings page's, so the page opens with the settings already read.
    val settings = viewModel { viewModels.settings() }
    val navigation = viewModel.navigation
    // Expressive motion and shapes, in the colours of the theme around the app or of a conference.
    MaterialExpressiveTheme(MaterialTheme.colorScheme, MotionScheme.expressive()) {
        AppNavDisplay(
            backStack = navigation.stack,
            onBack = navigation::back,
        ) { screen ->
            when (screen) {
                AppScreen.Loading -> LoadingView()

                AppScreen.Onboarding -> OnboardingUI(
                    viewModel {
                        viewModels.onboarding.create(
                            onSignInRequested = viewModel::signIn,
                            onFinished = viewModel::onOnboardingFinished,
                        )
                    }
                )

                is AppScreen.Conferences -> {
                    val conferences = viewModel {
                        viewModels.conferences.create(
                            onBack = if (screen.isSwitching) navigation::back else null,
                            onConferenceSelected = viewModel::onConferenceSelected,
                        )
                    }
                    PrepareConferences(conferences)
                    ConferenceListView(conferences)
                }

                is AppScreen.Conference -> {
                    // Remembered: while another conference replaces this one, it stays as it was.
                    val pages = remember { navigation.conference } ?: return@AppNavDisplay
                    ConferenceView(screen, pages, viewModel, viewModels, settings)
                }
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
    val state by component.uiState.collectAsStateWithLifecycle()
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
context(components: ConferenceComponents)
private fun ConferenceView(
    screen: AppScreen.Conference,
    navigation: ConferenceNavigation,
    app: AppViewModel,
    viewModels: ViewModels,
    settings: SettingsComponent,
) {
    val conference = screen.conference
    // Until something is opened from it, a list has the window to itself.
    val hasDetail = navigation.pages.last().isDetail
    val listDetail = rememberListDetailStrategy(hasDetail)
    val showsTwoPanes = hasDetail && hasRoomForTwoPanes()
    val windowSizeClass = currentWindowSizeClass().let { if (showsTwoPanes) it.listPane() else it }

    val grownPages = remember { GrownPages() }

    components.ConferenceTheme(conference, screen.conferenceThemeColor) {
        SharedTransitionLayout {
            AppNavDisplay(
                backStack = navigation.pages,
                onBack = navigation::back,
                // Between the panes too.
                modifier = Modifier.background(MaterialTheme.colorScheme.background),
                sceneStrategies = listOfNotNull(listDetail),
                metadata = { it.paneMetadata() + it.transitionMetadata(grownPages, navigation.pages) },
            ) { page ->
                val openSession: (String) -> Unit = { navigation.open(ConferencePage.Session(it), from = page) }
                val openSpeaker: (String) -> Unit = { navigation.open(ConferencePage.Speaker(it), from = page) }
                val openVenue: () -> Unit = { navigation.open(ConferencePage.Venue, from = page) }

                val openDetail = navigation.openedFrom(page).takeIf { showsTwoPanes && !page.isDetail }
                // Side by side both are there at once, and neither turns into the other.
                val visibility = LocalNavAnimatedContentScope.current
                val transition = remember(visibility, page) {
                    PageTransition(this@SharedTransitionLayout, visibility, onGrown = { grownPages.onGrown(page, navigation.pages) })
                }.takeIf { listDetail == null && !screensSlide }
                CompositionLocalProvider(
                    LocalOpenDetail provides openDetail,
                    LocalPageTransition provides transition,
                ) {
                    when (page) {
                        is ConferencePage.Home -> HomeView(page, conference, navigation, app, viewModels, windowSizeClass)

                        is ConferencePage.Session -> SessionDetailsUI(
                            modifier = Modifier.grownFromItem(page),
                            component = viewModel {
                                viewModels.sessionDetails.create(
                                    conference = conference,
                                    sessionId = page.id,
                                    user = app.user,
                                    onFinished = navigation::back,
                                    onSignIn = app::signIn,
                                    onSpeakerSelected = openSpeaker,
                                    onVenueSelected = openVenue,
                                )
                            }
                        )

                        is ConferencePage.Speaker -> SpeakerDetailsUI(
                            modifier = Modifier.grownFromItem(page),
                            component = viewModel {
                                viewModels.speakerDetails.create(
                                    conference = conference,
                                    speakerId = page.id,
                                    user = app.user,
                                    onSessionSelected = openSession,
                                    onSignIn = app::signIn,
                                    onFinished = navigation::back,
                                )
                            }
                        )

                        ConferencePage.Settings -> SettingsUI(settings, navigation::back)

                        ConferencePage.Assistant -> ConferenceAgentView(
                            component = viewModel {
                                viewModels.conferenceAgent.create(
                                    conference = conference,
                                    user = app.user,
                                    savedStateHandle = createSavedStateHandle(),
                                    onSessionSelected = openSession,
                                    onSpeakerSelected = openSpeaker,
                                )
                            },
                            onCloseClick = navigation::back,
                        )

                        ConferencePage.Venue -> VenueUI(
                            component = viewModel { viewModels.venue.create(conference) },
                            windowSizeClass = windowSizeClass,
                            topBarNavigationIcon = {
                                IconButton(onClick = navigation::back) {
                                    Icon(MaterialSymbols.ArrowBack, contentDescription = "Back")
                                }
                            }
                        )

                        ConferencePage.Search -> SearchUI(
                            component = viewModel {
                                viewModels.search.create(
                                    conference = conference,
                                    user = app.user,
                                    onSessionSelected = openSession,
                                    onSpeakerSelected = openSpeaker,
                                    onSignIn = app::signIn,
                                )
                            },
                            windowSizeClass = windowSizeClass,
                            onBackClick = navigation::back,
                        )
                    }
                }
            }
        }
    }
}


@Composable
context(components: ConferenceComponents)
private fun HomeView(
    page: ConferencePage.Home,
    conference: String,
    navigation: ConferenceNavigation,
    app: AppViewModel,
    viewModels: ViewModels,
    /** Of the pane this is in, which is not the whole window while something is open beside it. */
    windowSizeClass: WindowSizeClass,
) {
    val component = viewModel {
        viewModels.home.create(
            conference = conference,
            user = app.user,
            onShowAgent = { navigation.open(ConferencePage.Assistant, from = page) },
            onShowSearch = { navigation.open(ConferencePage.Search, from = page) },
        )
    }
    val openSession: (String) -> Unit = { navigation.open(ConferencePage.Session(it), from = page) }
    val openSpeaker: (String) -> Unit = { navigation.open(ConferencePage.Speaker(it), from = page) }
    HomeFrame(component, navigation) { topBarNavigationIcon, topBarActions, snackbarHostState ->
        AppNavDisplay(
            backStack = navigation.tabs,
            // What is open beside this goes first.
            onBack = { if (navigation.pages.size > 1) navigation.back() else navigation.tabBack() },
            animated = false,
        ) { tab ->
            when (tab) {
                HomeTab.Sessions ->
                    SessionsUI(
                        component = viewModel {
                            viewModels.sessions.create(
                                conference = conference,
                                user = app.user,
                                onSessionSelected = openSession,
                                onSignIn = app::signIn,
                                persistTrackSelection = true,
                                onSpeakerSelected = openSpeaker,
                            )
                        },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = topBarNavigationIcon,
                        topBarActions = topBarActions,
                        snackbarHostState = snackbarHostState
                    )

                HomeTab.Speakers ->
                    SpeakersUI(
                        component = viewModel {
                            viewModels.speakers.create(conference = conference, onSpeakerSelected = openSpeaker)
                        },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = topBarNavigationIcon,
                        topBarActions = topBarActions,
                    )

                HomeTab.Bookmarks ->
                    BookmarksUI(
                        component = viewModel {
                            viewModels.bookmarks.create(
                                conference = conference,
                                user = app.user,
                                onSessionSelected = openSession,
                                onSignIn = app::signIn,
                                onSpeakerSelected = openSpeaker,
                            )
                        },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = topBarNavigationIcon,
                        topBarActions = topBarActions,
                    )

                HomeTab.Account ->
                    AccountUI(
                        component = viewModel {
                            viewModels.account.create(
                                conference = conference,
                                user = app.user,
                                onVenueSelected = { navigation.open(ConferencePage.Venue, from = page) },
                                onSwitchConference = app.navigation::showConferences,
                                onShowSettings = { navigation.open(ConferencePage.Settings, from = page) },
                                onSignIn = app::signIn,
                                onSignOut = app::signOut,
                            )
                        },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = topBarNavigationIcon,
                        topBarActions = topBarActions,
                    )
            }
        }
    }
}

/** The home page's navigation, a rail or a bottom bar for the window's width, around a tab's [content]. */
@Composable
fun HomeFrame(
    component: HomeComponent,
    navigation: ConferenceNavigation,
    content: @Composable (
        topBarNavigationIcon: @Composable () -> Unit,
        topBarActions: @Composable RowScope.() -> Unit,
        snackbarHostState: SnackbarHostState,
    ) -> Unit,
) {
    val shouldShowNavRail = !currentWindowSizeClass().isCompact
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = remember { HazeState() }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        // The rail and the insets around it are clear: without this they show the window's own colour,
        // not the conference's.
        Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (shouldShowNavRail) {
                HomeNavigationRail(component, navigation)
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
                bottomBar = {
                    if (!shouldShowNavRail) {
                        HazeBottomBar(hazeState = hazeState) {
                            BottomBarItems(component, navigation)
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

                        content(topBarNavigationIcon, topBarActions, snackbarHostState)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeNavigationRail(component: HomeComponent, navigation: ConferenceNavigation) {
    WideNavigationRail(
        modifier = Modifier.safeDrawingPadding(),
        colors = WideNavigationRailDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        NavigationButtons(component, navigation) { isSelected, icon, text, badgeCount, onClick ->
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
private fun BottomBarItems(component: HomeComponent, navigation: ConferenceNavigation) {
    NavigationButtons(component, navigation) { isSelected, icon, text, badgeCount, onClick ->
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
    navigation: ConferenceNavigation,
    content: @Composable (
        isSelected: Boolean,
        icon: @Composable () -> Unit,
        text: String,
        badgeCount: Int,
        onClick: () -> Unit,
    ) -> Unit,
) {
    val tab = navigation.tab
    val upcomingBookmarksCount by component.upcomingBookmarksCount.collectAsStateWithLifecycle(initialValue = 0)

    content(
        tab == HomeTab.Sessions,
        {
            Icon(
                imageVector = if (tab == HomeTab.Sessions) MaterialSymbols.CalendarTodayFilled else MaterialSymbols.CalendarToday,
                contentDescription = stringResource(Res.string.schedule),
            )
        },
        stringResource(Res.string.schedule),
        0,
        { navigation.show(ConferencePage.Home(HomeTab.Sessions)) },
    )

    content(
        tab == HomeTab.Speakers,
        {
            Icon(
                imageVector = if (tab == HomeTab.Speakers) MaterialSymbols.PeopleFilled else MaterialSymbols.People,
                contentDescription = stringResource(Res.string.speakers),
            )
        },
        stringResource(Res.string.speakers),
        0,
        { navigation.show(ConferencePage.Home(HomeTab.Speakers)) },
    )

    content(
        tab == HomeTab.Bookmarks,
        {
            Icon(
                imageVector = if (tab == HomeTab.Bookmarks) MaterialSymbols.BookmarksFilled else MaterialSymbols.Bookmarks,
                contentDescription = stringResource(Res.string.bookmarks),
            )
        },
        stringResource(Res.string.bookmarks),
        upcomingBookmarksCount,
        { navigation.show(ConferencePage.Home(HomeTab.Bookmarks)) },
    )

    val isAccountSelected = tab == HomeTab.Account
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
        { navigation.show(ConferencePage.Home(HomeTab.Account)) },
    )
}
