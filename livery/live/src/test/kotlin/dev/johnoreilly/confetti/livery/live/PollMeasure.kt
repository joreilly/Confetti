@file:OptIn(ExperimentalTestApi::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * What each way costs a phone 75 ms from the server: bytes on its connection, not compressed, and
 * how long a tap takes to show. `-Plive.record=true` prints it.
 */
class PollMeasure {
    @Test
    fun `the data in the app against the document from the server`() {
        assumeTrue(System.getProperty("live.record").toBoolean())
        PollServer().use { server ->
            for ((way, person) in listOf<Pair<String, (Link, String) -> Person>>("app" to { l, p -> WithData("ada", l, p) }, "server" to { l, p -> WithDocument("ada", l, p) })) {
                for (options in listOf(3, 10)) {
                    val poll = "measure-$way-$options"
                    server.polls.open(poll, "What is the next talk?", *Array(options) { "o$it" to "Talk number $it" })
                    val ada = person(Link(server.port, millis = 75), poll)
                    runSkikoComposeUiTest(Size(720f, 1500f), Density(2f)) {
                        val from = System.nanoTime()
                        setContent { ada.Card() }
                        until { "0 votes" in texts(0) }
                        println("$way, $options options: first shown after ${since(from)} ms, ${ada.link.bytes()}")
                        settle(ada)
                        val others = (1..5).map { n ->
                            ada.link.counted {
                                server.polls.vote(poll, "o1", "other$n")
                                until { (if (n == 1) "1 vote" else "$n votes") in texts(0) }
                                settle(ada)
                            }
                        }
                        println("$way, $options options: somebody's vote ${others.last()}")
                        for (n in 0..4) {
                            var shown = 0L
                            val cost = ada.link.counted {
                                val tapped = System.nanoTime()
                                tap(0, choice = if (n % 2 == 0) 0 else 2)
                                until { texts(0)[if (n % 2 == 0) 1 else 3].startsWith("✓") }
                                shown = since(tapped)
                                settle(ada)
                            }
                            if (n > 0) println("$way, $options options: own vote shown after $shown ms, $cost")
                        }
                    }
                    ada.close()
                    ada.link.close()
                }
            }
        }
    }

    private fun since(nanos: Long) = (System.nanoTime() - nanos) / 1_000_000

    private fun Link.bytes() = "${up.get()} B up, ${down.get()} B down"

    private fun Link.counted(what: () -> Unit): String {
        val (up, down) = up.get() to down.get()
        what()
        return "${this.up.get() - up} B up, ${this.down.get() - down} B down"
    }

    private fun ComposeUiTest.until(what: () -> Boolean) = waitUntil(timeoutMillis = 10_000) { what() }

    /** Until nothing has come or gone for a while. */
    private fun ComposeUiTest.settle(person: Person) {
        var last = ""
        var quiet = 0
        while (quiet < 5) {
            waitForIdle()
            Thread.sleep(60)
            val now = person.link.bytes()
            if (now == last) quiet++ else quiet = 0
            last = now
        }
    }
}
