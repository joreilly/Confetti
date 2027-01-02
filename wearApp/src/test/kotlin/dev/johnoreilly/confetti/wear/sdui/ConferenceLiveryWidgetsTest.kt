package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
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
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.di.ConferenceWidgetGraph
import dev.johnoreilly.confetti.wear.sdui.widget.ConferenceLiveryWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryCountdownWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueSmallWidget
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.DirectionsActivity
import dev.johnoreilly.confetti.wear.widget.NoSnapshot
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import androidx.compose.ui.graphics.ImageBitmap
import ee.schimke.composeai.rcplayer.protocol.RcAccessibilitySemantics
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcFloatConstant
import ee.schimke.composeai.rcplayer.protocol.RcTextData
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import ee.schimke.composeai.rcwidget.RcWearHost
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import ee.schimke.livery.widgets.wear.R as LiveryR
import kotlin.math.abs
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf

/**
 * The conference widgets drawn from the bundled catalogs: each series' Now & Next, countdown and
 * venue designs in the watch's containers, written into a Glance Wear document; the app's own
 * line when there is no conference; and taps that do what the app's own widgets do.
 */
val ConferenceLiveryWidgetsTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<ConferenceLiveryWidgetsTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = ConferenceWidgetTestApp::class
        },
    )
}

internal class ConferenceLiveryWidgetsTestContent : RobolectricTestSuiteContent({
    testFixture { ConferenceLiveryWidgetsTestFixture() } asContextForEach {
        testSuite("eachSeriesDrawsItsOwnDesignOfEachWidget") {
            for ((conference, series) in listOf("droidconlondon2025" to "droidcon", "kotlinconf2026" to "kotlinconf", "fosdem2025" to "confetti")) {
                test(series) {
                    conference(conference)
                    for ((probe, kind) in probes) {
                        val plan = (probe.widget as Opened).planFor(context, probe.slot(context))
                        assertTrue(plan is PlanResult.Ready, "$conference $kind: $plan")
                        val template = (plan as PlanResult.Ready).plan.template
                        assertEquals("$series-$kind", template.design?.id)
                        assertEquals(if (probe.small) "wear:small" else "wear:large", template.entry.target.container)
                    }
                }
            }
        }

        test("theTemplatesAreInstantiatedForTheWatch") {
            for ((probe, kind) in probes) {
                val params = probe.params()
                val content = probe.widget.provideWidgetData(context, params).captureRawContent(context, params, false)
                val ops = RcDocumentCodec.decode(content.rcDocument, RcWireLimits()).operations
                val buttons = ops.filterIsInstance<RcAccessibilitySemantics>()
                    .filter { it.role == RcAccessibilitySemantics.ROLE_BUTTON }
                if (kind == "now-next") {
                    // Agenda, session rows and navigation have distinct targets.
                    assertTrue(buttons.size >= 4, "$kind: $buttons")
                } else {
                    assertEquals(1, buttons.size, "$kind: one action")
                }
                buttons.forEach { button ->
                    assertTrue(button.contentDescriptionId > 0, "$kind: $button")
                    assertEquals(RcAccessibilitySemantics.MODE_CLEAR_AND_SET, button.mode, kind)
                }
                assertEquals(emptyList<String>(), (probe.widget as Opened).fallbacks, "$kind: no fallback")
            }
            // Now & Next's speaker photos come from the watch's own loader, not the network.
            assertTrue(asked.isNotEmpty() && asked.all { it.startsWith("https://sessionize.com/") }, asked.toString())
        }

        /**
         * The renderer Wear OS 7 shipped with lists the fewest operations, and [WearWidgetParams] names it unless a
         * watch says otherwise. Every series' widgets keep to them, in every container a watch may give:
         * Livery would draw its "update your watch" prompt instead of the design, not a fallback of the app's.
         */
        testSuite("noDesignAsksForANewerRenderer") {
            for (series in listOf("fosdem2025", "droidconlondon2025", "kotlinconf2026")) {
                test(series) {
                    val prompt = context.getString(LiveryR.string.livery_wear_update_text)
                    val hosts = RoundAllWidgetPreviewParams().values + SquircleAllWidgetPreviewParams().values + RectangularAllWidgetPreviewParams().values
                    val tile = WearWidgetParams(WidgetInstanceId("test", 1), ContainerInfo.CONTAINER_TYPE_TILE_COMPAT, 165.6f, 114.2272f, 8f, 8f, 26f)
                    conference(series)
                    for ((probe, kind) in probes) {
                        val type = if (probe.small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE
                        for (params in hosts.filter { it.containerType == type } + tile) {
                            val case = "$series $kind small=${probe.small} ${params.widthDp} x ${params.heightDp}"
                            val content = probe.widget.provideWidgetData(context, params).captureRawContent(context, params, false)
                            val texts = RcDocumentCodec.decode(content.rcDocument, RcWireLimits()).operations.filterIsInstance<RcTextData>().map { it.text }
                            assertTrue(texts.isNotEmpty() && prompt !in texts, case)
                            assertEquals(emptyList<String>(), (probe.widget as Opened).fallbacks, case)
                        }
                    }
                }
            }
        }

        /**
         * Wear OS 7 draws a widget on a page of its own over the size it reports and the padding again.
         * A background drawn to the reported size would stop short of its edges, so none is written in.
         */
        testSuite("noBackgroundIsFixedAtTheReportedSize") {
            for (series in listOf("fosdem2025", "droidconlondon2025", "kotlinconf2026")) {
                test(series) {
                    val density = context.resources.displayMetrics.density
                    conference(series)
                    for ((probe, kind) in probes) {
                        val type = if (probe.small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE
                        val params = WearWidgetParams(WidgetInstanceId("test", 1), type, 187.392f, if (probe.small) 72f else 112f, 8f, 8f, 26f)
                        val content = probe.widget.provideWidgetData(context, params).captureRawContent(context, params, false)
                        val operations = RcDocumentCodec.decode(content.rcDocument, RcWireLimits()).operations
                        // rc-players may leave the size in a constant that nothing reads, which draws nothing.
                        val fixed = operations.filterIsInstance<RcFloatConstant>()
                            .filter { !it.value.isNaNEncoded && abs(it.value.value - params.widthDp * density) < 0.01f }
                            .map { NAMED_FLOAT or it.id }
                        val readers = operations.filter { operation -> fixed.any { Regex("(?<![0-9-])$it(?![0-9])") in operation.toString() } }
                        assertEquals(emptyList(), readers, "$series $kind small=${probe.small}")
                    }
                }
            }
        }

        test("noConferenceDrawsTheAppsOwnLine") {
            result = ConferenceSnapshotSource.Result.Missing(NoSnapshot.NoConference)
            val probe = Probe(Opened.NowNextSmall(), small = true)
            probe.widget.provideWidgetData(context, probe.params()).captureRawContent(context, probe.params(), false)
            assertEquals(listOf("message:${NoSnapshot.NoConference.message}"), (probe.widget as Opened).fallbacks)
        }

        test("nowNextTapsStepAndOpenTheSessionsItDrew") {
            val widget = Opened.NowNextLarge()
            widget.planFor(context, Probe(widget, small = false).slot(context, instance = 7))
            // 10:20: the 10:15 slot, its bookmark (a1) first, then by room.
            assertEquals("confetti://confetti/session/kotlinconf2026/b1", shadowOf(widget.tap(context, 7, "open1")).savedIntent.data.toString())
            assertEquals("confetti://confetti/sessions/kotlinconf2026/2026-05-21", shadowOf(widget.tap(context, 7, "agenda")).savedIntent.data.toString())
            assertTrue(widget.tap(context, 7, "next").isBroadcast)
        }

        test("venueTapsOpenDirections") {
            val widget = Opened.VenueLarge()
            widget.planFor(context, Probe(widget, small = false).slot(context, instance = 3))
            val intent = shadowOf(widget.tap(context, 3, "directions")).savedIntent
            assertEquals(DirectionsActivity::class.java.name, intent.component?.className)
        }
    }
})

/** A float that names a value: an id in a NaN. */
private const val NAMED_FLOAT = 0xFF800000.toInt()

/** An application with only what these tests need of the graph. */
class ConferenceWidgetTestApp : Application(), ConferenceWidgetGraph.Owner {
    override lateinit var graph: ConferenceWidgetGraph
}

private class ConferenceLiveryWidgetsTestFixture {
    val context: ConferenceWidgetTestApp = ApplicationProvider.getApplicationContext()
    var result: ConferenceSnapshotSource.Result = ConferenceSnapshotSource.Result.Ready(Previews.snapshot)

    /** Each photo asked for, drawn as a 64 px square of colour: no network. */
    val asked = mutableListOf<String>()
    val photos = SpeakerPhotos { _, urls ->
        asked += urls
        urls.associateWith { ImageBitmap(SpeakerPhotos.SIZE_PX, SpeakerPhotos.SIZE_PX) }
    }

    fun conference(id: String) {
        result = ConferenceSnapshotSource.Result.Ready(Previews.snapshot.copy(id = id))
    }

    val probes get() = listOf(
        Probe(Opened.NowNextSmall(), small = true) to "now-next",
        Probe(Opened.NowNextLarge(), small = false) to "now-next",
        Probe(Opened.Countdown(), small = true) to "countdown",
        Probe(Opened.VenueSmall(), small = true) to "venue",
        Probe(Opened.VenueLarge(), small = false) to "venue",
    )

    init {
        context.graph = object : ConferenceWidgetGraph {
            override val liveryStyling = confettiLiveryStyling(
                context, liveryHttpClient(OkHttpClient()), refresh = false,
                appImages = speakerPhotoImages(context, photos),
            )
            override val conferenceSnapshots = ConferenceSnapshotSource { result }
        }
    }
}

/** A widget with what a test needs of it open: its plan, its taps, and why it fell back. */
private class Probe(val widget: ConferenceLiveryWidget, val small: Boolean) {
    fun slot(context: Context, instance: Int = 1): WearWidgetSlot {
        val container = if (small) WearWidgetSlot.CONTAINER_SMALL else WearWidgetSlot.CONTAINER_LARGE
        val frame = if (small) RcWearHost.Pixel.small else RcWearHost.Pixel.large
        return WearWidgetSlot(instance, frame, (widget as Opened).caps(context, container))
    }

    fun params(instance: Int = 1): WearWidgetParams {
        val frame = if (small) RcWearHost.Pixel.small else RcWearHost.Pixel.large
        return WearWidgetParams(
            WidgetInstanceId("test", instance),
            if (small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE,
            frame.widthDp, frame.heightDp, frame.horizontalPaddingDp, frame.verticalPaddingDp, frame.cornerRadiusDp,
        )
    }
}

/** The widgets with their protected plan, capabilities and taps opened up. */
private interface Opened {
    val fallbacks: MutableList<String>
    fun caps(context: Context, container: String): ee.schimke.livery.protocol.PlayerCapabilities
    suspend fun planFor(context: Context, slot: WearWidgetSlot): PlanResult
    fun tap(context: Context, instance: Int, action: String): PendingIntent

    class NowNextSmall : LiveryNowNextSmallWidget(), Opened {
        override val fallbacks = mutableListOf<String>()
        override fun caps(context: Context, container: String) = capabilities(context, container)
        override suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)
        override fun tap(context: Context, instance: Int, action: String) = tapIntent(context, instance, 0, WidgetTap(action, emptyMap()))
        override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData =
            super.fallback(context, slot, reason).also { fallbacks += reason }
    }

    class NowNextLarge : LiveryNowNextLargeWidget(), Opened {
        override val fallbacks = mutableListOf<String>()
        override fun caps(context: Context, container: String) = capabilities(context, container)
        override suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)
        override fun tap(context: Context, instance: Int, action: String) = tapIntent(context, instance, 0, WidgetTap(action, emptyMap()))
        override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData =
            super.fallback(context, slot, reason).also { fallbacks += reason }
    }

    class Countdown : LiveryCountdownWidget(), Opened {
        override val fallbacks = mutableListOf<String>()
        override fun caps(context: Context, container: String) = capabilities(context, container)
        override suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)
        override fun tap(context: Context, instance: Int, action: String) = tapIntent(context, instance, 0, WidgetTap(action, emptyMap()))
        override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData =
            super.fallback(context, slot, reason).also { fallbacks += reason }
    }

    class VenueSmall : LiveryVenueSmallWidget(), Opened {
        override val fallbacks = mutableListOf<String>()
        override fun caps(context: Context, container: String) = capabilities(context, container)
        override suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)
        override fun tap(context: Context, instance: Int, action: String) = tapIntent(context, instance, 0, WidgetTap(action, emptyMap()))
        override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData =
            super.fallback(context, slot, reason).also { fallbacks += reason }
    }

    class VenueLarge : LiveryVenueLargeWidget(), Opened {
        override val fallbacks = mutableListOf<String>()
        override fun caps(context: Context, container: String) = capabilities(context, container)
        override suspend fun planFor(context: Context, slot: WearWidgetSlot) = plan(context, slot)
        override fun tap(context: Context, instance: Int, action: String) = tapIntent(context, instance, 0, WidgetTap(action, emptyMap()))
        override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData =
            super.fallback(context, slot, reason).also { fallbacks += reason }
    }
}
