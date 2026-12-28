package dev.johnoreilly.confetti.wear.app

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.apollographql.cache.normalized.sql.ApolloInitializer
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.integration.robolectric.robolectric
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.wear.MainActivity
import dev.johnoreilly.confetti.wear.di.WearGraph
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** How Robolectric runs the tests that launch the watch app. */
fun wearApp() = TestConfig.robolectric {
    application = WearTestApp::class
    sdk = 30
}

/** The watch app, launched with [conference] chosen, or none. */
class AppFixture(private val conference: String? = null) : JUnit4RulesContext() {
    private val setUp = rule(object : ExternalResource() {
        override fun before() {
            ApolloInitializer().create(ApplicationProvider.getApplicationContext())
            if (conference != null) runBlocking { appSettings.setConference(conference) }
        }
    })

    // The v2 rule never gets past launching the activity here: Robolectric's frames keep it busy.
    @Suppress("DEPRECATION")
    val rule = rule(createAndroidComposeRule(MainActivity::class.java))

    val graph: WearGraph by lazy { ApplicationProvider.getApplicationContext<Context>().graph() }

    val appSettings: AppSettings by lazy { graph.appSettings }
}
