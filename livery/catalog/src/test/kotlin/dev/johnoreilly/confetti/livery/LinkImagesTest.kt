package dev.johnoreilly.confetti.livery

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LinkImagesTest {
    private val channels = File(requireNotNull(System.getProperty("livery.channels")) { "run through Gradle" })
    private val out = createTempDirectory("link-images").toFile()
    private val today = LocalDate.of(2026, 12, 23)

    private val photo = "https://example.com/red.png"
    private val red = ByteArrayOutputStream().also { bytes ->
        val image = BufferedImage(80, 80, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 80) for (y in 0 until 80) image.setRGB(x, y, RED)
        ImageIO.write(image, "png", bytes)
    }.toByteArray()

    /** A server whose answers a test changes. */
    private inner class Server : LinkSource {
        var conferences = listOf(conference("droidconlondon2026", LocalDate.of(2026, 12, 11)))
        var sessions = listOf(LinkSession("1", card), LinkSession("a/b?c", card.copy(title = "Another talk")))
        var photosWork = true

        override fun conferences() = conferences
        override fun sessions(conference: LinkConference) = sessions
        override fun photo(url: String) = red.takeIf { photosWork }
    }

    private val card = SessionLinkCard("droidcon London 2026", "Building adaptive apps", "Thu 10 Dec, 10:30–11:10", "Hall 1", listOf("Jane Doe"), listOf(photo))
    private val server = Server()

    private fun conference(id: String, lastDay: LocalDate) = LinkConference(id, id, listOf(lastDay.minusDays(1), lastDay))
    // A new one each time: a run starts with nothing remembered.
    private fun update() = LinkImages(channels, server).update(out, today)
    private fun index(conference: String = "droidconlondon2026"): JsonObject =
        Json.parseToJsonElement(out.resolve("$conference/index.json").readText()).jsonObject
    private fun file(session: String) = index().getValue("images").jsonObject.getValue(session).jsonPrimitive.content
    private fun picture(session: String) = ImageIO.read(out.resolve("droidconlondon2026/${file(session)}"))
    private fun BufferedImage.count(color: Int) = (0 until width).sumOf { x -> (0 until height).count { y -> getRGB(x, y) == color } }

    @AfterTest fun cleanUp() { out.deleteRecursively() }

    @Test fun drawsEachSessionAtTheSizeItsPageSays() {
        assertEquals(2, update())
        assertEquals(setOf("1", "a/b?c"), index().getValue("images").jsonObject.keys)
        val image = picture("1")
        assertEquals(1200 to 630, image.width to image.height)
        assertEquals("1200" to "630", index()["width"].toString() to index()["height"].toString())
        assertTrue(image.count(RED) > 5_000, "the speaker's photo is in it")
    }

    @Test fun drawsOnlyWhatChangedAndKeepsTheOldPictureOneMoreRun() {
        update()
        val before = file("1")
        val other = file("a/b?c")
        assertEquals(0, update())

        server.sessions = listOf(LinkSession("1", card.copy(room = "Hall 2")), server.sessions[1])
        assertEquals(1, update())
        assertNotEquals(before, file("1"))
        assertEquals(other, file("a/b?c"))
        assertTrue(out.resolve("droidconlondon2026/$before").isFile)

        assertEquals(0, update())
        assertFalse(out.resolve("droidconlondon2026/$before").exists())
    }

    @Test fun aPhotoThatDoesNotLoadIsLeftOutAndTriedAgain() {
        server.photosWork = false
        update()
        assertEquals(0, picture("1").count(RED))
        assertEquals(0, update())

        server.photosWork = true
        assertEquals(2, update())
        assertTrue(picture("1").count(RED) > 5_000)
    }

    @Test fun onlyConferencesPeopleStillShareAreKept() {
        server.conferences = listOf(
            conference("droidconlondon2026", today.minusDays(LinkImages.KEPT_DAYS)),
            conference("kotlinconf2027", today.plusDays(200)),
            conference("devfestlyon2026", today.minusDays(LinkImages.KEPT_DAYS + 1)),
        )
        out.resolve("devfestlyon2026").mkdirs()
        out.resolve("devfestlyon2026/index.json").writeText("{}")
        update()
        assertEquals(setOf("droidconlondon2026", "kotlinconf2027"), out.list()!!.toSet())
    }

    @Test fun aServerThatListsNothingChangesNothing() {
        update()
        server.conferences = emptyList()
        assertFailsWith<IllegalStateException> { update() }
        assertTrue(out.resolve("droidconlondon2026/index.json").isFile)
    }

    @Test fun eachConferenceGetsItsOwnDesign() {
        val images = LinkImages(channels, server)
        fun design(conference: String) = images.select(conference, "1").designId
        assertEquals("droidcon-session-link", design("droidconlondon2026"))
        assertEquals("kotlinconf-session-link", design("kotlinconf2026"))
        assertEquals("devfest-session-link", design("devfestlyon2026"))
        assertEquals("androidmakers-session-link", design("androidmakers2026"))
        assertEquals("confetti-session-link", design("fosdem2026"))
    }

    @Test fun nothingRunsPastTheBottomEdge() {
        // Every input at its limit: the speakers' photos, the last thing drawn, are whole.
        val c = SessionLinkContract
        AllDesigns.filter { it.contract == c }.forEach { design ->
            val image = ImageIO.read(render(capture(design, design.templates.single()), c.data(c.examples.getValue("long"))).inputStream())
            // The placeholder photo is two colours, its second the shoulders at the bottom.
            val rows = (0 until image.height).filter { y -> (0 until image.width / 3).any { x -> image.getRGB(x, y) == PreviewImages.BACKGROUND.toInt() } }
            assertTrue(rows.isNotEmpty() && rows.last() < image.height - 30, "${design.id}: photos end at ${rows.lastOrNull()}")
        }
    }

    @Test fun theTimeReadsAsOnTheSessionPage() {
        assertEquals("Thu 9 Apr, 09:05–10:00", linkTime(LocalDateTime.of(2026, 4, 9, 9, 5), LocalDateTime.of(2026, 4, 9, 10, 0)))
    }

    private companion object {
        const val RED = 0xFFFF0000.toInt()
    }
}
