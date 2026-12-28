@file:OptIn(ExperimentalTestApi::class)

package dev.johnoreilly.confetti.livery.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.backend.DefaultApplication
import dev.johnoreilly.confetti.backend.graphql.PollCards
import dev.johnoreilly.confetti.backend.graphql.TestDataSource
import dev.johnoreilly.confetti.livery.cards.catalog.CatalogCard
import dev.johnoreilly.confetti.livery.cards.catalog.PublishedCatalog
import ee.schimke.livery.publisher.Signing
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.web.server.context.WebServerApplicationContext
import org.springframework.context.ConfigurableApplicationContext

/**
 * Cards of kinds the app has no code for ([InstalledApp], and all of src/main), on Confetti's own
 * GraphQL server and out of a signed catalog.
 */
class ServerCardsTest {
    private val place = "place-${UUID.randomUUID()}"
    private val poll = "poll-${UUID.randomUUID()}"
    private val rating = "rating-${UUID.randomUUID()}"
    private val catalog = PublishedCatalog(CatalogCard.Poll)

    private fun placePoll() {
        TestDataSource.testPolls.open(poll, "What next?", "a" to "Kotlin", "b" to "Swift")
        TestDataSource.testCards.place(place, poll, PollCards(TestDataSource.testPolls))
    }

    private fun placeRating() {
        TestDataSource.testRatings.open(rating, "How was the first day?")
        TestDataSource.testCards.place(place, rating, TestDataSource.testRatings)
    }

    private fun app(person: String?) =
        InstalledApp("http://localhost:$port/graphql", place, person, PublishedCatalog.ADDRESS, catalog, catalog.trust)

    @Test
    fun `a poll arrives, and two people see each other's votes`() = play(app("ada"), app("ben")) {
        shows(0)
        placePoll()
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        shows(1, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        tap(0, 0)
        shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
        shows(1, "What next?", "Kotlin 1", "Swift 0", "1 vote")
        tap(1, 1)
        shows(0, "What next?", "✓ Kotlin 1", "Swift 1", "2 votes")
        tap(0, 1)
        shows(0, "What next?", "Kotlin 0", "✓ Swift 2", "2 votes")
        shows(1, "What next?", "Kotlin 0", "✓ Swift 2", "2 votes")
    }

    @Test
    fun `a rating, published while the app is open, arrives beside the poll`() = play(app("ada"), app("ben")) {
        placePoll()
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        shows(1, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        picture("before")
        catalog.publish(CatalogCard.Poll, CatalogCard.Rating)
        placeRating()
        val votes = arrayOf("What next?", "Kotlin 0", "Swift 0", "0 votes")
        shows(0, *votes, "How was the first day?", "☆ ☆ ☆ ☆ ☆", "No ratings yet")
        shows(1, *votes, "How was the first day?", "☆ ☆ ☆ ☆ ☆", "No ratings yet")
        tap(0, 2 + 3)
        shows(0, *votes, "How was the first day?", "★ ★ ★ ★ ☆", "4.0 from 1 person")
        tap(1, 2 + 4)
        shows(0, *votes, "How was the first day?", "★ ★ ★ ★ ☆", "4.5 from 2 people")
        shows(1, *votes, "How was the first day?", "★ ★ ★ ★ ★", "4.5 from 2 people")
        tap(0, 0)
        tap(1, 0)
        shows(0, "What next?", "✓ Kotlin 2", "Swift 0", "2 votes", "How was the first day?", "★ ★ ★ ★ ☆", "4.5 from 2 people")
        shows(1, "What next?", "✓ Kotlin 2", "Swift 0", "2 votes", "How was the first day?", "★ ★ ★ ★ ★", "4.5 from 2 people")
        picture("after")
    }

    @Test
    fun `a kind the catalog doesn't have shows nothing, and asks for a newer catalog once`() = play(app("ada")) {
        placePoll()
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        val fetches = catalog.fetches.get()
        placeRating()
        pass(1_500)
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        assertEquals(fetches + 1, catalog.fetches.get())
    }

    @Test
    fun `a catalog with someone else's signature isn't used`() = play(app("ada")) {
        placePoll()
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        catalog.publish(CatalogCard.Poll, CatalogCard.Rating, signedWith = Signing.generate().privatePkcs8Base64)
        val fetches = catalog.fetches.get()
        placeRating()
        pass(1_500)
        assertEquals(fetches + 2, catalog.fetches.get(), "it read the catalog and the signature")
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
    }

    @Test
    fun `an answer that doesn't count says why, in the catalog's words`() {
        val ada = app("ada")
        play(ada) {
            placePoll()
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.offline = true
            tap(0, 0)
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes", "Your answer couldn't be sent")
            ada.offline = false
            tap(0, 0)
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
            TestDataSource.testPolls.close(poll)
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote · closed")
            tap(0, 1)
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote · closed", "This poll has closed")
        }
    }

    @Test
    fun `someone who isn't signed in is told to`() = play(app(null)) {
        placePoll()
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        tap(0, 0)
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes", "Sign in to answer")
    }

    @Test
    fun `an answer shows after a round trip`() {
        val ada = app("ada")
        play(ada) {
            placePoll()
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.millis = 75
            val taken = (1..10).map { time ->
                val start = System.nanoTime()
                tap(0, time % 2)
                shows(0, "What next?", *if (time % 2 == 0) arrayOf("✓ Kotlin 1", "Swift 0") else arrayOf("Kotlin 0", "✓ Swift 1"), "1 vote")
                (System.nanoTime() - start) / 1_000_000
            }
            println("A vote shows after ${taken.min()} to ${taken.max()} ms, 75 ms each way")
            assertTrue(taken.min() >= 150)
        }
    }

    private fun play(vararg apps: InstalledApp, block: ComposeUiTest.() -> Unit) = try {
        runSkikoComposeUiTest(Size(WIDTH * 2f * apps.size, 960f), Density(2f)) {
            setContent {
                Row(Modifier.fillMaxSize().background(Color.White)) { apps.forEach { Box(Modifier.width(WIDTH.dp).padding(8.dp)) { it.Screen() } } }
            }
            block()
        }
    } finally {
        apps.forEach { it.close() }
    }

    private fun ComposeUiTest.shows(app: Int, vararg texts: String) {
        try {
            waitUntil(timeoutMillis = 8_000) { texts(app) == texts.toList() }
        } catch (_: ComposeTimeoutException) {
            picture("failed")
            assertEquals(texts.toList(), texts(app))
        }
    }

    /** Lets the apps go on for [millis]. Sleeping wouldn't: their waiting is by the test's clock, which this moves on. */
    private fun ComposeUiTest.pass(millis: Long) {
        val end = System.nanoTime() + millis * 1_000_000
        waitUntil(timeoutMillis = millis * 4) { System.nanoTime() > end }
    }

    /** What [app] reads, a line at a time. Read on the UI thread, as a card can change at any time. */
    private fun ComposeUiTest.texts(app: Int): List<String> {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        return runOnUiThread {
            nodes.filter { (it.positionInRoot.x / (WIDTH * 2)).toInt() == app }
                .map { Triple(it.positionInRoot.x, it.positionInRoot.y, it.config[SemanticsProperties.Text].joinToString("").trim()) }
                .filter { (_, _, text) -> text.isNotEmpty() }
                .groupBy { (_, y, _) -> (y / 24).roundToInt() }.toSortedMap().values
                .map { line -> line.sortedBy { (x, _, _) -> x }.joinToString(" ") { it.third } }
        }
    }

    /** Taps the [index]th thing [app] has to tap, from the top left. */
    private fun ComposeUiTest.tap(app: Int, index: Int) {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = true).fetchSemanticsNodes()
        runOnUiThread {
            nodes.filter { (it.positionInRoot.x / (WIDTH * 2)).toInt() == app }
                .sortedWith(compareBy({ it.positionInRoot.y }, { it.positionInRoot.x }))[index]
                .config[SemanticsActions.OnClick].action!!.invoke()
        }
    }

    private fun ComposeUiTest.picture(name: String) {
        val file = File(System.getProperty("cards.pictures"), "$name.png").also { it.parentFile.mkdirs() }
        file.writeBytes(Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    companion object {
        private const val WIDTH = 360
        private lateinit var server: ConfigurableApplicationContext
        private val port get() = (server as WebServerApplicationContext).webServer!!.port

        /** Confetti's own server, with its test conference only. */
        @JvmStatic
        @BeforeClass
        fun start() {
            server = SpringApplicationBuilder(DefaultApplication::class.java)
                .properties("server.port=0", "server.address=127.0.0.1", "confetti.local=true")
                .run()
        }

        @JvmStatic
        @AfterClass
        fun stop() = server.close()
    }
}
