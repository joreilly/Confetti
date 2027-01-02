@file:OptIn(ExperimentalDecomposeApi::class)

package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.Child
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.backhandler.BackEvent
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.decompose.ConferencePage
import org.jetbrains.skia.Bitmap
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

val PageBackTest by testSuite {
    testFixture { PageBackFixture() } asContextForEach {
        test("a swipe shrinks a page into the item it grew from") {
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            assertEquals(LIST, colorAt(100, 150))
            back.back()
            settle()
            assertList()
        }

        test("a swipe moves a page that nothing grew into as Material does") {
            open(LINKED)
            swipe(0.3f, 0.6f, 0.9f)
            assertMovedAsACard()
            back.back()
            settle()
            assertList()
        }

        test("a page opened from another page moves as Material does, though an item of the first page is its own") {
            open(LINKED)
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            assertMovedAsACard()
        }

        test("a photo on both pages stays on the page behind while a swipe moves the one on top") {
            open(LINKED)
            swipe(0.3f, 0.6f, 0.9f)
            // Behind the card, darkened: at the very edge of the list's photo, which the card leaves free.
            assertNotEquals(LIST, colorAt(1, 100))
            assertEquals(0, blue(colorAt(1, 100)))
        }

        for (opened in listOf(ITEM, LINKED)) {
            test("a cancelled swipe leaves the page as it was: $opened") {
                open(opened)
                val before = frame
                swipe(0.3f, 0.6f, 0.9f)
                back.cancelPredictiveBack()
                settle()
                assertContentEquals(before.readPixels(), frame.readPixels())
            }
        }

        test("a cancelled swipe grows the page back rather than jumping") {
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            back.cancelPredictiveBack()
            val bottoms = List(40) {
                frames(1)
                pageBottom()
            }
            assertEquals(bottoms.sorted(), bottoms)
            assertTrue(bottoms.count { it in 45..195 } >= 5, "$bottoms")
            assertEquals(SIZE, bottoms.last())
        }

        test("a swipe can start again while a cancelled one eases back") {
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            back.cancelPredictiveBack()
            frames(4)
            swipe(0.6f, 0.9f)
            settle()
            assertEquals(LIST, colorAt(100, 150))
            back.back()
            settle()
            assertList()
        }

        test("a cancelled swipe on a page doesn't stop a later page from shrinking into it") {
            open(LIST_PAGE_2)
            swipe(0.3f, 0.6f, 0.9f)
            back.cancelPredictiveBack()
            settle()
            open(ITEM)
            back.back()
            frames(8)
            assertTrue(pageBottom() in 45..195, "${pageBottom()}")
        }
    }
}

private class PageBackFixture : AutoCloseable {
    val back = BackDispatcher()
    private var time = 0L
    var frame = Bitmap()
        private set
    private val stack = MutableValue(ChildStack(created(LIST_PAGE)))

    private val scene = ImageComposeScene(width = SIZE, height = SIZE, density = Density(1f)) {
        GrowingPages(
            stack = stack.subscribeAsState().value,
            animation = { pageBack, scope ->
                gestureBackAnimation(back, ::pop, growsFromItem = { !it.startsWith(LIST_PAGE) }, pageBack, scope)
            },
        ) { page ->
            if (page.startsWith(LIST_PAGE)) {
                Box(Modifier.fillMaxSize().background(Color(LIST))) {
                    Box(Modifier.size(200.dp, 40.dp).growsInto(ConferencePage.Session(ITEM)).background(Color(CARD)))
                    Photo(Modifier.offset(y = 80.dp))
                }
            } else {
                Box(Modifier.grownFromItem(ConferencePage.Session(page)).fillMaxSize().background(Color(PAGE))) {
                    if (page == LINKED) Photo(Modifier.offset(y = 20.dp))
                }
            }
        }
    }

    fun open(page: String) {
        stack.value = ChildStack(active = created(page), backStack = stack.value.items)
        settle()
    }

    private fun pop() {
        stack.value = ChildStack(active = stack.value.backStack.last(), backStack = stack.value.backStack.dropLast(1))
    }

    fun swipe(vararg progress: Float) {
        back.startPredictiveBack(BackEvent(0f, BackEvent.SwipeEdge.LEFT, 0f, 100f))
        for (p in progress) {
            back.progressPredictiveBack(BackEvent(p, BackEvent.SwipeEdge.LEFT, 100 * p, 100f))
            frames(3)
        }
    }

    fun frames(count: Int) = repeat(count) {
        time += 16_000_000
        frame = Bitmap.makeFromImage(scene.render(time))
    }

    fun settle() = frames(80)
    fun colorAt(x: Int, y: Int): Int = frame.getColor(x, y)

    /** Where the page on top ends, going down the middle from the bottom of the item. */
    fun pageBottom(): Int = (40 until SIZE).firstOrNull { colorAt(100, it) and 0xFF0000 == 0 } ?: SIZE

    /** The page is a smaller card, and the one behind it shows around it. */
    fun assertMovedAsACard() {
        assertEquals(PAGE, colorAt(100, 150))
        assertNotEquals(PAGE, colorAt(1, 150))
        assertNotEquals(PAGE, colorAt(100, SIZE - 1))
    }

    fun assertList() {
        assertEquals(CARD, colorAt(100, 20))
        assertEquals(LIST, colorAt(100, 150))
    }

    override fun close() = scene.close()
}

@Composable
private fun Photo(modifier: Modifier) =
    Box(modifier.sharedSpeakerPhoto("speaker").size(40.dp).background(Color(CARD)))

private fun created(page: String) = Child.Created(configuration = page, instance = page, key = page)

private fun blue(color: Int) = color and 0xFF

private const val SIZE = 200
private const val LIST_PAGE = "list"
private const val LIST_PAGE_2 = "list 2"
private const val ITEM = "an item's page"
private const val LINKED = "a linked page"
private const val LIST = 0xFF0000FF.toInt()
private const val CARD = 0xFF00FF00.toInt()
private const val PAGE = 0xFFFF0000.toInt()
