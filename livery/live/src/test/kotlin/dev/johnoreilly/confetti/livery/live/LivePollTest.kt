@file:OptIn(ExperimentalTestApi::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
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
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test

/**
 * One poll on Confetti's own server, over HTTP and WebSockets, in the two ways a card can have its
 * data: the app gives it ([WithData]), or the server writes it in and streams the document ([WithDocument]).
 */
class LivePollTest {
    private val poll = "poll-${UUID.randomUUID()}"

    init {
        server.polls.open(poll, "What next?", "a" to "Kotlin", "b" to "Swift")
    }

    private val inTheApp = { link: Link, name: String -> WithData(name, link, poll) }
    private val askingAgain = { link: Link, name: String -> WithData(name, link, poll, every = 100.milliseconds) }
    private val onTheServer = { link: Link, name: String -> WithDocument(name, link, poll) }

    @Test
    fun `with the data in the app, two people see each other's votes`() = twoVote(inTheApp, inTheApp)

    @Test
    fun `with the data in the app and no subscription, two people see each other's votes`() = twoVote(askingAgain, askingAgain)

    @Test
    fun `with the data on the server, two people see each other's votes`() = twoVote(onTheServer, onTheServer)

    @Test
    fun `someone with the data and someone with the document share a poll`() = twoVote(inTheApp, onTheServer)

    private fun twoVote(first: (Link, String) -> Person, second: (Link, String) -> Person) = play(first(link(), "ada"), second(link(), "ben")) {
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        shows(1, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        tap(0, choice = 0)
        shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
        shows(1, "What next?", "Kotlin 1", "Swift 0", "1 vote")
        tap(1, choice = 1)
        shows(0, "What next?", "✓ Kotlin 1", "Swift 1", "2 votes")
        shows(1, "What next?", "Kotlin 1", "✓ Swift 1", "2 votes")
        // Another answer is instead of the first, not beside it.
        tap(0, choice = 1)
        shows(0, "What next?", "Kotlin 0", "✓ Swift 2", "2 votes")
        shows(1, "What next?", "Kotlin 0", "✓ Swift 2", "2 votes")
    }

    @Test
    fun `with the data in the app, a vote after closing goes back, with the reason`() = closed(inTheApp)

    @Test
    fun `with the data on the server, a vote after closing shows the reason`() = closed(onTheServer)

    private fun closed(person: (Link, String) -> Person) = play(person(link(), "ada")) {
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
        server.polls.close(poll)
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes · closed")
        tap(0, choice = 0)
        shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes · closed", "This poll has closed")
    }

    @Test
    fun `a vote shows at once, over what others vote meanwhile, and settles without a step back`() {
        val ada = inTheApp(link(), "ada")
        play(ada) {
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.link.millis = 400
            tap(0, choice = 0)
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
            assertEquals(0, server.polls.poll(poll, null)!!.options.sumOf { it.votes }, "the server has yet to hear of it")
            // Both are on their way to this phone before the answer is.
            server.polls.vote(poll, "a", "cleo")
            server.polls.vote(poll, "b", "dev")
            val seen = LinkedHashSet<List<String>>()
            waitUntil(timeoutMillis = 10_000) {
                seen += texts(0)
                server.polls.poll(poll, null)!!.options.sumOf { it.votes } == 3 && seen.last()[3] == "3 votes"
            }
            repeat(100) { waitForIdle(); Thread.sleep(10); seen += texts(0) }
            // Never fewer votes than before, and never one counted twice.
            assertEquals(seen.map { it[3].substringBefore(' ').toInt() }.sorted(), seen.map { it[3].substringBefore(' ').toInt() })
            assertEquals(listOf("What next?", "✓ Kotlin 2", "Swift 1", "3 votes"), seen.last())
        }
    }

    @Test
    fun `the last of several quick taps is the vote`() {
        val ada = inTheApp(link(), "ada")
        play(ada) {
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.link.millis = 50
            repeat(5) { tap(0, choice = it % 2) }
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
            waitUntil(timeoutMillis = 10_000) { server.polls.poll(poll, "ada")!!.myVote == "a" }
            Thread.sleep(300)
            shows(0, "What next?", "✓ Kotlin 1", "Swift 0", "1 vote")
            assertEquals("a", server.polls.poll(poll, "ada")!!.myVote)
        }
    }

    @Test
    fun `with the data in the app, a phone that was away catches up`() {
        val ada = inTheApp(link(), "ada")
        play(ada) {
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.link.broken = true
            server.polls.vote(poll, "b", "ben")
            tap(0, choice = 0)
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes", "Your vote couldn't be sent")
            ada.link.broken = false
            shows(0, "What next?", "Kotlin 0", "Swift 1", "1 vote", "Your vote couldn't be sent")
        }
    }

    @Test
    fun `with the data on the server, a phone that was away catches up`() {
        val ada = onTheServer(link(), "ada")
        play(ada) {
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.link.broken = true
            server.polls.vote(poll, "b", "ben")
            Thread.sleep(300)
            shows(0, "What next?", "Kotlin 0", "Swift 0", "0 votes")
            ada.link.broken = false
            shows(0, "What next?", "Kotlin 0", "Swift 1", "1 vote")
        }
    }

    private fun link() = Link(server.port)

    private fun play(vararg people: Person, block: ComposeUiTest.() -> Unit) = try {
        runSkikoComposeUiTest(Size(WIDTH * 2f * people.size, 660f), Density(2f)) {
            setContent { Row { people.forEach { Box(Modifier.width(WIDTH.dp)) { it.Card() } } } }
            block()
        }
    } finally {
        people.forEach { it.close(); it.link.close() }
    }

    private fun ComposeUiTest.shows(person: Int, vararg texts: String) {
        try {
            waitUntil(timeoutMillis = 8_000) { texts(person) == texts.toList() }
        } catch (_: ComposeTimeoutException) {
            picture("failed")
            assertEquals(texts.toList(), texts(person))
        }
    }

    companion object {
        private lateinit var server: PollServer

        @JvmStatic
        @BeforeClass
        fun start() {
            server = PollServer()
        }

        @JvmStatic
        @AfterClass
        fun stop() = server.close()
    }
}

internal const val WIDTH = 360

/** What [person]'s card reads, a line at a time. Read on the UI thread, as a card can change at any time. */
internal fun ComposeUiTest.texts(person: Int): List<String> {
    val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
    return runOnUiThread {
        nodes.filter { (it.positionInRoot.x / (WIDTH * 2)).toInt() == person }
            .map { Triple(it.positionInRoot.x, it.positionInRoot.y, it.config[SemanticsProperties.Text].joinToString("").trim()) }
            .filter { (_, _, text) -> text.isNotEmpty() }
            .groupBy { (_, y, _) -> (y / 24).roundToInt() }.toSortedMap().values
            .map { line -> line.sortedBy { (x, _, _) -> x }.joinToString(" ") { it.third } }
    }
}

internal fun ComposeUiTest.tap(person: Int, choice: Int) {
    val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = true).fetchSemanticsNodes()
    runOnUiThread {
        val row = nodes.filter { (it.positionInRoot.x / (WIDTH * 2)).toInt() == person }.sortedBy { it.positionInRoot.y }[choice]
        row.config[SemanticsActions.OnClick].action!!.invoke()
    }
}

internal fun ComposeUiTest.picture(name: String) {
    val file = File(System.getProperty("live.pictures"), "$name.png").also { it.parentFile.mkdirs() }
    file.writeBytes(Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
}
