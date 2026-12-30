package dev.johnoreilly.confetti.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.arkivanov.decompose.defaultComponentContext
import com.google.firebase.FirebaseApp
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.wear.di.WearGraph
import dev.johnoreilly.confetti.wear.di.wearGraph
import dev.johnoreilly.confetti.wear.navigation.NavigationHelper.logNavigationEvent
import dev.johnoreilly.confetti.wear.navigation.WearAppComponent
import dev.johnoreilly.confetti.wear.ui.ConfettiApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val graph: WearGraph by lazy { wearGraph }

    internal lateinit var appComponent: WearAppComponent
    private val analyticsLogger: AnalyticsLogger by lazy { graph.analyticsLogger }

    val signInProcess: SignInProcess by lazy { graph.signInProcess }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()

        super.onCreate(savedInstanceState)

        appComponent =
            graph.appComponent.create(
                componentContext = defaultComponentContext(),
                intent = intent,
                onSignOut = {
                    lifecycleScope.launch {
                        signInProcess.signOut()
                    }
                },
                onSignIn = {
                    lifecycleScope.launch {
                        signInProcess.signIn(this@MainActivity)
                    }
                }
            )

        setContent {
            splashScreen.setKeepOnScreenCondition {
                appComponent.isWaitingOnThemeOrData
            }

            ConfettiApp(
                component = appComponent,
                components = graph.components,
            )

            LaunchedEffect(Unit) {
                logNavigationEvents()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: the schedule and bookmarks may have changed while it was open, so the
        // widgets and complications redraw from what's now cached.
        graph.surfaceUpdater.updateAll()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        val handled = appComponent.handleDeeplink(intent)

        if (handled) {
            setIntent(intent)
        }
    }

    private fun logNavigationEvents() {
        if (isFirebaseInstalled) {
            appComponent.stack.subscribe {
                analyticsLogger.logNavigationEvent(it.active.configuration)
            }
        }
    }

    private val isFirebaseInstalled: Boolean
        get() = try {
            FirebaseApp.getInstance()
            true
        } catch (ise: IllegalStateException) {
            false
        }
}