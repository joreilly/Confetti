package dev.johnoreilly.confetti.images

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpServer
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import dev.johnoreilly.confetti.di.appModule
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.work.PhotoCache
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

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
    koinFixture {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(commonModule(), appModule)
        }.koin
    } asContextForEach {
        test("defaultKtorEngineIsOkHttp") {
            HttpClient().use { assertEquals("OkHttpEngine", it.engine::class.simpleName) }
        }

        test("coilSingletonLoadsARemotePhoto") {
            withPhotoServer { url, hits, _ ->
                val result = load(url)
                assertEquals(1, hits.get())
                assertTrue(result is SuccessResult, "$result ${(result as? ErrorResult)?.throwable}")
                assertEquals(4, (result as SuccessResult).image.width)
            }
        }

        // The refresh saves photos where the screens look for them, so they show with no network.
        test("photosTheRefreshSavedShowOffline") {
            withPhotoServer { url, hits, stopServer ->
                val cache = get<PhotoCache>()
                assertFalse(cache.contains(url))
                assertTrue(runBlocking { cache.fetch(url) })
                assertTrue(cache.contains(url))

                stopServer()
                val result = load(url)
                assertTrue(result is SuccessResult, "$result ${(result as? ErrorResult)?.throwable}")
                assertEquals(DataSource.DISK, (result as SuccessResult).dataSource)
                assertEquals(1, hits.get())
            }
        }
    }
})

/** Loads [url] as the shared screens' `AsyncImage`s do. */
private fun load(url: String): ImageResult {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return runBlocking { SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).build()) }
}

/** Serves a photo, at an address of its own, for as long as [block] runs or until it stops it. */
private fun withPhotoServer(block: (url: String, hits: AtomicInteger, stopServer: () -> Unit) -> Unit) {
    val png = ByteArrayOutputStream().also {
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()
    val hits = AtomicInteger()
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
        block("http://127.0.0.1:${server.address.port}/image/speaker.png", hits) { server.stop(0) }
    } finally {
        server.stop(0)
    }
}
