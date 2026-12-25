package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.Fetcher
import ee.schimke.livery.client.LocalFetcher
import ee.schimke.livery.client.TrustPolicy
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking

class LinkImagesTest {
    private val channels = File(requireNotNull(System.getProperty("livery.channels")) { "run through Gradle" })
    private val store = createTempDirectory("link-images").toFile()

    private val photo = "https://example.com/red.png"
    private val red = png(80, 80)
    private var photosWork = true
    private val asked = mutableListOf<String>()

    private fun images(trust: TrustPolicy = TrustPolicy.AllowUnsigned, fetcher: Fetcher = LocalFetcher()) =
        LinkImages(channels.toURI().toString(), store, trust, fetcher, refreshTimeout = 30.seconds) { url ->
            asked += url
            if (photosWork) PhotoLoader().decode(red) else null
        }

    private val card = SessionLinkCard("droidcon London 2026", "Building adaptive apps", "Thu 10 Dec, 10:30–11:10", "Hall 1", listOf("Jane Doe"), listOf(photo))
    private val conference = "droidconlondon2026"

    private fun LinkImages.picture(card: SessionLinkCard = this@LinkImagesTest.card, conference: String = this@LinkImagesTest.conference) =
        runBlocking { assertNotNull(draw(conference, "1", card)) }
    private fun LinkImages.version(card: SessionLinkCard = this@LinkImagesTest.card, conference: String = this@LinkImagesTest.conference) =
        runBlocking { version(conference, "1", card) }
    private fun LinkImages.Picture.image() = ImageIO.read(png.inputStream())
    private fun BufferedImage.reds() = (0 until width).sumOf { x -> (0 until height).count { y -> getRGB(x, y) == RED } }

    private fun png(width: Int, height: Int) = ByteArrayOutputStream().also { bytes ->
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until width) for (y in 0 until height) image.setRGB(x, y, RED)
        ImageIO.write(image, "png", bytes)
    }.toByteArray()

    @AfterTest fun cleanUp() { store.deleteRecursively() }

    @Test fun drawsASessionWithItsPhotoAtTheSizeItsPageSays() {
        val picture = images().picture()
        assertTrue(picture.complete)
        assertEquals(1200 to 630, picture.image().run { width to height })
        assertTrue(picture.image().reds() > 5_000, "the speaker's photo is in it")
    }

    @Test fun whateverThePictureShowsIsInItsVersion() {
        val images = images()
        val before = images.version()
        assertEquals(before, images.version())
        assertNotEquals(before, images.version(card.copy(room = "Hall 2")))
        assertNotEquals(before, images.version(card.copy(time = "Thu 10 Dec, 11:30–12:10")))
        // The same words in another conference's design.
        assertNotEquals(before, images.version(conference = "fosdem2026"))
        // Photos it has no room for change nothing.
        val three = card.copy(photoUrls = List(3) { "https://example.com/$it.png" })
        assertEquals(images.version(three), images.version(three.copy(photoUrls = three.photoUrls + "https://example.com/4.png")))
    }

    @Test fun aPictureIsDrawnOnceUntilItChanges() {
        val images = images()
        val first = images.picture()
        assertTrue(first.png === images.picture().png)
        assertEquals(1, asked.size)
        assertFalse(first.png.contentEquals(images.picture(card.copy(room = "Hall 2")).png))
    }

    @Test fun aPhotoThatDoesNotLoadIsLeftOutAndTriedAgain() {
        val images = images()
        photosWork = false
        val without = images.picture()
        assertFalse(without.complete)
        assertEquals(0, without.image().reds())

        photosWork = true
        val with = images.picture()
        assertTrue(with.complete)
        assertTrue(with.image().reds() > 5_000)
    }

    @Test fun eachConferenceGetsItsOwnDesign() {
        val images = images()
        val pictures = listOf("droidconlondon2026", "kotlinconf2026", "devfestlyon2026", "androidmakers2026", "fosdem2026")
            .map { images.picture(conference = it).png.toList() }
        assertEquals(pictures.size, pictures.distinct().size)
    }

    @Test fun aPageGetsItsSeriesColoursAndTypeface() = runBlocking {
        val images = images()
        val look = assertNotNull(images.look(conference))
        assertNotEquals(look.light, look.dark)
        assertEquals(listOf(400, 700), look.fonts.map { it.weight }.sorted())
        assertTrue(assertNotNull(images.font(conference, look.fonts.first().sha256)).size > 10_000)
        // Only that conference's fonts, and nothing else in the store.
        assertNull(images.font("kotlinconf2026", look.fonts.first().sha256))
        assertNull(images.font(conference, "../manifest"))
        assertNull(images.look("fosdem2026"))
    }

    @Test fun onlyAPublishedCatalogIsDrawnWith() {
        // This checkout's channels aren't signed, or not by the workflow.
        val images = LinkImages(channels.toURI().toString(), store, fetcher = LocalFetcher(), refreshTimeout = 30.seconds) { null }
        assertNull(images.version())
        assertNull(runBlocking { images.look(conference) })
        assertNull(runBlocking { images.draw(conference, "1", card) })
    }

    @Test fun aServerThatDoesNotAnswerHoldsNobodyUp() {
        val images = LinkImages("https://example.com", store, TrustPolicy.AllowUnsigned, { _, _ -> awaitCancellation() }, 50.milliseconds) { null }
        assertNull(images.version())
        val failing = LinkImages("https://example.com", store, TrustPolicy.AllowUnsigned, { _, _ -> FetchResult.Failed(503, "down") }, 30.seconds) { null }
        assertNull(failing.version())
    }

    @Test fun photosAreScaledDownAndOnesTooLargeRefused() {
        val loader = PhotoLoader()
        fun size(width: Int, height: Int): Pair<Int, Int>? = loader.decode(png(width, height))?.let { it.width to it.height }
        assertEquals(80 to 80, size(80, 80))
        assertEquals(PhotoLoader.SIDE to PhotoLoader.SIDE / 2, size(2000, 1000))
        assertNull(size(6000, 5000))
        assertTrue(runCatching { loader.decode("not an image".encodeToByteArray()) }.isFailure)
    }

    private companion object {
        const val RED = 0xFFFF0000.toInt()
    }
}
