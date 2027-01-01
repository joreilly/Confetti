package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RemoteComposeBuffer
import androidx.compose.remote.creation.compose.capture.toCoreProfile
import androidx.glance.wear.GlanceWearProfiles
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WearWidgetRawContent
import androidx.glance.wear.core.WidgetInstanceId
import androidx.glance.wear.tooling.preview.RectangularAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleAllWidgetPreviewParams
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.sdui.NextSessionWidgetGraph
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget
import ee.schimke.composeai.rcplayer.protocol.RcAccessibilitySemantics
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcImageLayout
import ee.schimke.composeai.rcplayer.protocol.RcTextData
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import ee.schimke.composeai.rcwidget.RcWearHost
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import ee.schimke.livery.widgets.wear.R as LiveryR
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf

/**
 * The next-session widget over the bundled catalogs: each series' session design in the watch's
 * container (small and large), written into a Glance Wear document; a line of text when there is
 * nothing to show; and a tap that opens the session it drew. Its graph holds only what the widget
 * asks for.
 */
val NextSessionWidgetTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<NextSessionWidgetTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = NextSessionWidgetTestApp::class
        },
    )
}

internal class NextSessionWidgetTestContent : RobolectricTestSuiteContent({
    testFixture { NextSessionWidgetTestFixture() } asContextForEach {
        /** Each series' session design draws the widget, in the container the watch reports. */
        testSuite("eachSeriesDrawsItsSessionDesignInEachContainer") {
            for ((conference, design) in listOf(
                "droidconlondon2025" to "droidcon-session",
                "kotlinconf2026" to "kotlinconf-session",
                "fosdem2025" to "confetti-session",
            )) {
                test(conference) {
                    val widget = Widget()
                    next = NextSession.Session(conference, sessionDetails, now)
                    for (small in listOf(true, false)) {
                        val plan = widget.planFor(context, widget.slot(context, small))
                        assertTrue(plan is PlanResult.Ready, "$conference: $plan")
                        val template = (plan as PlanResult.Ready).plan.template
                        assertEquals(design, template.design?.id)
                        assertEquals(if (small) "wear:small" else "wear:large", template.entry.target.container)
                    }
                }
            }
        }

        /** The planned template is written into a Glance Wear document for the watch, not its fallback. */
        testSuite("theTemplateIsInstantiatedForTheWatch") {
            for (conference in listOf("fosdem2025", "droidconlondon2025", "kotlinconf2026")) {
                test(conference) {
                    next = NextSession.Session(conference, sessionDetails, now)
                    val frames = RoundAllWidgetPreviewParams().values + SquircleAllWidgetPreviewParams().values +
                        RectangularAllWidgetPreviewParams().values
                    for (params in frames) {
                        val widget = Widget()
                        val case = "$conference ${params.widthDp} x ${params.heightDp}"
                        val data = widget.provideWidgetData(context, params)
                        val content = data.captureRawContent(context, params, false)
                        assertTrue(content.rcDocument.isNotEmpty(), case)
                        // Non-empty bytes can still contain operations the host rejects at decode time.
                        val profile = GlanceWearProfiles.createWearWidgetsProfile(params).toCoreProfile()
                        val buffer = RemoteComposeBuffer.fromInputStream(content.rcDocument.inputStream())
                        buffer.setVersion(profile.apiLevel, profile.operationsProfiles, profile.supportedOperations)
                        val document = CoreDocument().apply { initFromBuffer(buffer) }
                        assertTrue(document.rootLayoutComponent != null, case)
                        // The native Wear OS 7 player can leave the entire card blank for these layouts.
                        assertFalse(document.displayHierarchy().contains("STATE_LAYOUT"), case)
                        assertEquals(emptyList<String>(), widget.fallbacks, case)
                        assertFalse(content.asksForARendererUpdate(), case)
                    }
                }
            }
        }

        /**
         * A compatibility tile reports the rectangle inside its padding and paints the whole tile:
         * Livery widens the document to it, once. A widget's own size is what it reports.
         */
        testSuite("aCompatibilityTileIsDrawnOverTheWholeTile") {
            for (type in listOf(
                ContainerInfo.CONTAINER_TYPE_TILE_COMPAT, ContainerInfo.CONTAINER_TYPE_LARGE, ContainerInfo.CONTAINER_TYPE_SMALL,
            )) {
                test("container type $type") {
                    val density = context.resources.displayMetrics.density
                    val params = WearWidgetParams(WidgetInstanceId("test", 1), type, 165.6f, 114.2272f, 8f, 8f, 26f)
                    val widget = Widget()
                    val content = widget.provideWidgetData(context, params).captureRawContent(context, params, false)
                    val header = RcDocumentCodec.decode(content.rcDocument, RcWireLimits()).header
                    val padding = if (type == ContainerInfo.CONTAINER_TYPE_TILE_COMPAT) 16f else 0f
                    assertEquals((165.6f + padding) * density, header.width.toFloat(), 1f, "$type")
                    assertEquals((114.2272f + padding) * density, header.height.toFloat(), 1f, "$type")
                    assertEquals(emptyList<String>(), widget.fallbacks, "$type")
                }
            }
        }

        testSuite("brandedLabelsRetainTextAndTheSessionAction") {
            for (conference in listOf("droidconlondon2025", "kotlinconf2026", "fosdem2025")) {
                test(conference) {
                    next = NextSession.Session(conference, sessionDetails, now)
                    for (small in listOf(true, false)) {
                        val params = params(small)
                        val raw = Widget().provideWidgetData(context, params).captureRawContent(context, params, false)
                        val ops = RcDocumentCodec.decode(raw.rcDocument, RcWireLimits()).operations
                        val semantics = ops.filterIsInstance<RcAccessibilitySemantics>()
                        val case = "$conference small=$small"
                        val button = semantics.single { it.role == RcAccessibilitySemantics.ROLE_BUTTON }
                        assertEquals(RcAccessibilitySemantics.MODE_CLEAR_AND_SET, button.mode, case)
                        assertTrue(button.contentDescriptionId > 0, case)
                        assertFalse(raw.extras.isEmpty, case)
                        val images = ops.filterIsInstance<RcImageLayout>()
                        assertEquals(small || conference != "fosdem2025", images.isNotEmpty(), case)
                        val labels = semantics.filter { it.textId > 0 }
                        assertEquals(images.size, labels.size, case)
                        val strings = ops.filterIsInstance<RcTextData>().associate { it.id to it.text }
                        labels.forEach { assertTrue(strings[it.textId] != null, "$case $it") }
                        assertTrue(strings[button.contentDescriptionId]?.startsWith("Now, ${sessionDetails.title}, ") == true, case)
                    }
                }
            }
        }

        /** Signed out, no conference, nothing ahead: a line of text, never an empty widget. */
        testSuite("nothingToShowDrawsTheFallback") {
            for (reason in listOf(NextSession.NOTHING_AHEAD, NextSession.SIGNED_OUT, NextSession.NO_CONFERENCE)) {
                test(reason) {
                    next = NextSession.Nothing(reason)
                    val widget = Widget()
                    val params = params(small = true)
                    val content = widget.provideWidgetData(context, params).captureRawContent(context, params, false)
                    assertEquals(listOf(reason), widget.fallbacks)
                    assertFalse(content.asksForARendererUpdate(), reason)
                }
            }
        }

        /** A tap opens the session the widget drew. */
        test("aTapOpensTheSessionItDrew") {
            val widget = Widget()
            widget.planFor(context, widget.slot(context, small = false, instance = 7))
            val intent = shadowOf(widget.tap(context, 7)).savedIntent
            assertEquals("confetti://confetti/session/droidconlondon2025/${sessionDetails.id}", intent.data.toString())
            assertEquals(context.packageName, intent.`package`)
        }
    }
})

/** An application with only what these tests need of the graph. */
class NextSessionWidgetTestApp : Application(), NextSessionWidgetGraph.Owner {
    override lateinit var graph: NextSessionWidgetGraph
}

private class NextSessionWidgetTestFixture {
    val context: NextSessionWidgetTestApp = ApplicationProvider.getApplicationContext()
    val now = LocalDateTime.parse("2023-04-13T14:10")
    var next: NextSession = NextSession.Session("droidconlondon2025", sessionDetails, now)

    fun params(small: Boolean, instance: Int = 1): WearWidgetParams {
        val frame = if (small) RcWearHost.Pixel.small else RcWearHost.Pixel.large
        return WearWidgetParams(
            WidgetInstanceId("test", instance),
            if (small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE,
            frame.widthDp, frame.heightDp, frame.horizontalPaddingDp, frame.verticalPaddingDp, frame.cornerRadiusDp,
        )
    }

    /** Livery's prompt for a renderer too old for a template, which isn't one of the app's fallbacks. */
    fun WearWidgetRawContent.asksForARendererUpdate() =
        context.getString(LiveryR.string.livery_wear_update_text) in
            RcDocumentCodec.decode(rcDocument, RcWireLimits()).operations.filterIsInstance<RcTextData>().map { it.text }

    init {
        context.graph = object : NextSessionWidgetGraph {
            override val liveryStyling = confettiLiveryStyling(context, liveryHttpClient(OkHttpClient()), refresh = false)
            override val nextSession = NextSessionSource { next }
        }
    }
}

/** The widget, with what a test needs of it open: its plan, its taps, and why it fell back. */
private class Widget : NextSessionWidget() {
    val fallbacks = mutableListOf<String>()

    fun slot(context: Context, small: Boolean, instance: Int = 1): WearWidgetSlot {
        val container = if (small) WearWidgetSlot.CONTAINER_SMALL else WearWidgetSlot.CONTAINER_LARGE
        val frame = if (small) RcWearHost.Pixel.small else RcWearHost.Pixel.large
        return WearWidgetSlot(instance, frame, capabilities(context, container))
    }

    suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)

    fun tap(context: Context, instance: Int): PendingIntent = tapIntent(context, instance, 0, WidgetTap("open", emptyMap()))

    override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData {
        fallbacks += reason
        return super.fallback(context, slot, reason)
    }
}
