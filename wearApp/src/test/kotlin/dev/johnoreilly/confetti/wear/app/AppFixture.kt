package dev.johnoreilly.confetti.wear.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.apollographql.cache.normalized.sql.ApolloInitializer
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.integration.robolectric.robolectric
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.wear.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin

/** How Robolectric runs the tests that launch the watch app. */
fun wearApp() = TestConfig.robolectric {
    application = KoinTestApp::class
    sdk = 30
}

/** The watch app, launched with [conference] chosen, or none. */
class AppFixture(private val conference: String? = null) : JUnit4RulesContext() {
    private val setUp = rule(object : ExternalResource() {
        override fun before() {
            ApolloInitializer().create(ApplicationProvider.getApplicationContext())
            if (conference != null) runBlocking { appSettings.setConference(conference) }
        }

        override fun after() = stopKoin()
    })

    // The v2 rule never gets past launching the activity here: Robolectric's frames keep it busy.
    @Suppress("DEPRECATION")
    val rule = rule(createAndroidComposeRule(MainActivity::class.java))

    val appSettings: AppSettings by lazy { GlobalContext.get().get() }
}
