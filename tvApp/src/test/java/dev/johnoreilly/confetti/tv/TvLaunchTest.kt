package dev.johnoreilly.confetti.tv

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The TV app starts: its activity finds everything it draws with in the app's graph. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TvApplication::class)
class TvLaunchTest {
    @Test fun activityStarts() {
        Robolectric.buildActivity(MainActivity::class.java).use { it.setup() }
    }
}
