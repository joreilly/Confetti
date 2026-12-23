package dev.johnoreilly.confetti.livery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import dev.johnoreilly.confetti.ui.share.SessionShare
import ee.schimke.livery.share.ShareAs
import ee.schimke.livery.share.ShareResult
import ee.schimke.livery.share.SharedCard
import java.io.File
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A shared session's picture is drawn by the conference's own Livery designs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionShareCardTest {
    @get:Rule val compose = createComposeRule()

    private val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) = Unit
    }

    /** Every speaker photo is this: solid red, so a test can see it was drawn. */
    private val photo = Buffer().also { out ->
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
            .compress(Bitmap.CompressFormat.PNG, 100, out.outputStream())
    }.readByteString()
    private val photoServer = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(photo.toResponseBody("image/png".toMediaType())).build()
    }.build()

    private val shared = mutableListOf<Pair<SharedCard, ShareAs>>()

    private fun share(conference: String, name: String, button: String): Bitmap {
        val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(photoServer), analytics, refresh = false)
        val components = LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY))
        kotlinx.coroutines.runBlocking { components.prepare(conference) }
        compose.setContent {
            // Inspection mode around the theme alone: its defaults, without the Koin settings.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                components.ConferenceTheme(conference, null) {
                    CompositionLocalProvider(LocalInspectionMode provides false) {
                        ComponentsPreview(components) {
                            SessionShare(conference, name, sessionDetails, sharer = { card, shareAs ->
                                shared += card to shareAs
                                ShareResult.Opened
                            })
                        }
                    }
                }
            }
        }
        // Until the photos are in it: they load as the card shows.
        compose.waitForIdle()
        lateinit var picture: Bitmap
        compose.waitUntil(20_000) {
            shared.clear()
            // Robolectric only draws when asked, and what is sent is what was drawn.
            compose.onRoot().captureToImage()
            compose.onNodeWithText(button).performClick()
            compose.waitUntil(5_000) { shared.isNotEmpty() }
            val png = shared.single().first.png!!
            picture = BitmapFactory.decodeByteArray(png, 0, png.size)
            picture.count(android.graphics.Color.RED) > 2_000
        }
        // To look at.
        File("build/session-share-cards").apply { mkdirs() }.resolve("$conference.png").writeBytes(shared.single().first.png!!)
        return picture
    }

    private fun Bitmap.count(color: Int): Int =
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }.count { it == color }

    private fun Bitmap.hasClearPixels(): Boolean =
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }.any { it ushr 24 != 0xFF }

    @Test fun aSessionIsSharedAsAPictureWithItsSpeakersPhotos() {
        val picture = share("kotlinconf2026", "KotlinConf 2026", "Share image")
        assertEquals(1200, picture.width)
        assertTrue("an opaque picture", !picture.hasClearPixels())
        val (card, shareAs) = shared.single()
        assertEquals(ShareAs.Image, shareAs)
        assertEquals("https://confetti-app.dev/conference/kotlinconf2026/session/${sessionDetails.id}", card.url)
    }

    @Test fun aLinkCarriesTheCardToo() {
        share("droidconlondon2025", "droidcon London 2025", "Share link")
        assertEquals(ShareAs.Link, shared.single().second)
    }

    @Test fun androidMakers() { share("androidmakers2025", "Android Makers 2025", "Share image") }

    @Test fun devFest() { share("devfestlyon2026", "DevFest Lyon 2026", "Share image") }
}
