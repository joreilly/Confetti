package dev.johnoreilly.confetti.tv

import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import dev.johnoreilly.confetti.tv.ui.TvComponents
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.android.get
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens the app with its real [TvApplication], so a dependency missing from Koin fails here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LaunchTest {
    @After
    fun stop() = stopKoin()

    @Test
    fun opensWithTheTvsOwnCards() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val activity = controller.setup().get()

            assertFalse(activity.isFinishing)
            // Livery is off until Remote Config turns it on.
            assertSame(NativeTvComponents, activity.get<TvComponents>())
        }
    }
}
