@file:OptIn(ExperimentalTestApi::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Two people and one poll, one with each way, on slow connections. `-Plive.record=true` films it, with ffmpeg. */
class PollRecording {
    private var says by mutableStateOf("")
    private var touched by mutableStateOf<Pair<Int, Int>?>(null)

    @Test
    fun `two people vote`() {
        assumeTrue(System.getProperty("live.record").toBoolean())
        PollServer().use { server ->
            val poll = "recording"
            server.polls.open(poll, "What is the next talk?", "kmp" to "Kotlin Multiplatform", "compose" to "Compose", "graphql" to "GraphQL")
            repeat(5) { server.polls.vote(poll, listOf("kmp", "compose", "graphql", "kmp", "compose")[it], "early$it") }
            val people = listOf(WithData("ada", Link(server.port, millis = 300), poll), WithDocument("ben", Link(server.port, millis = 300), poll))
            runSkikoComposeUiTest(Size(2f * 2 * WIDTH, 2f * HEIGHT), Density(2f)) {
                setContent {
                    Column(Modifier.fillMaxSize().background(Color.White)) {
                        Row(Modifier.height(64.dp)) {
                            Heading("Ada: the app has the data", "GraphQL through Apollo, and a Livery card")
                            Heading("Ben: the server has the data", "A plain document, streamed")
                        }
                        Box(Modifier.height(330.dp)) {
                            Row { people.forEach { Box(Modifier.width(WIDTH.dp)) { it.Card() } } }
                            touched?.let { (person, choice) ->
                                Box(Modifier.offset((WIDTH * person + 220).dp, (54 + 56 * choice).dp).size(36.dp).background(Color(0x406750A4), CircleShape).border(2.dp, Color(0xFF6750A4), CircleShape))
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { BasicText(says, style = TextStyle(fontSize = 15.sp, color = Color(0xFF49454F))) }
                    }
                }
                waitUntil(timeoutMillis = 10_000) { texts(0).any { "5 votes" in it } && texts(1).any { "5 votes" in it } }
                Film(File(System.getProperty("live.pictures"), "poll.mp4")).use { film ->
                    says = "Both are 0.6 seconds from Confetti's server and back."
                    film.roll(this, 1800)
                    says = "Ada votes. It shows at once, and Ben sees it when the server has it."
                    touch(film, 0, 2)
                    film.roll(this, 2200)
                    says = "Ben votes. A plain document shows nothing until the server answers."
                    touch(film, 1, 2)
                    film.roll(this, 2200)
                    says = "Ada votes for something else while others vote."
                    touch(film, 0, 1)
                    repeat(6) {
                        server.polls.vote(poll, listOf("graphql", "kmp", "compose")[it % 3], "crowd$it")
                        film.roll(this, 250)
                    }
                    film.roll(this, 1000)
                    says = "Ada votes just as the poll closes. The vote goes back, with the reason."
                    server.polls.close(poll)
                    touch(film, 0, 0)
                    film.roll(this, 2600)
                    says = "The same for Ben: the server says why."
                    touch(film, 1, 0)
                    film.roll(this, 2600)
                }
                picture("poll")
            }
            people.forEach { it.close(); it.link.close() }
        }
    }

    @Composable
    private fun Heading(title: String, how: String) = Column(Modifier.width(WIDTH.dp).padding(start = 16.dp, top = 12.dp)) {
        BasicText(title, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6750A4)))
        BasicText(how, style = TextStyle(fontSize = 13.sp, color = Color(0xFF49454F)))
    }

    private fun ComposeUiTest.touch(film: Film, person: Int, choice: Int) {
        touched = person to choice
        film.roll(this, 150)
        tap(person, choice)
        film.roll(this, 200)
        touched = null
    }

    /** What is on screen, at the rate it really changes. */
    private class Film(file: File) : AutoCloseable {
        private val ffmpeg = file.parentFile.mkdirs().let {
            ProcessBuilder(
                "ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${4 * WIDTH}x${2 * HEIGHT}", "-r", "$RATE", "-i", "-",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20", "-movflags", "+faststart", file.path,
            ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        }
        private var began = 0L
        private var frames = 0L

        fun roll(test: ComposeUiTest, millis: Long) = with(test) {
            val until = System.nanoTime() + millis * 1_000_000
            if (began == 0L) began = System.nanoTime()
            while (System.nanoTime() < until) {
                waitForIdle()
                val pixels = onRoot().captureToImage().asSkiaBitmap().readPixels()!!
                val due = (System.nanoTime() - began) * RATE / 1_000_000_000
                while (frames <= due) {
                    ffmpeg.outputStream.write(pixels)
                    frames++
                }
            }
        }

        override fun close() {
            ffmpeg.outputStream.close()
            check(ffmpeg.waitFor() == 0)
        }
    }

    private companion object {
        const val HEIGHT = 440
        const val RATE = 25
    }
}
