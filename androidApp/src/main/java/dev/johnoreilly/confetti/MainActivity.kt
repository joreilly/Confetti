package dev.johnoreilly.confetti

import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import android.content.Intent
import android.os.Bundle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.decompose.AppRoute
import dev.johnoreilly.confetti.decompose.AppScreen
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.DarkThemeConfig
import dev.johnoreilly.confetti.decompose.ThemeBrand
import dev.johnoreilly.confetti.decompose.UserEditableSettings
import dev.johnoreilly.confetti.ui.App
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject
import kotlin.time.Clock

class MainActivity : ComponentActivity() {
    // Read by its factory only when it is first made: after that the user is where they went since.
    private val appViewModel: AppViewModel by viewModels {
        viewModelFactory {
            initializer {
                AppViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    initialRoute = intent?.data?.extractDeepLinkInfoOrNull()?.toRoute(),
                )
            }
        }
    }

    /** A pull request a link asked to preview Livery's catalogs from, until the user answers. */
    private var previewRequest by mutableStateOf<Int?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.liveryPreviewPullRequestOrNull()?.let { previewRequest = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        var userEditableSettings by mutableStateOf<UserEditableSettings?>(null)
        val signInProcess: SignInProcess by inject()

        if (restartForDeepLink()) return

        if (savedInstanceState == null) previewRequest = intent?.data?.liveryPreviewPullRequestOrNull()
        val appSettings: AppSettings by inject()

        // The splash screen stays until the first screen can draw complete: past initializing, and
        // for a conference, its components prepared (Livery's designs chosen and readied), for at
        // most SPLASH_PREPARE_MS so a slow disk never holds the app back. Past that, the conference
        // draws Confetti's own components until the next launch.
        val components: ConferenceComponents by inject()
        var prepared = false
        var preparing: Job? = null
        splashScreen.setKeepOnScreenCondition {
            val screen = appViewModel.navigation.current
            if (screen is AppScreen.Loading) return@setKeepOnScreenCondition true
            if (preparing == null) {
                preparing = lifecycleScope.launch {
                    if (screen is AppScreen.Conference) {
                        val conference = screen.conference
                        val ready = withTimeoutOrNull(SPLASH_PREPARE_MS) {
                            runCatching { components.prepare(conference) }
                        }
                        // Not ready in time: one look for the whole launch (Confetti's own) rather
                        // than the agenda changing font and then cards as the designs arrive.
                        if (ready == null) components.notPreparedInTime(conference)
                    }
                    prepared = true
                }
            }
            !prepared
        }

        setContent {
            // The screens draw their conference components with the ones bound in Koin.
            WithConferenceComponents {
                App(
                    viewModel = appViewModel,
                    onSignIn = { lifecycleScope.launch { signInProcess.signIn(this@MainActivity) } },
                    onSignOut = { lifecycleScope.launch { signInProcess.signOut() } },
                )
            }

            previewRequest?.let { pr ->
                LiveryPreviewDialog(
                    pullRequest = pr,
                    onConfirm = {
                        previewRequest = null
                        lifecycleScope.launch {
                            appSettings.setLiveryPreview(
                                LiveryPreview(pr, Clock.System.now().toEpochMilliseconds() + LiveryPreview.DURATION_MS),
                            )
                        }
                    },
                    onDismiss = { previewRequest = null },
                )
            }
        }
    }
}

private fun DeepLinkInfo.toRoute(): AppRoute = AppRoute.Conference(
    conference = conferenceId,
    page = sessionId?.let(ConferencePage::Session) ?: ConferencePage.Home(),
)

/**
 * Asks before a link turns on a pull request's Livery catalogs: they are unreviewed, unsigned
 * templates, drawn in place of the published ones for an hour (Settings, Developer ends it sooner).
 */
@Composable
private fun LiveryPreviewDialog(pullRequest: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preview pull request #$pullRequest?") },
        text = {
            Text(
                "For the next hour, the conferences whose Livery templates Confetti pull request " +
                    "#$pullRequest changes draw with its templates instead of the published ones. " +
                    "They haven't been reviewed. " +
                    "End it sooner in Settings, under Developer."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Preview for 1 hour") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The longest the splash screen waits for a conference's components to be ready. */
private const val SPLASH_PREPARE_MS = 1_000L

@Composable
private fun shouldUseDarkTheme(
    darkThemeConfig: DarkThemeConfig?,
): Boolean = when (darkThemeConfig) {
    DarkThemeConfig.FOLLOW_SYSTEM, null -> isSystemInDarkTheme()
    DarkThemeConfig.LIGHT -> false
    DarkThemeConfig.DARK -> true
}

@Composable
private fun shouldUseAndroidTheme(
    themeBrand: ThemeBrand?,
): Boolean = when (themeBrand) {
    ThemeBrand.DEFAULT, null -> false
    ThemeBrand.ANDROID -> true
}

@Composable
private fun shouldDisableDynamicTheming(
    useDynamicColor: Boolean?
): Boolean = useDynamicColor?.not() ?: true
