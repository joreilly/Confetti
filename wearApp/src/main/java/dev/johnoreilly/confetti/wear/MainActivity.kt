@file:OptIn(KoinInternalApi::class, KoinExperimentalAPI::class)

package dev.johnoreilly.confetti.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.FirebaseApp
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.wear.navigation.WearAppViewModel
import dev.johnoreilly.confetti.wear.navigation.NavigationHelper.logNavigationEvent
import dev.johnoreilly.confetti.wear.ui.ConfettiApp
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.core.context.GlobalContext
import org.koin.androidx.compose.KoinAndroidContext
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.annotation.KoinInternalApi

class MainActivity : ComponentActivity() {
    internal val appComponent: WearAppViewModel by viewModels {
        viewModelFactory {
            initializer { WearAppViewModel(createSavedStateHandle(), intent) }
        }
    }
    private val analyticsLogger: AnalyticsLogger by inject()

    val signInProcess: SignInProcess by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()

        super.onCreate(savedInstanceState)

        setContent {
            KoinAndroidContext {
                splashScreen.setKeepOnScreenCondition {
                    appComponent.isWaitingOnThemeOrData
                }

                ConfettiApp(
                    component = appComponent,
                    onSignIn = { lifecycleScope.launch { signInProcess.signIn(this@MainActivity) } },
                    onSignOut = { lifecycleScope.launch { signInProcess.signOut() } },
                )

                LaunchedEffect(Unit) {
                    logNavigationEvents()
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: the schedule and bookmarks may have changed while it was open, so the
        // widgets and complications redraw from what's now cached. (Koin may be gone in a test.)
        GlobalContext.getOrNull()?.getOrNull<SurfaceUpdater>()?.updateAll()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        val handled = appComponent.handleDeeplink(intent)

        if (handled) {
            setIntent(intent)
        }
    }

    private suspend fun logNavigationEvents() {
        if (isFirebaseInstalled) {
            snapshotFlow { appComponent.config }.collect {
                analyticsLogger.logNavigationEvent(it)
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