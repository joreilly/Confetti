package dev.johnoreilly.confetti

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.sdui.LauncherWidgetGraph
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcTextData
import ee.schimke.composeai.rcplayer.protocol.RcTextLayout
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.InstantiateResult
import ee.schimke.livery.instantiate.TemplateInstantiator
import ee.schimke.livery.widgets.launcher.WidgetSlot
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf

val NextSessionProviderTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<NextSessionProviderTestContent>(
        "SDK 36",
        testConfig = TestConfig.robolectric {
            sdk = 36
            application = LauncherWidgetTestApp::class
        },
    )
    robolectricTestSuite<NextSessionProviderSnapshotTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = LauncherWidgetTestApp::class
        },
    )
}

internal class NextSessionProviderTestContent : RobolectricTestSuiteContent({
    testFixture { NextSessionProviderTestFixture() } asContextForEach {
        testSuite("eachSeriesOpensItsDisplayedSession") {
            for ((conference, series) in listOf(
                "fosdem2025" to "confetti", "droidconlondon2025" to "droidcon", "kotlinconf2026" to "kotlinconf",
            )) {
                test(series) {
                    val provider = Provider()
                    next = NextSession.Session(conference, sessionDetails, LocalDateTime.parse("2023-04-13T14:10"))
                    val result = provider.render(context)
                    assertTrue(result is PlanResult.Ready, "$conference: $result")
                    assertEquals("$series-session", (result as PlanResult.Ready).plan.template.design?.id)
                    assertEquals((next as NextSession.Session).launcherDescription(), provider.description(context, result))
                    val intent = shadowOf(provider.tap(context)).savedIntent
                    assertEquals(MainActivity::class.java.name, intent.component?.className)
                    assertEquals("https://confetti-app.dev/conference/$conference/session/${sessionDetails.id}", intent.dataString)
                }
            }
        }

        testSuite("launcherStatusMatchesTheSessionOnEverySeries") {
            for (conference in listOf("fosdem2025", "droidconlondon2025", "kotlinconf2026")) {
                for ((time, status) in listOf("13:59" to "Next", "14:00" to "Now")) {
                    test("$conference at $time") {
                        val provider = Provider()
                        val instantiator = TemplateInstantiator { _, _, _ -> null }
                        next = NextSession.Session(conference, sessionDetails, LocalDateTime.parse("2023-04-13T$time"))
                        val result = provider.render(context) as PlanResult.Ready
                        val description = provider.description(context, result).orEmpty()
                        assertTrue(description.startsWith("$status, "))
                        assertTrue(description.contains(sessionDetails.title))
                        val plan = result.plan
                        val widget = instantiator.instantiate(
                            plan.template.bytes, plan.bindings, 250, 120, maxBytes = 50_000, numericActions = true,
                        ) as InstantiateResult.Ok
                        val operations = RcDocumentCodec.decode(widget.bytes.toByteArray()).operations
                        val texts = operations.filterIsInstance<RcTextData>().associate { it.id to it.text }
                        val labels = operations.filterIsInstance<RcTextLayout>().map { texts[it.textId] }
                        assertEquals(listOf(status), labels.filter { it == "Now" || it == "Next" }, "$conference at $time")
                    }
                }
            }
        }

        testSuite("missingBookmarksSkipPlanning") {
            for (reason in listOf(NextSession.NO_CONFERENCE, NextSession.SIGNED_OUT, NextSession.NOTHING_AHEAD)) {
                test(reason) {
                    val provider = Provider()
                    next = NextSession.Nothing(reason)
                    assertEquals(reason, (provider.render(context) as PlanResult.Fallback).reason)
                }
            }
        }
    }
})

internal class NextSessionProviderSnapshotTestContent : RobolectricTestSuiteContent({
    testFixture { NextSessionProviderTestFixture() } asContextForEach {
        test("snapshotDescribesAndOpensTheDisplayedSession") {
            next = NextSession.Session("fosdem2025", sessionDetails, LocalDateTime.parse("2023-04-13T14:10"))
            val provider = Provider()
            val result = provider.render(context) as PlanResult.Ready
            assertTrue(provider.description(context, result).orEmpty().contains(sessionDetails.title))
            val intent = shadowOf(provider.snapshotTap(context)).savedIntent
            assertEquals(MainActivity::class.java.name, intent.component?.className)
            assertEquals("https://confetti-app.dev/conference/fosdem2025/session/${sessionDetails.id}", intent.dataString)
        }
    }
})

/** An application with only what these tests need of the graph. */
class LauncherWidgetTestApp : Application(), LauncherWidgetGraph.Owner {
    override lateinit var graph: LauncherWidgetGraph
}

private class NextSessionProviderTestFixture {
    val context: LauncherWidgetTestApp = ApplicationProvider.getApplicationContext()
    var next: NextSession = NextSession.Nothing(NextSession.SIGNED_OUT)

    init {
        context.graph = object : LauncherWidgetGraph {
            override val sduiArms = FirebaseSduiArms(forced = SduiExperiment.LIVERY)
            override val nextSession = NextSessionSource { next }
            override val liveryStyling = confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false)
        }
    }
}

private class Provider : NextSessionProvider() {
    suspend fun render(context: Context) = plan(context, WidgetSlot(7, 250, 120, capabilities(context)))
    fun tap(context: Context) = tapIntent(context, 7, 1, "open")
    fun snapshotTap(context: Context) = snapshotTapIntent(context, 7, 1, "open", null, 0)
    fun description(context: Context, result: PlanResult.Ready) =
        snapshotDescription(context, WidgetSlot(7, 250, 120, capabilities(context)), result.plan)
}
