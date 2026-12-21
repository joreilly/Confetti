package dev.johnoreilly.confetti

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.watch
import dev.johnoreilly.confetti.auth.Authentication
import ee.schimke.livery.widgets.launcher.LiveryLauncherWidgetProvider
import kotlinx.coroutines.flow.combine
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import com.google.firebase.FirebaseApp
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.crashlytics.setCustomKeys
import dev.johnoreilly.confetti.di.appModule
import dev.johnoreilly.confetti.di.initKoin
import dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions
import dev.johnoreilly.confetti.sdui.sduiModule
import dev.johnoreilly.confetti.work.SessionNotificationSender
import dev.johnoreilly.confetti.work.setupDailyRefresh
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext

class ConfettiApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        val isFirebaseInstalled =
            FirebaseApp.getApps(this).isNotEmpty() || FirebaseApp.initializeApp(this) != null

        if (isFirebaseInstalled) {
            if (!BuildConfig.DEBUG) {
                Firebase.crashlytics.isCrashlyticsCollectionEnabled = true
                Firebase.crashlytics.setCustomKeys {
                    key("appName", "androidApp")
                }
            } else {
                Firebase.crashlytics.isCrashlyticsCollectionEnabled = false
            }
        }

        if (GlobalContext.getOrNull() == null) {
            initKoin {
                androidLogger()
                androidContext(this@ConfettiApplication)
                modules(appModule)
                // After the app's own: rebinds ConferenceComponents to the sdui experiment's,
                // which draws Livery only where Remote Config turns it on.
                modules(sduiModule)

                workManagerFactory()
            }
        }

        val workManager = get<WorkManager>()
        setupDailyRefresh(workManager)

        ProcessLifecycleOwner.get().lifecycleScope.launch {
            get<SessionNotificationSender>().updateSchedule()
        }

        // While the user edits bookmarks, refresh placed widgets from the same Apollo cache.
        // The launcher handles placement, resize and periodic updates outside the app.
        val process = ProcessLifecycleOwner.get()
        process.lifecycleScope.launch {
            process.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                observeWidgetBookmarks()
            }
        }

        // Developer option: slow Livery's background loading, so frames that wait on it are visible.
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            get<AppSettings>().slowLiveryLoadingFlow.collect { slow ->
                ConfettiLiveryDevOptions.backgroundDelay = if (slow) ConfettiLiveryDevOptions.SLOW else Duration.ZERO
            }
        }

        // Developer setting: draw Livery, or Confetti's own components, whatever Remote Config says.
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            get<AppSettings>().liveryEnabledOverrideFlow.collect { ConfettiLiveryDevOptions.armOverride = it }
        }

        // Developer setting: force a seasonal Livery theme/variant on regardless of the calendar.
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            get<AppSettings>().liveryForcedSeasonFlow.collect { ConfettiLiveryDevOptions.forcedSeason = it }
        }

        // A pull request's Livery catalogs (the developer setting, or a confetti-app.dev/livery/pr/<n>
        // link), until its hour is up: then it is cleared, and the published catalogs draw again.
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            val settings = get<AppSettings>()
            settings.liveryPreviewFlow.collectLatest { preview ->
                val remaining = preview?.let { it.untilEpochMs - System.currentTimeMillis() } ?: 0L
                ConfettiLiveryDevOptions.previewPullRequest = preview?.pullRequest?.takeIf { remaining > 0 }
                if (preview != null) {
                    delay(remaining.coerceAtLeast(0L))
                    settings.setLiveryPreview(null)
                }
            }
        }
    }

    private suspend fun observeWidgetBookmarks() {
        val provider = NextSessionProvider::class.java
        val ids = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, provider))
        if (ids.isEmpty()) return
        val repository = get<ConfettiRepository>()
        combine(get<Authentication>().currentUser, repository.getConferenceFlow()) { user, conference ->
            user to conference
        }.collectLatest { (user, conference) ->
            fun refresh() = LiveryLauncherWidgetProvider.updateAll(this@ConfettiApplication, provider)
            refresh()
            if (user != null && conference.isNotBlank()) {
                repository.bookmarkedSessionsQuery(conference, user.uid, user, FetchPolicy.CacheOnly)
                    .watch(null).collect { refresh() }
            }
        }
    }
}
