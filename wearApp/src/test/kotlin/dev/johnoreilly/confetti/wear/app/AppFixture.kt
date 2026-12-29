package dev.johnoreilly.confetti.wear.app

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
import dev.johnoreilly.confetti.testing.AppKoin
import dev.johnoreilly.confetti.wear.MainActivity
import dev.johnoreilly.confetti.wear.navigation.WearAppComponent
import kotlinx.coroutines.runBlocking

/** How Robolectric runs the tests that launch the watch app. */
fun wearApp() = TestConfig.robolectric {
    application = KoinTestApp::class
    sdk = 30
}

/** The watch app with [conference] chosen, or none, in a `koinFixture`: [KoinTestApp] starts Koin for each test. */
class AppFixture(conference: String? = null) {
    init {
        ApolloInitializer().create(ApplicationProvider.getApplicationContext())
        if (conference != null) runBlocking { AppKoin.get<AppSettings>().setConference(conference) }
    }
}

/** A test that launches the app, whose navigation is the action's parameter. */
@OptIn(ExperimentalTestApi::class)
@TestRegistering
fun TestFixture.Scope<suspend AppFixture.(Test.ExecutionScope) -> Unit>.appTest(
    @TestElementName name: String,
    testConfig: TestConfig = TestConfig,
    action: suspend ComposeUiTest.(appComponent: WearAppComponent) -> Unit,
) = test(name, TestConfig.testScope(isEnabled = false).chainedWith(testConfig)) {
    // The v2 environment never gets past launching the activity here: Robolectric's frames keep it busy.
    @Suppress("DEPRECATION")
    runAndroidComposeUiTest<MainActivity> { action(activity!!.appComponent) }
}
