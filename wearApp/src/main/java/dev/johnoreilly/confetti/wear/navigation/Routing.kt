package dev.johnoreilly.confetti.wear.navigation

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.push
import kotlinx.coroutines.launch


fun DefaultWearAppComponent.buildChild(config: Config, componentContext: ComponentContext): Child =
    when (config) {
        is Config.Loading -> Child.Loading

        is Config.Conferences ->
            Child.Conferences(
                conferencesFactory.create(
                    componentContext = componentContext,
                    onConferenceSelected = { conference ->
                        coroutineScope.launch {
                            repository.setConference(conference = conference.id, conferenceThemeColor = conference.themeColor)
                            // The phone owns the choice: ask it to switch too, so both devices agree.
                            phoneRequests.setConference(conference.id, conference.themeColor)
                        }
                        showConference(conference = conference.id)
                    },
                )
            )

        is Config.ConferenceSessions ->
            Child.ConferenceSessions(
                conferenceSessionsFactory.create(
                    componentContext = componentContext,
                    conference = config.conference,
                    date = config.date,
                    user = user,
                    onSessionSelected = {
                        navigation.push(Config.SessionDetails(user?.uid, config.conference, it))
                    }
                )
            )

        is Config.SessionDetails ->
            Child.SessionDetails(
                sessionDetailsFactory.create(
                    componentContext = componentContext,
                    conference = config.conference,
                    sessionId = config.session,
                    onSpeakerSelected = {
                        navigation.push(Config.SpeakerDetails(user?.uid, config.conference, it))
                    },
                    user = user
                )
            )

        is Config.SpeakerDetails ->
            Child.SpeakerDetails(
                speakerDetailsFactory.create(
                    componentContext = componentContext,
                    conference = config.conference,
                    speakerId = config.speaker,
                    onSessionSelected = {
                        navigation.push(Config.SessionDetails(user?.uid, config.conference, it))
                    },
                )
            )

        is Config.Settings -> Child.Settings(
            settingsFactory.create(
                componentContext,
                // Pushed, not replaceAll: Back from the picker returns to Settings
                // instead of leaving the app with no way to cancel the switch.
                onNavigateToConferences = { navigation.push(Config.Conferences) },
                onSignOut = this.onSignOut,
                onSignIn = this.onSignIn,
            )
        )

        is Config.Home -> Child.Home(
            homeFactory.create(
                componentContext,
                config.conference,
                user,
                onSessionSelected = {
                    navigation.push(Config.SessionDetails(config.uid, config.conference, it))
                },
                onDaySelected = {
                    navigation.push(Config.ConferenceSessions(config.uid, config.conference, it))
                },
                onSettingsSelected = {
                    navigation.push(Config.Settings)
                },
                onBookmarksToggled = {
                    navigation.push(Config.Bookmarks(config.uid, config.conference))
                }
            )
        )

        is Config.Bookmarks -> Child.Bookmarks(
            bookmarksFactory.create(
                componentContext,
                config.conference,
                user,
                onSessionSelected = {
                    navigation.push(Config.SessionDetails(user?.uid, config.conference, it))
                }
            )
        )
    }