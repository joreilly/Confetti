package dev.johnoreilly.confetti

import android.app.AlarmManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.work.SessionAlarmReceiver
import dev.johnoreilly.confetti.work.SessionAlarmManager
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import kotlinx.coroutines.CoroutineScope
import dev.johnoreilly.confetti.testing.AppKoin
import dev.johnoreilly.confetti.testing.FakeServer
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.core.context.loadKoinModules

val SessionNotificationTest by testSuite {
    robolectricTestSuite<SessionNotificationTestContent>(
        "SDK 30",
        testConfig = TestConfig.robolectric {
            sdk = 30
        },
    )
}

internal class SessionNotificationTestContent : RobolectricTestSuiteContent({
    koinFixture { SessionNotificationTestFixture() } asContextForEach {
        test("testScheduleAndCancelAlarm") {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val shadowAlarmManager = shadowOf(alarmManager)

            val sessionAlarmManager = SessionAlarmManager(context)

            val sessionId = "session_123"
            assertNull(shadowAlarmManager.getNextScheduledAlarm())

            val triggerTime = System.currentTimeMillis() + 100000
            sessionAlarmManager.scheduleAlarm(
                conferenceId = "kotlinconf2023",
                sessionId = sessionId,
                sessionTitle = "Kotlin Multiplatform State of Union",
                roomName = "Auditorium 1",
                startsAtTime = "10:00",
                triggerTimeMillis = triggerTime
            )

            val scheduledAlarm = requireNotNull(shadowAlarmManager.nextScheduledAlarm)
            assertEquals(triggerTime, scheduledAlarm.triggerAtTime)

            val pendingIntent = scheduledAlarm.operation
            assertNotNull(pendingIntent)
            val shadowPendingIntent = shadowOf(pendingIntent)
            val savedIntent = shadowPendingIntent.savedIntent
            assertNotNull(savedIntent)
            assertEquals("kotlinconf2023", savedIntent.getStringExtra(SessionAlarmReceiver.EXTRA_CONFERENCE_ID))
            assertEquals(sessionId, savedIntent.getStringExtra(SessionAlarmReceiver.EXTRA_SESSION_ID))
            assertEquals("Kotlin Multiplatform State of Union", savedIntent.getStringExtra(SessionAlarmReceiver.EXTRA_SESSION_TITLE))
            assertEquals("Auditorium 1", savedIntent.getStringExtra(SessionAlarmReceiver.EXTRA_ROOM_NAME))
            assertEquals("10:00", savedIntent.getStringExtra(SessionAlarmReceiver.EXTRA_STARTS_AT_TIME))

            sessionAlarmManager.cancelAlarm("kotlinconf2023", sessionId)

            assertNull(shadowAlarmManager.getNextScheduledAlarm())
        }

        test("testScheduleMultipleAndCancelAllAlarms") {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val shadowAlarmManager = shadowOf(alarmManager)

            val sessionAlarmManager = SessionAlarmManager(context)
            val triggerTime = System.currentTimeMillis() + 100000

            sessionAlarmManager.scheduleAlarm(
                conferenceId = "kotlinconf2023",
                sessionId = "session_1",
                sessionTitle = "Talk 1",
                roomName = "Room A",
                startsAtTime = "10:00",
                triggerTimeMillis = triggerTime
            )
            sessionAlarmManager.scheduleAlarm(
                conferenceId = "droidconberlin2026",
                sessionId = "session_2",
                sessionTitle = "Talk 2",
                roomName = "Room B",
                startsAtTime = "11:00",
                triggerTimeMillis = triggerTime + 1000
            )

            assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

            sessionAlarmManager.cancelAllAlarms()

            assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
        }

        test("testNotificationContentIntentDeepLink") {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val builder = dev.johnoreilly.confetti.notifications.SessionNotificationBuilder(context)

            val notification = builder.createNotification(
                title = "Keynote",
                roomName = "Main Stage",
                startsAtTime = "09:00",
                sessionId = "session_999",
                conferenceId = "droidconberlin2026",
                notificationId = 42
            ).build()

            val contentIntent = notification.contentIntent
            assertNotNull(contentIntent)
            val shadowPendingIntent = shadowOf(contentIntent)
            val intent = shadowPendingIntent.savedIntent
            assertNotNull(intent)
            assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
            assertEquals("https://confetti-app.dev/conference/droidconberlin2026/session/session_999", intent.dataString)
        }

        test("testExtractDeepLinkWithSessionId") {
            val uri = android.net.Uri.parse("https://confetti-app.dev/conference/droidconberlin2026/session/session_999")
            val info = uri.extractDeepLinkInfoOrNull()
            assertNotNull(info)
            assertEquals("droidconberlin2026", info?.conferenceId)
            assertEquals("session_999", info?.sessionId)
        }

        test("testExtractDeepLinkConferenceOnly") {
            val uri = android.net.Uri.parse("https://confetti-app.dev/conference/droidconberlin2026")
            val info = uri.extractDeepLinkInfoOrNull()
            assertNotNull(info)
            assertEquals("droidconberlin2026", info?.conferenceId)
            assertNull(info?.sessionId)
        }

        test("testLiveryPreviewLink") {
            assertEquals(2141, android.net.Uri.parse("https://confetti-app.dev/livery/pr/2141").liveryPreviewPullRequestOrNull())
            assertEquals(7, android.net.Uri.parse("https://confetti-app.dev/livery/pr/7/").liveryPreviewPullRequestOrNull())
            assertNull(android.net.Uri.parse("https://confetti-app.dev/livery/pr/abc").liveryPreviewPullRequestOrNull())
            assertNull(android.net.Uri.parse("https://confetti-app.dev/livery/pr/0").liveryPreviewPullRequestOrNull())
            assertNull(android.net.Uri.parse("https://example.com/livery/pr/12").liveryPreviewPullRequestOrNull())
            assertNull(android.net.Uri.parse("https://confetti-app.dev/conference/droidconberlin2026").liveryPreviewPullRequestOrNull())
            // Not a conference link either: the app opens where it was.
            assertNull(android.net.Uri.parse("https://confetti-app.dev/livery/pr/2141").extractDeepLinkInfoOrNull())
        }
    }
})

private class SessionNotificationTestFixture : AutoCloseable {
    private val server = FakeServer()

    // The real ConfettiApplication starts SessionNotificationSender, which on the app-wide
    // Dispatchers.Default scope cancels every alarm while nobody is signed in. Left running, that
    // races with the alarms these tests schedule. Let startup run, then stop and drain that scope.
    init {
        loadKoinModules(server.module())
        shadowOf(Looper.getMainLooper()).idle()
        val appScope = AppKoin.get<CoroutineScope>()
        runBlocking { appScope.coroutineContext[Job]?.cancelAndJoin() }
    }

    override fun close() = server.close()
}
