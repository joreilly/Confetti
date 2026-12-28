package dev.johnoreilly.confetti.wear.app

import android.content.Intent
import androidx.core.net.toUri
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.wear.navigation.Child
import dev.johnoreilly.confetti.wear.navigation.Config
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDate
import kotlin.test.assertEquals

val NavigationTest by testSuite {
    robolectricTestSuite<NavigationTestContent>("SDK 30", testConfig = wearApp())
}

internal class NavigationTestContent : RobolectricTestSuiteContent({
    testFixture { AppFixture() } asContextForEach {
        test("deeplinks") {
            val activity = rule.activity

            val appComponent = activity.appComponent

            rule.waitUntil {
                appComponent.config !is Config.Loading
            }

            appComponent.handleDeeplink("confetti://confetti/settings".toDeepLink())
            assertEquals(Config.Settings, appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/conferences".toDeepLink())
            assertEquals(Config.Conferences, appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/home/test".toDeepLink())
            assertEquals(Config.Home(null, "test"), appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/sessions/test/2023-01-01".toDeepLink())
            assertEquals(Config.ConferenceSessions(null, "test", date = LocalDate.Formats.ISO.parse("2023-01-01")), appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/session/test/session1".toDeepLink())
            assertEquals(Config.SessionDetails(null, "test", "session1"), appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/speaker/test/speaker1".toDeepLink())
            assertEquals(Config.SpeakerDetails(null, "test", "speaker1"), appComponent.config)

            appComponent.handleDeeplink("confetti://confetti/bookmarks/test".toDeepLink())
            assertEquals(Config.Bookmarks(null, "test"), appComponent.config)
        }

        test("aSessionOnASpeakersPageOpensTheSession") {
            val appComponent = rule.activity.appComponent
            rule.waitUntil { appComponent.config !is Config.Loading }

            appComponent.handleDeeplink("confetti://confetti/speaker/test/speaker1".toDeepLink())
            val speaker = appComponent.stack.value.active.instance as Child.SpeakerDetails
            rule.runOnUiThread { speaker.component.onSessionClicked("session1") }

            assertEquals(Config.SessionDetails(null, "test", "session1"), appComponent.config)
        }
    }
})

private fun String.toDeepLink(): Intent = Intent(Intent.ACTION_VIEW, this.toUri())
