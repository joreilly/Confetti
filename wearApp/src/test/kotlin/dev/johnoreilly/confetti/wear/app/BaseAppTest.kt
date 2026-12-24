package dev.johnoreilly.confetti.wear.app

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.apollographql.cache.normalized.sql.ApolloInitializer
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.wear.MainActivity
import dev.johnoreilly.confetti.wear.di.WearGraph
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode


@RunWith(RobolectricTestRunner::class)
@Config(application = WearTestApp::class, sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class BaseAppTest {

    @get:Rule(order = 1)
    val outer: TestRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ApolloInitializer().create(ApplicationProvider.getApplicationContext())

                base.evaluate()
            }
        }
    }

    @get:Rule(order = 5)
    val configure: TestRule = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                runBlocking {
                    configure(description)
                }
                base.evaluate()
            }
        }
    }

    // The v2 rule never gets past launching the activity here: Robolectric's frames keep it busy.
    @Suppress("DEPRECATION")
    @get:Rule(order = 10)
    val rule = createAndroidComposeRule(MainActivity::class.java)

    val graph: WearGraph by lazy { ApplicationProvider.getApplicationContext<Context>().graph() }

    val appSettings: AppSettings by lazy { graph.appSettings }

    open suspend fun configure(description: Description) {
    }
}