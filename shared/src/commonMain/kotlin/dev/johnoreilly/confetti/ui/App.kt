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
import coil3.compose.AsyncImage
import kotlin.coroutines.cancellation.CancellationException
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.agent_assistant
import confetti.shared.generated.resources.bookmarks
import confetti.shared.generated.resources.schedule
import confetti.shared.generated.resources.speakers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.johnoreilly.confetti.decompose.AccountViewModel
import androidx.window.core.layout.WindowSizeClass
import dev.johnoreilly.confetti.decompose.AppScreen
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.decompose.BookmarksViewModel
import dev.johnoreilly.confetti.decompose.ConferenceAgentViewModel
import dev.johnoreilly.confetti.decompose.ConferenceNavigation
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.ConferencesComponent
import dev.johnoreilly.confetti.decompose.ConferencesViewModel
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.HomeTab
import dev.johnoreilly.confetti.decompose.HomeViewModel
import dev.johnoreilly.confetti.decompose.OnboardingViewModel
import dev.johnoreilly.confetti.decompose.SearchViewModel
import dev.johnoreilly.confetti.decompose.SessionDetailsViewModel
import dev.johnoreilly.confetti.decompose.SessionsViewModel
import dev.johnoreilly.confetti.decompose.SettingsComponent
import dev.johnoreilly.confetti.decompose.SettingsViewModel
import dev.johnoreilly.confetti.decompose.SpeakerDetailsViewModel
import dev.johnoreilly.confetti.decompose.SpeakersViewModel
import dev.johnoreilly.confetti.decompose.VenueViewModel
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
    val settings = viewModel { SettingsViewModel() }
    val navigation = viewModel.navigation
    AppNavDisplay(
        backStack = navigation.stack,
        onBack = navigation::back,
    ) { screen ->
        when (screen) {
            AppScreen.Loading -> LoadingView()

            AppScreen.Onboarding -> OnboardingUI(
                viewModel {
                    OnboardingViewModel(
                        onSignInRequested = viewModel::signIn,
                        onFinished = viewModel::onOnboardingFinished,
                    )
                }
            )

            is AppScreen.Conferences -> {
                val conferences = viewModel {
                    ConferencesViewModel(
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
                ConferenceView(screen, pages, viewModel, settings)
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

@Composable
context(components: ConferenceComponents)
private fun ConferenceView(
    screen: AppScreen.Conference,
    navigation: ConferenceNavigation,
    app: AppViewModel,
    settings: SettingsComponent,
) {
    val conference = screen.conference
    // Until something is opened from it, a list has the window to itself.
    val hasDetail = navigation.pages.last().isDetail
    val listDetail = rememberListDetailStrategy(hasDetail)
    val showsTwoPanes = hasDetail && hasRoomForTwoPanes()
    val windowSizeClass = currentWindowSizeClass().let { if (showsTwoPanes) it.listPane() else it }

    components.ConferenceTheme(conference, screen.conferenceThemeColor) {
        AppNavDisplay(
            backStack = navigation.pages,
            onBack = navigation::back,
            // Between the panes too.
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            sceneStrategies = listOfNotNull(listDetail),
            metadata = ConferencePage::paneMetadata,
        ) { page ->
            val openSession: (String) -> Unit = { navigation.open(ConferencePage.Session(it), from = page) }
            val openSpeaker: (String) -> Unit = { navigation.open(ConferencePage.Speaker(it), from = page) }
            val openVenue: () -> Unit = { navigation.open(ConferencePage.Venue, from = page) }

            val openDetail = navigation.openedFrom(page).takeIf { showsTwoPanes && !page.isDetail }
            CompositionLocalProvider(LocalOpenDetail provides openDetail) {
                when (page) {
                    is ConferencePage.Home -> HomeView(page, conference, navigation, app, windowSizeClass)

                    is ConferencePage.Session -> SessionDetailsUI(
                        viewModel {
                            SessionDetailsViewModel(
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
                        viewModel {
                            SpeakerDetailsViewModel(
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
                            ConferenceAgentViewModel(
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
                        component = viewModel { VenueViewModel(conference) },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = {
                            IconButton(onClick = navigation::back) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    )

                    ConferencePage.Search -> SearchUI(
                        component = viewModel {
                            SearchViewModel(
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


@Composable
context(components: ConferenceComponents)
private fun HomeView(
    page: ConferencePage.Home,
    conference: String,
    navigation: ConferenceNavigation,
    app: AppViewModel,
    /** Of the pane this is in, which is not the whole window while something is open beside it. */
    windowSizeClass: WindowSizeClass,
) {
    val component = viewModel {
        HomeViewModel(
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
                            SessionsViewModel(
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
                            SpeakersViewModel(conference = conference, onSpeakerSelected = openSpeaker)
                        },
                        windowSizeClass = windowSizeClass,
                        topBarNavigationIcon = topBarNavigationIcon,
                        topBarActions = topBarActions,
                    )

                HomeTab.Bookmarks ->
                    BookmarksUI(
                        component = viewModel {
                            BookmarksViewModel(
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
                            AccountViewModel(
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
                NavigationRail(component, navigation)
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
private fun NavigationRail(component: HomeComponent, navigation: ConferenceNavigation) {
    NavigationRail(
        modifier = Modifier.safeDrawingPadding(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        NavigationButtons(component, navigation) { isSelected, icon, text, badgeCount, onClick ->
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
private fun RowScope.BottomBarItems(component: HomeComponent, navigation: ConferenceNavigation) {
    NavigationButtons(component, navigation) { isSelected, icon, text, badgeCount, onClick ->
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
    navigation: ConferenceNavigation,
    content: @Composable T.(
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
                imageVector = if (tab == HomeTab.Sessions) Icons.Filled.CalendarToday else Icons.Outlined.CalendarToday,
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
                imageVector = if (tab == HomeTab.Speakers) Icons.Filled.People else Icons.Outlined.People,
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
                imageVector = if (tab == HomeTab.Bookmarks) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks,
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
                    imageVector = if (isAccountSelected) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle,
                    contentDescription = "Account",
                )
            }
        },
        "Account",
        0,
        { navigation.show(ConferencePage.Home(HomeTab.Account)) },
    )
}
