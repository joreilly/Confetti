package dev.johnoreilly.confetti.ui.sessions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.johnoreilly.confetti.decompose.SessionsComponent
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** The schedule's day, across the list of a narrow window and the grid of a wide one. */
class ScheduleDayTest {
    @Test
    fun theChosenDayStaysWhenAndroidRestartsTheScreenToTurnIt() = schedule(now = "2023-04-01T09:00") {
        tapDay(1)
        assertEquals(setOf("list day 2"), shown())
        restart(Landscape)
        assertEquals(emptySet(), shown())
        load()
        assertEquals(setOf("grid day 2"), shown())
        restart(Portrait)
        load()
        assertEquals(setOf("list day 2"), shown())
    }

    @Test
    fun theChosenDayStaysWhenTheWindowChangesSize() = schedule(now = "2023-04-01T09:00") {
        assertEquals(setOf("list day 1"), shown())
        tapDay(1)
        assertEquals(setOf("list day 2"), shown())
        window = Landscape
        assertEquals(setOf("grid day 2"), shown())
        tapDay(0)
        assertEquals(setOf("grid day 1"), shown())
        window = Portrait
        assertEquals(setOf("list day 1"), shown())
    }

    @Test
    fun theListStartsOnToday() = schedule(now = "2023-04-14T09:00") {
        assertEquals(setOf("list day 2"), shown())
    }

    @Test
    fun theGridStartsOnToday() = schedule(now = "2023-04-14T09:00", window = Landscape) {
        assertEquals(setOf("grid day 2"), shown())
    }

    @Test
    fun theScheduleStartsOnTodayOnceLoaded() = schedule(now = "2023-04-14T09:00", loaded = false) {
        assertEquals(emptySet(), shown())
        load()
        assertEquals(setOf("list day 2"), shown())
    }

    private fun schedule(
        now: String,
        window: WindowSizeClass = Portrait,
        loaded: Boolean = true,
        test: ScheduleScreen.() -> Unit,
    ) {
        val screen = ScheduleScreen(twoDays(LocalDateTime.parse(now)), window, loaded)
        try {
            screen.test()
        } finally {
            screen.close()
        }
    }

    /** The schedule screen in a square scene, big enough for either layout: [window] alone picks one. */
    private class ScheduleScreen(
        private val state: SessionsUiState.Success,
        window: WindowSizeClass,
        loaded: Boolean,
    ) {
        var window by mutableStateOf(window)
        private val component = Component(if (loaded) state else SessionsUiState.Loading)
        private val cards = mutableSetOf<String>()
        private var frame = 0L

        private var saved = SaveableStateRegistry(null) { true }
        private var scene = scene()

        private fun scene() = ImageComposeScene(width = Size, height = Size, density = Density(1f)) {
            CompositionLocalProvider(LocalSaveableStateRegistry provides saved) {
                ComponentsPreview(Cards(cards)) {
                    SessionsUI(component, this@ScheduleScreen.window, snackbarHostState = SnackbarHostState())
                }
            }
        }

        /** A new activity for [window], with the state the old one saved and the schedule loading again. */
        fun restart(window: WindowSizeClass) {
            val state = saved.performSave()
            close()
            saved = SaveableStateRegistry(state) { true }
            component.uiState.value = SessionsUiState.Loading
            this.window = window
            scene = scene()
        }

        fun load() {
            component.uiState.value = state
        }

        /** Taps a day's tab: each is half the width, right under the 64dp top bar. */
        fun tapDay(day: Int) {
            shown()
            val tab = Offset(Size * (day + 0.5f) / 2, 64f + 24f)
            scene.sendPointerEvent(PointerEventType.Press, tab)
            scene.sendPointerEvent(PointerEventType.Release, tab)
        }

        /** The sessions on screen after a second and a half: animations and scrolls have ended. */
        fun shown(): Set<String> {
            repeat(100) { scene.render(frame++ * 16_000_000L).close() }
            return cards.toSet()
        }

        fun close() = scene.close()
    }

    /** Cards that say which session shows, and in which layout. */
    private class Cards(private val shown: MutableSet<String>) : NativeComponents() {
        @Composable
        override fun SessionCard(card: SessionCardModel) = Card("list ${card.session.title}", Modifier.fillMaxWidth().height(80.dp))

        @Composable
        override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = Card("grid ${card.session.title}", modifier)

        @Composable
        private fun Card(name: String, modifier: Modifier) {
            DisposableEffect(name) {
                shown += name
                onDispose { shown -= name }
            }
            Box(modifier)
        }
    }

    private class Component(state: SessionsUiState) : SessionsComponent {
        override val isLoggedIn = false
        override val addErrorChannel = Channel<Int>()
        override val removeErrorChannel = Channel<Int>()
        override val uiState = MutableStateFlow(state)
        override fun addBookmark(sessionId: String) = Unit
        override fun removeBookmark(sessionId: String) = Unit
        override fun refresh() = Unit
        override fun onSearch(searchString: String) = Unit
        override fun onTrackSelectionChanged(tracks: Set<String>) = Unit
        override fun onSessionClicked(id: String) = Unit
        override fun onSessionSelectionChanged(id: String?) = Unit
        override fun onSignInClicked() = Unit
    }

    private companion object {
        const val Size = 1000
        val Portrait = WindowSizeClass(411, 891)
        val Landscape = WindowSizeClass(891, 411)

        fun twoDays(now: LocalDateTime) = sessionsSuccessState.copy(
            now = now,
            confDates = listOf(LocalDate.parse("2023-04-13"), LocalDate.parse("2023-04-14")),
            formattedConfDates = listOf("Thu 13 Apr", "Fri 14 Apr"),
            sessionsByStartTimeList = listOf(1, 2).map { day ->
                val date = LocalDate(2023, 4, 12 + day)
                mapOf(
                    "14:00" to listOf(
                        sessionDetails.copy(
                            id = "day$day",
                            title = "day $day",
                            startsAt = LocalDateTime.parse("${date}T14:00"),
                            endsAt = LocalDateTime.parse("${date}T14:45"),
                        ),
                    ),
                )
            },
            tracks = emptyList(),
        )
    }
}
