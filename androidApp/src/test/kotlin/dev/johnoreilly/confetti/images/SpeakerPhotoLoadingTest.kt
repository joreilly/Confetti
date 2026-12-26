package dev.johnoreilly.confetti.images

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpServer
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress

/**
 * Speaker photos in the shared Compose screens are coil3 `AsyncImage`s on Coil's default
 * singleton, whose coil-network-ktor3 fetcher uses `HttpClient()`: the engine is whichever one the
 * app's classpath offers. That must be OkHttp, as on main, and only OkHttp. A second engine
 * (rc-player-compose 2.22 declared CIO) makes the choice arbitrary.
 */
val SpeakerPhotoLoadingTest by testSuite {
    robolectricTestSuite<SpeakerPhotoLoadingTestContent>(
        "SDK 27",
        testConfig = TestConfig.robolectric {
            // SDK 27: below 28 Coil decodes with BitmapFactory, which Robolectric runs; its ImageDecoder path
            // (28+) throws "Only supported on Android" here, so a newer SDK could check the fetch but not the image.
            sdk = 27
            application = Application::class
        },
    )
}

internal class SpeakerPhotoLoadingTestContent : RobolectricTestSuiteContent({
    test("defaultKtorEngineIsOkHttp") {
        HttpClient().use { assertEquals("OkHttpEngine", it.engine::class.simpleName) }
    }

    test("coilSingletonLoadsARemotePhoto") {
        val png = ByteArrayOutputStream().also {
            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val hits = java.util.concurrent.atomic.AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/image/speaker.png") { exchange ->
                hits.incrementAndGet()
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, png.size.toLong())
                exchange.responseBody.use { it.write(png) }
            }
            start()
        }
        try {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val url = "http://127.0.0.1:${server.address.port}/image/speaker.png"
            val result = runBlocking { SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).build()) }
            assertEquals(1, hits.get())
            assertTrue("$result ${(result as? ErrorResult)?.throwable}", result is SuccessResult)
            assertEquals(4, (result as SuccessResult).image.width)
        } finally {
            server.stop(0)
        }
    }
})
