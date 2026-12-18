package dev.johnoreilly.confetti.wear.widget

import android.app.Application
import android.content.Context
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
import dev.johnoreilly.confetti.wear.complication.CountdownComplicationService
import dev.johnoreilly.confetti.wear.complication.NowNextComplicationService
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.complication.VenueComplicationService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Each widget, in each of its containers, captured into a Glance Wear document from a fixture
 * conference; the Now/Next widget's ‹ › stepping; and the complications' data. A plain
 * Application: Koin holds only the snapshot source.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WidgetsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var result: ConferenceSnapshotSource.Result = ConferenceSnapshotSource.Result.Ready(Previews.snapshot)
    private var photos: SpeakerPhotos = SpeakerPhotos.None

    @Before fun koin() {
        startKoin {
            modules(
                module {
                    single<ConferenceSnapshotSource> { ConferenceSnapshotSource { result } }
                    single<SpeakerPhotos> { SpeakerPhotos { context, urls -> photos.load(context, urls) } }
                }
            )
        }
    }

    @After fun stop() = stopKoin()

    // The Pixel host's frames, as the watch reports them.
    private fun params(small: Boolean, instance: Int = 1) = WearWidgetParams(
        WidgetInstanceId("test", instance),
        if (small) ContainerInfo.CONTAINER_TYPE_SMALL else ContainerInfo.CONTAINER_TYPE_LARGE,
        200f, if (small) 60f else 108f, 8f, 8f, 26f,
    )

    private suspend fun GlanceWearWidget.capture(small: Boolean, instance: Int = 1) =
        provideWidgetData(context, params(small, instance)).captureRawContent(context, params(small, instance), false)

    @Test fun everyWidgetDrawsInEachOfItsContainers() = runBlocking {
        for ((widget, smalls) in listOf(
            NowNextSmallWidget() to listOf(true),
            NowNextLargeWidget() to listOf(false),
            CountdownWidget() to listOf(true),
            VenueSmallWidget() to listOf(true),
            VenueLargeWidget() to listOf(false),
        )) {
            for (small in smalls) {
                val content = widget.capture(small)
                assertTrue("${widget::class.simpleName}: a document", content.rcDocument.isNotEmpty())
            }
        }
    }

    @Test fun nowNextEmbedsThePhotosOfTheSpeakersItShows() = runBlocking {
        val asked = mutableListOf<Collection<String>>()
        val photos = SpeakerPhotos { _, urls ->
            asked += urls
            urls.associateWith {
                Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).circleCrop(SpeakerPhotos.SIZE_PX).asImageBitmap()
            }
        }
        val without = NowNextLargeWidget(photos = SpeakerPhotos.None).capture(small = false).rcDocument.size
        val with = NowNextLargeWidget(photos = photos).capture(small = false).rcDocument.size
        NowNextSmallWidget(photos = photos).capture(small = true)

        // 10:20: the large widget shows the bookmarked a1 (John) then b1 (Martin); the small one, a1.
        val sessions = Previews.snapshot.slots.at(Previews.snapshot.now, 0)!!.slot.sessions.associateBy { it.id }
        assertEquals(listOf(sessions.getValue("a1"), sessions.getValue("b1")).map { it.speakerPhotoUrl }, asked[0].toList())
        assertEquals(listOf(sessions.getValue("a1").speakerPhotoUrl), asked[1].toList())
        assertTrue("the photos are in the document", with > without)
    }

    @Test fun aPhotoLoaderThatFailsLeavesTheWidgetDrawn() = runBlocking {
        val failing = SpeakerPhotos { _, _ -> error("offline") }
        assertTrue(NowNextLargeWidget(photos = failing).capture(small = false).rcDocument.isNotEmpty())
    }

    @Test fun withNothingCachedEveryWidgetStillDraws() = runBlocking {
        for (reason in NoSnapshot.entries) {
            result = ConferenceSnapshotSource.Result.Missing(reason)
            for (widget in listOf(NowNextSmallWidget(), CountdownWidget(), VenueLargeWidget())) {
                assertTrue(widget.capture(small = true).rcDocument.isNotEmpty())
            }
        }
    }

    @Test fun stepsMoveOneWidgetInstanceAndAreClamped() {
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
        runBlocking { NowNextLargeWidget().capture(small = false, instance = 7) }
        assertEquals(1, offsets.get(7))  // 10:20 is slot 1 of 0..2
    }

    @Test fun complications() {
        val countdown = Robolectric.setupService(CountdownComplicationService::class.java)
        val short = countdown.render(Previews.snapshot, ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        assertEquals("Day 1", short.text.getTextAt(context.resources, java.time.Instant.now()).toString())
        val ranged = countdown.render(Previews.snapshot, ComplicationType.RANGED_VALUE) as RangedValueComplicationData
        assertEquals(1f, ranged.value)
        assertEquals(2f, ranged.max)

        val before = countdown.render(Previews.snapshot("2026-05-09T10:00"), ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        assertEquals("12d", before.text.getTextAt(context.resources, java.time.Instant.now()).toString())

        val nowNext = Robolectric.setupService(NowNextComplicationService::class.java)
        val long = nowNext.render(Previews.snapshot, ComplicationType.LONG_TEXT) as LongTextComplicationData
        assertEquals("Compose on Every Surface", long.text.getTextAt(context.resources, java.time.Instant.now()).toString())

        assertEquals(null, long.smallImage)

        val venue = Robolectric.setupService(VenueComplicationService::class.java)
        val venueText = venue.render(Previews.snapshot, ComplicationType.LONG_TEXT) as LongTextComplicationData
        assertEquals("Messe München", venueText.text.getTextAt(context.resources, java.time.Instant.now()).toString())
        assertTrue(venueText.tapAction != null)
    }

    @Test fun nowNextComplicationShowsTheSpeakerPhotoWhenItHasOne() = runBlocking {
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
