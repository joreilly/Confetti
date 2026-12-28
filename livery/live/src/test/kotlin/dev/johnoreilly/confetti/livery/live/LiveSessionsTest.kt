@file:OptIn(ExperimentalTestApi::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ApolloClientCache
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.di.commonModule
import ee.schimke.composeai.rcdata.ExperimentalRcStructuredData
import ee.schimke.livery.live.LiveData
import ee.schimke.livery.live.LiveUpdate
import java.io.File
import java.util.Collections
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** The app's own repository and Apollo cache, over a server that can be slow or gone. */
@OptIn(ExperimentalRcStructuredData::class)
class LiveSessionsTest {
    @get:Rule
    val home = TemporaryFolder()
    private val userHome = System.getProperty("user.home")
    private val conference = "live-${UUID.randomUUID()}"
    private val server = BookmarkServer(sessions = 5)
    private val scope = CoroutineScope(Dispatchers.Default)
    private lateinit var koin: Koin
    private lateinit var sessions: LiveSessions

    @Before
    fun setUp() {
        System.setProperty("user.home", home.root.path)
        koin = startKoin { modules(commonModule(), module { factory { ApolloClient.Builder().networkTransport(server) } }) }.koin
        sessions = LiveSessions(koin.get(), conference, "someone", null)
    }

    @After
    fun tearDown() {
        scope.cancel()
        koin.get<ApolloClientCache>().close()
        stopKoin()
        System.setProperty("user.home", userHome)
    }

    private val seen: MutableList<Pair<String, String?>> = Collections.synchronizedList(ArrayList())

    /** Which sessions are bookmarked in each dataset there was, and its note. */
    private fun follow() {
        scope.launch { sessions.datasets.collect { seen += it.bookmarked() to it["note"]?.jsonPrimitive?.content } }
        awaitLast("")
    }

    private fun JsonObject.bookmarked(): String =
        getValue("sessions").jsonArray.map { it.jsonObject }.filter { it.getValue("bookmarked").jsonPrimitive.content == "true" }
            .joinToString(" ") { it.getValue("id").jsonPrimitive.content }

    private fun awaitLast(bookmarked: String) = runBlocking { withTimeout(5_000) { while (seen.lastOrNull()?.first != bookmarked) delay(2) } }

    private fun settled(): List<Pair<String, String?>> = runBlocking { delay(300); seen.toList() }

    @Test
    fun `a bookmark is there before the server answers, and never flickers`() {
        follow()
        server.latency = 200
        val answer = scope.launch { sessions.toggleBookmark("s1") }
        awaitLast("s1")
        assertTrue(answer.isActive, "shown while the answer is on its way")
        runBlocking { answer.join() }
        assertEquals(listOf("" to null, "s1" to null), settled())
        assertEquals(setOf("s1"), server.bookmarks.toSet())
    }

    @Test
    fun `a bookmark the server never got goes back, with a note`() {
        follow()
        server.latency = 100
        server.down = true
        val done = runBlocking { sessions.toggleBookmark("s1") }
        assertEquals(false, done)
        val all = settled()
        assertEquals(listOf("", "s1", ""), all.map { it.first }.fold(listOf()) { last, next -> if (last.lastOrNull() == next) last else last + next })
        assertEquals("Your bookmark couldn't be saved", all.last().second)
    }

    @Test
    fun `two quick bookmarks both stay`() {
        follow()
        server.latency = 150
        val first = scope.launch { sessions.toggleBookmark("s1") }
        awaitLast("s1")
        val second = scope.launch { sessions.toggleBookmark("s3") }
        awaitLast("s1 s3")
        runBlocking { first.join(); second.join() }
        // In between, the second one can be gone for a moment when the answers come close together
        // (README.md), so only where it ends is checked.
        assertEquals("s1 s3", settled().last().first)
    }

    @Test
    fun `a tap on a star in the document reaches the server, and only its row changes`() {
        val changes = Collections.synchronizedList(ArrayList<Int>())
        val data = LiveData(LiveSessionsContract.live)
        val opened = Collections.synchronizedList(ArrayList<String>())
        val app = LiveApp(LiveSessionsContract, "app:toggle-bookmark" to { id -> sessions.toggleBookmark(id) }, "app:open-session" to { id -> opened += id }) { LiveSessionsDesign(it) }
        runSkikoComposeUiTest(Size(900f, 1200f), Density(2f)) {
            setContent {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    sessions.datasets.collect { changes += assertIs<LiveUpdate.Shown>(data.show(it)).changes.size }
                }
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { app.Slot(data) }
            }
            waitUntil(timeoutMillis = 10_000) { stars() == "☆☆☆☆☆" }
            picture("before")
            server.latency = 300
            tapStar(1)
            waitUntil(timeoutMillis = 5_000) { stars() == "☆★☆☆☆" }
            assertTrue(server.bookmarks.isEmpty(), "shown before the server has it")
            picture("tapped")
            waitUntil(timeoutMillis = 5_000) { server.bookmarks.toSet() == setOf("s1") }
            assertEquals(0, changes.first())
            assertTrue(changes.drop(1).all { it <= 1 }, "one row's one field: $changes")

            // What another device, or a refresh, brings: only through the cache.
            server.titles = server.titles.toMutableList().also { it[0] = "A new title"; it += "One more" }
            runBlocking { koin.get<ConfettiRepository>().sessionsQuery(conference, FetchPolicy.NetworkOnly).execute() }
            waitUntil(timeoutMillis = 5_000) { "A new title" in texts() && stars() == "☆★☆☆☆☆" }
            assertEquals(2, changes.last())

            server.down = true
            tapStar(2)
            waitUntil(timeoutMillis = 5_000) { stars() == "☆★★☆☆☆" }
            waitUntil(timeoutMillis = 5_000) { stars() == "☆★☆☆☆☆" && "Your bookmark couldn't be saved" in texts() }
            picture("refused")
        }
        assertTrue(opened.isEmpty(), "the star is not the row")
    }

    /** Read on the UI thread, as the list can change at any time. */
    private fun ComposeUiTest.texts(): List<String> {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        return runOnUiThread { nodes.sortedBy { it.positionInRoot.y }.map { it.config[SemanticsProperties.Text].joinToString("") } }
    }

    private fun ComposeUiTest.stars(): String = texts().filter { it == "★" || it == "☆" }.joinToString("")

    /** The [row]th of the things to tap that are as narrow as a star. */
    private fun ComposeUiTest.tapStar(row: Int) {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = true).fetchSemanticsNodes()
        runOnUiThread {
            val star = nodes.filter { it.size.width < 200 }.sortedBy { it.positionInRoot.y }[row]
            star.config[SemanticsActions.OnClick].action!!.invoke()
        }
    }

    private fun ComposeUiTest.picture(name: String) {
        val file = File(System.getProperty("live.pictures"), "$name.png").also { it.parentFile.mkdirs() }
        val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
        file.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
