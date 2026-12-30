package dev.johnoreilly.confetti.wear.app

import android.app.Application
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runAndroidComposeUiTest
import androidx.test.core.app.ApplicationProvider
import com.apollographql.cache.normalized.sql.ApolloInitializer
import de.infix.testBalloon.framework.core.Test
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.TestFixture
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.shared.TestElementName
import de.infix.testBalloon.framework.shared.TestRegistering
import de.infix.testBalloon.integration.robolectric.robolectric
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.testing.AppKoin
import dev.johnoreilly.confetti.testing.FakeServer
import dev.johnoreilly.confetti.wear.MainActivity
import dev.johnoreilly.confetti.wear.navigation.WearAppComponent
import dev.johnoreilly.confetti.wear.di.appModule
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

/** How Robolectric runs the tests that launch the watch app. Their fixture starts Koin, not the application. */
fun wearApp() = TestConfig.robolectric {
    application = Application::class
    sdk = 30
}

/** The watch app with [conference] chosen, or none, and [server] in place of Confetti's, in a `koinFixture`. */
class AppFixture(conference: String? = null) : AutoCloseable {
    val server = FakeServer().apply {
        // The previews' conferences have no time zone, which the app needs.
        conferences = TestFixtures.conferences.map { it.copy(timezone = "Europe/Amsterdam") }
    }

    /** The app's screen and its navigation, once an [appTest] has launched it. */
    lateinit var compose: ComposeUiTest
    lateinit var appComponent: WearAppComponent

    init {
        startKoin {
            androidLogger()
            androidContext(ApplicationProvider.getApplicationContext())
            modules(commonModule(), appModule, server.module())
        }
        ApolloInitializer().create(ApplicationProvider.getApplicationContext())
        if (conference != null) runBlocking { AppKoin.get<AppSettings>().setConference(conference) }
    }

    override fun close() = server.close()
}

/** A test that launches the app. */
@OptIn(ExperimentalTestApi::class)
@TestRegistering
fun TestFixture.Scope<suspend AppFixture.(Test.ExecutionScope) -> Unit>.appTest(
    @TestElementName name: String,
    testConfig: TestConfig = TestConfig,
    action: suspend AppFixture.() -> Unit,
) = test(name, TestConfig.testScope(isEnabled = false).chainedWith(testConfig)) {
    // The v2 environment never gets past launching the activity here: Robolectric's frames keep it busy.
    @Suppress("DEPRECATION")
    runAndroidComposeUiTest<MainActivity> {
        compose = this
        appComponent = activity!!.appComponent
        action()
    }
}
