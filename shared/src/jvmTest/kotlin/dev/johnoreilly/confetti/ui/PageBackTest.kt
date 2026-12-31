@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.johnoreilly.confetti.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.mainDispatcher
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.decompose.ConferencePage
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Lifecycles insist on the main thread, which here is whichever draws the frames.
val PageBackTest by testSuite(testConfig = TestConfig.mainDispatcher(Dispatchers.Unconfined)) {
    testFixture { PageBackFixture() } asContextForEach {
        test("a swipe shrinks a page into the item it grew from") {
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            assertEquals(LIST, colorAt(100, 150))
            back.backCompleted()
            settle()
            assertList()
        }

        test("a swipe moves a page that nothing grew into as the platform does, which on desktop is not at all") {
            open(LINKED)
            swipe(0.3f, 0.6f, 0.9f)
            assertEquals(SIZE, pageBottom())
            back.backCompleted()
            settle()
            assertList()
        }

        test("a page opened from another page is not shrunk, though an item of the first page is its own") {
            open(LINKED)
            open(ITEM)
            swipe(0.3f, 0.6f, 0.9f)
            assertEquals(SIZE, pageBottom())
        }

        test("a cancelled swipe grows the page back rather than jumping") {
            open(ITEM)
            val before = frame
            swipe(0.3f, 0.6f, 0.9f)
            back.backCancelled()
            val bottoms = List(80) {
                frames(1)
                pageBottom()
            }
            assertEquals(bottoms.sorted(), bottoms)
            assertTrue(bottoms.count { it in 45..195 } >= 4, "$bottoms")
            assertContentEquals(before.readPixels(), frame.readPixels())
        }
    }
}

/** A list and the pages opened from it, drawn as the app does, frame by frame. */
private class PageBackFixture : AutoCloseable {
    val back = DirectNavigationEventInput()
    var frame = Bitmap()
        private set
    private var time = 0L
    private val pages = mutableStateListOf<ConferencePage>(ConferencePage.Search)
    private val owner = object : LifecycleOwner, ViewModelStoreOwner, NavigationEventDispatcherOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val viewModelStore = ViewModelStore()
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(back) }
    }

    private val scene = ImageComposeScene(width = SIZE, height = SIZE, density = Density(1f)) {
        CompositionLocalProvider(
            LocalLifecycleOwner provides owner,
            LocalViewModelStoreOwner provides owner,
            LocalNavigationEventDispatcherOwner provides owner,
        ) {
            val grownPages = remember { GrownPages() }
            SharedTransitionLayout {
                AppNavDisplay(
                    backStack = pages,
                    onBack = { pages.removeAt(pages.lastIndex) },
                    metadata = { it.transitionMetadata(grownPages, pages) },
                ) { page ->
                    val visibility = LocalNavAnimatedContentScope.current
                    val transition = remember(visibility, page) {
                        PageTransition(this, visibility, onGrown = { grownPages.onGrown(page, pages) })
                    }
                    CompositionLocalProvider(LocalPageTransition provides transition) {
                        if (page == ConferencePage.Search) {
                            Box(Modifier.fillMaxSize().background(Color(LIST))) {
                                Box(Modifier.size(200.dp, 40.dp).growsInto(ITEM).background(Color(CARD)))
                            }
                        } else {
                            Box(Modifier.grownFromItem(page).fillMaxSize().background(Color(PAGE)))
                        }
                    }
                }
            }
        }
    }

    init {
        frames(2)
    }

    fun open(page: ConferencePage) {
        pages += page
        settle()
    }

    fun swipe(vararg progress: Float) {
        back.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, 0f))
        for (p in progress) {
            back.backProgressed(NavigationEvent(NavigationEvent.EDGE_LEFT, p))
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

    fun assertList() {
        assertEquals(CARD, colorAt(100, 20))
        assertEquals(LIST, colorAt(100, 150))
    }

    override fun close() {
        scene.close()
        owner.viewModelStore.clear()
    }
}

private const val SIZE = 200
private val ITEM = ConferencePage.Session("an item's page")
private val LINKED = ConferencePage.Session("a linked page")
private const val LIST = 0xFF0000FF.toInt()
private const val CARD = 0xFF00FF00.toInt()
private const val PAGE = 0xFFFF0000.toInt()
