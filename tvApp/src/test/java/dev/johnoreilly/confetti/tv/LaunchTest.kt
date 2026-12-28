package dev.johnoreilly.confetti.tv

import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens the app with its real [TvApplication], with its real dependency graph. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LaunchTest {
    @Test
    fun opensWithTheTvsOwnCards() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val activity = controller.setup().get()

            assertFalse(activity.isFinishing)
            // Livery is off until Remote Config turns it on.
            assertSame(NativeTvComponents, activity.graph<TvGraph>().tvComponents)
        }
    }
}
