package dev.johnoreilly.confetti.wear.widget

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import androidx.test.core.app.ApplicationProvider
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.SmallImageComplicationData
import androidx.wear.watchface.complications.data.SmallImageType
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.wear.complication.CountdownComplicationService
import dev.johnoreilly.confetti.wear.complication.NowNextComplicationService
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.complication.VenueComplicationService
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.wear.di.ComplicationGraph
import dev.johnoreilly.confetti.wear.di.ConferenceWidgetGraph
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import okhttp3.OkHttpClient
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryCountdownWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueLargeWidget
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import android.content.Context

/**
 * Each widget, in each of its containers, captured into a Glance Wear document from a fixture
 * conference; the Now/Next widget's ‹ › stepping; and the complications' data. A plain
 * Application with local catalogs and a test photo loader.
 */
val WidgetsTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<WidgetsTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = WidgetsTestApp::class
        },
    )
    robolectricTestSuite<WidgetsLocaleTestContent>(
        "SDK 35, in French",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = WidgetsTestApp::class
            qualifiers = "fr"
        },
    )
}

internal class WidgetsTestContent : RobolectricTestSuiteContent({
    testFixture { WidgetsTestFixture() } asContextForEach {
        testSuite("everyWidgetDrawsInItsContainer") {
            test("now and next, small") { assertTrue(LiveryNowNextSmallWidget().capture(small = true).rcDocument.isNotEmpty()) }
            test("now and next, large") { assertTrue(LiveryNowNextLargeWidget().capture(small = false).rcDocument.isNotEmpty()) }
            test("countdown") { assertTrue(LiveryCountdownWidget().capture(small = true).rcDocument.isNotEmpty()) }
            test("venue, small") { assertTrue(LiveryVenueSmallWidget().capture(small = true).rcDocument.isNotEmpty()) }
            test("venue, large") { assertTrue(LiveryVenueLargeWidget().capture(small = false).rcDocument.isNotEmpty()) }
        }

        test("nowNextEmbedsThePhotosOfTheSpeakersItShows") {
            val asked = mutableListOf<Collection<String>>()
            photos = SpeakerPhotos { _, urls ->
                asked += urls
                urls.associateWith {
                    Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).circleCrop(SpeakerPhotos.SIZE_PX).asImageBitmap()
                }
            }
            LiveryNowNextLargeWidget().capture(small = false)
            val sessions = Previews.snapshot.slots.at(Previews.snapshot.now, 0)!!.slot.sessions
            assertEquals(sessions.mapNotNull { it.speakerPhotoUrl }.toSet(), asked.flatten().toSet())
            asked.clear()
            LiveryNowNextSmallWidget().capture(small = true)
            assertEquals(listOf(sessions.first { it.id == "a1" }.speakerPhotoUrl), asked.flatten())
        }

        test("aPhotoLoaderThatFailsLeavesTheWidgetDrawn") {
            photos = SpeakerPhotos { _, _ -> error("offline") }
            assertTrue(LiveryNowNextLargeWidget().capture(small = false).rcDocument.isNotEmpty())
        }

        testSuite("withNothingCachedEveryWidgetStillDraws") {
            for (reason in NoSnapshot.entries) {
                test(reason.name) {
                    result = ConferenceSnapshotSource.Result.Missing(reason)
                    for (widget in listOf(LiveryNowNextSmallWidget(), LiveryCountdownWidget(), LiveryVenueLargeWidget())) {
                        assertTrue(widget.capture(small = true).rcDocument.isNotEmpty())
                    }
                }
            }
        }

        test("stepsMoveOneWidgetInstanceAndAreClamped") {
            val offsets = SlotOffsets(context)
            val receiver = SlotStepReceiver()
            fun tap(instance: Int, step: Int) =
                receiver.onReceive(context, shadowOf(SlotStepReceiver.intent(context, instance, step)).savedIntent)

            tap(7, +1)
            tap(7, +1)
            assertEquals(2, offsets.get(7))
            assertEquals(0, offsets.get(8))
            tap(7, -1)
            assertEquals(1, offsets.get(7))
            tap(7, 0)
            assertEquals(0, offsets.get(7))

            // Drawing clamps an offset past the end of the agenda back onto its last slot.
            offsets.set(7, 10)
            LiveryNowNextLargeWidget().capture(small = false, instance = 7)
            assertEquals(1, offsets.get(7))  // 10:20 is slot 1 of 0..2
        }

        test("theCountdownComplicationCountsDaysThenNamesTheDay") {
            val countdown = Robolectric.setupService(CountdownComplicationService::class.java)
            val short = countdown.render(Previews.snapshot, ComplicationType.SHORT_TEXT) as ShortTextComplicationData
            assertEquals("Day 1", short.text.getTextAt(context.resources, java.time.Instant.now()).toString())
            val ranged = countdown.render(Previews.snapshot, ComplicationType.RANGED_VALUE) as RangedValueComplicationData
            assertEquals(1f, ranged.value)
            assertEquals(2f, ranged.max)

            val before = countdown.render(Previews.snapshot("2026-05-09T10:00"), ComplicationType.SHORT_TEXT) as ShortTextComplicationData
            assertEquals("12d", before.text.getTextAt(context.resources, java.time.Instant.now()).toString())
        }

        test("nowNextComplicationNamesTheSession") {
            val nowNext = Robolectric.setupService(NowNextComplicationService::class.java)
            val long = nowNext.render(Previews.snapshot, ComplicationType.LONG_TEXT) as LongTextComplicationData
            assertEquals("Compose on Every Surface", long.text.getTextAt(context.resources, java.time.Instant.now()).toString())
            assertEquals(null, long.smallImage)
        }

        test("venueComplicationNamesThePlaceAndOpensIt") {
            val venue = Robolectric.setupService(VenueComplicationService::class.java)
            val venueText = venue.render(Previews.snapshot, ComplicationType.LONG_TEXT) as LongTextComplicationData
            assertEquals("Messe München", venueText.text.getTextAt(context.resources, java.time.Instant.now()).toString())
            assertTrue(venueText.tapAction != null)
        }

        test("nowNextComplicationShowsTheSpeakerPhotoWhenItHasOne") {
            val nowNext = Robolectric.setupService(NowNextComplicationService::class.java)
            suspend fun request(type: ComplicationType) =
                nowNext.onComplicationRequest(ComplicationRequest(1, type, false))

            // No photo: long text keeps its icon only, and the image type has nothing to show.
            assertEquals(null, (request(ComplicationType.LONG_TEXT) as LongTextComplicationData).smallImage)
            assertTrue(request(ComplicationType.SMALL_IMAGE) is NoDataComplicationData)

            val asked = mutableListOf<String>()
            photos = SpeakerPhotos { _, urls ->
                asked += urls
                urls.associateWith {
                    Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).circleCrop(SpeakerPhotos.SIZE_PX).asImageBitmap()
                }
            }
            val long = request(ComplicationType.LONG_TEXT) as LongTextComplicationData
            assertEquals(SmallImageType.PHOTO, long.smallImage?.type)
            assertTrue(long.monochromaticImage != null)
            val image = request(ComplicationType.SMALL_IMAGE) as SmallImageComplicationData
            assertEquals(SmallImageType.PHOTO, image.smallImage.type)
            assertTrue(image.tapAction != null)

            // At 10:20 the next slot is 11:15, led by "Compose on Every Surface" (Martin).
            val a2 = Previews.sessions.single { it.id == "a2" }
            assertEquals(listOf(a2.speakerPhotoUrl, a2.speakerPhotoUrl), asked)

            // Short text has no room for a photo, so it doesn't ask for one.
            request(ComplicationType.SHORT_TEXT)
            assertEquals(2, asked.size)
        }
    }
})

internal class WidgetsLocaleTestContent : RobolectricTestSuiteContent({
    testFixture { WidgetsTestFixture() } asContextForEach {
        test("nowNextUsesTheWatchLocale") {
            assertEquals(listOf("Avant", "En cours", "À venir", "Après"), SlotLabel.entries.map { context.getString(it.textRes) })
            val widget = LiveryNowNextSmallWidget()
            val current = widget.capture(small = true).rcDocument.decodeToString()
            assertTrue(current.contains("En cours"))
            assertTrue(current.contains("+2"))
            assertFalse(current.contains("+2 more"))
            SlotOffsets(context).set(1, 1)
            assertTrue(widget.capture(small = true).rcDocument.decodeToString().contains("À venir"))
        }
    }
})

/** An application with only what these tests need of the graph. */
class WidgetsTestApp : Application(), ConferenceWidgetGraph.Owner, ComplicationGraph.Owner {
    override lateinit var graph: WidgetsTestGraph
}

interface WidgetsTestGraph : ConferenceWidgetGraph, ComplicationGraph

private class WidgetsTestFixture {
    val context: WidgetsTestApp = ApplicationProvider.getApplicationContext()
    var result: ConferenceSnapshotSource.Result = ConferenceSnapshotSource.Result.Ready(Previews.snapshot)
    var photos: SpeakerPhotos = SpeakerPhotos.None

    // The Pixel host's frames, as the watch reports them.
    fun params(small: Boolean, instance: Int = 1) = WearWidgetParams(
        WidgetInstanceId("test", instance),
        if (small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE,
        200f, if (small) 60f else 108f, 8f, 8f, 26f,
    )

    suspend fun GlanceWearWidget.capture(small: Boolean, instance: Int = 1) =
        provideWidgetData(context, params(small, instance)).captureRawContent(context, params(small, instance), false)

    init {
        context.graph = object : WidgetsTestGraph {
            override val speakerPhotos = SpeakerPhotos { context, urls -> photos.load(context, urls) }
            override val liveryStyling = confettiLiveryStyling(
                context, liveryHttpClient(OkHttpClient()), refresh = false,
                appImages = speakerPhotoImages(context, speakerPhotos),
            )
            override val conferenceSnapshots = ConferenceSnapshotSource { result }
        }
    }
}
