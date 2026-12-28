package dev.johnoreilly.confetti

import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.observable.makeObservable
import com.russhwolf.settings.coroutines.toFlowSettings
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.ui.sessions.toggleTrack
import kotlinx.coroutines.flow.first
import java.util.Properties
import kotlin.test.assertEquals

val TrackSelectionTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    val tracks = listOf("droidCon", "swiftCon", "agentic codingCon")

    test("tracksAreCumulative") {
        val selection = emptySet<String>()
            .toggleTrack("droidCon", tracks)
            .toggleTrack("swiftCon", tracks)
        assertEquals(setOf("droidCon", "swiftCon"), selection)
    }

    test("tappingSelectedTrackRemovesIt") {
        assertEquals(setOf("swiftCon"), setOf("droidCon", "swiftCon").toggleTrack("droidCon", tracks))
    }

    test("selectingEveryTrackCollapsesToAll") {
        assertEquals(emptySet(), setOf("droidCon", "swiftCon").toggleTrack("agentic codingCon", tracks))
    }

    test("selectionPersistedPerConference") {
        val appSettings = AppSettings(PropertiesSettings(Properties()).makeObservable().toFlowSettings())

        appSettings.setSelectedTracks("nextappcon2026", setOf("droidCon", "agentic codingCon"))

        assertEquals(setOf("droidCon", "agentic codingCon"), appSettings.selectedTracksFlow("nextappcon2026").first())
        assertEquals(emptySet(), appSettings.selectedTracksFlow("kotlinconf2026").first())

        appSettings.setSelectedTracks("nextappcon2026", emptySet())
        assertEquals(emptySet(), appSettings.selectedTracksFlow("nextappcon2026").first())
    }
}
