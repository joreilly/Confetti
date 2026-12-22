package dev.johnoreilly.confetti

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.widgets.launcher.WidgetSlot
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class NextSessionProviderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var next: NextSession = NextSession.Nothing(NextSession.SIGNED_OUT)

    private class Provider : NextSessionProvider() {
        suspend fun render(context: Context) = plan(context, WidgetSlot(7, 250, 120, capabilities(context)))
        fun tap(context: Context) = tapIntent(context, 7, 1, "open")
        fun snapshotTap(context: Context) = snapshotTapIntent(context, 7, 1, "open", null, 0)
        fun description(context: Context, result: PlanResult.Ready) =
            snapshotDescription(context, WidgetSlot(7, 250, 120, capabilities(context)), result.plan)
    }

    @Before fun start() {
        startKoin {
            modules(module {
                single { FirebaseSduiArms(forced = SduiExperiment.LIVERY) }
                single<NextSessionSource> { NextSessionSource { next } }
                single<LiveryStyling> { confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false) }
            })
        }
    }

    @After fun stop() = stopKoin()

    @Test fun eachSeriesOpensItsDisplayedSession() = runBlocking {
        val provider = Provider()
        for ((conference, series) in listOf(
            "fosdem2025" to "confetti", "droidconlondon2025" to "droidcon", "kotlinconf2026" to "kotlinconf",
        )) {
            next = NextSession.Session(conference, sessionDetails, LocalDateTime.parse("2023-04-13T14:10"))
            val result = provider.render(context)
            assertTrue("$conference: $result", result is PlanResult.Ready)
            assertEquals("$series-session", (result as PlanResult.Ready).plan.template.design?.id)
            assertEquals((next as NextSession.Session).launcherDescription(), provider.description(context, result))
            val intent = shadowOf(provider.tap(context)).savedIntent
            assertEquals(MainActivity::class.java.name, intent.component?.className)
            assertEquals("https://confetti-app.dev/conference/$conference/session/${sessionDetails.id}", intent.dataString)
        }
    }

    @Test
    @Config(sdk = [35])
    fun snapshotDescribesAndOpensTheDisplayedSession() = runBlocking {
        next = NextSession.Session("fosdem2025", sessionDetails, LocalDateTime.parse("2023-04-13T14:10"))
        val provider = Provider()
        val result = provider.render(context) as PlanResult.Ready
        assertTrue(provider.description(context, result).orEmpty().contains(sessionDetails.title))
        val intent = shadowOf(provider.snapshotTap(context)).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals("https://confetti-app.dev/conference/fosdem2025/session/${sessionDetails.id}", intent.dataString)
    }

    @Test fun missingBookmarksSkipPlanning() = runBlocking {
        val provider = Provider()
        for (reason in listOf(NextSession.NO_CONFERENCE, NextSession.SIGNED_OUT, NextSession.NOTHING_AHEAD)) {
            next = NextSession.Nothing(reason)
            assertEquals(reason, (provider.render(context) as PlanResult.Fallback).reason)
        }
    }
}
