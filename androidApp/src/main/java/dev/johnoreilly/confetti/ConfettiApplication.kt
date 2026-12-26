package dev.johnoreilly.confetti

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.watch
import dev.johnoreilly.confetti.di.GraphOwner
import dev.johnoreilly.confetti.di.PhoneGraph
import dev.zacsweers.metro.createGraphFactory
import ee.schimke.livery.widgets.launcher.LiveryLauncherWidgetProvider
import kotlinx.coroutines.flow.combine
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.firebase.FirebaseApp
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.crashlytics.setCustomKeys
import dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions
import dev.johnoreilly.confetti.work.setupDailyRefresh
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ConfettiApplication : Application(), GraphOwner, Configuration.Provider, SingletonImageLoader.Factory {

    override val graph: PhoneGraph by lazy { createGraphFactory<PhoneGraph.Factory>().create(this) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(graph.workerFactory).build()

    // The refresh worker fills this loader's disk cache, so the screens show those photos offline.
    override fun newImageLoader(context: PlatformContext): ImageLoader = graph.imageLoader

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

        // The paired watch follows the selected conference.
        graph.repository.addConferenceListener { conference, colorScheme ->
            graph.wearSettingsSync.setConference(conference, colorScheme)
        }

        setupDailyRefresh(graph.workManager)

        ProcessLifecycleOwner.get().lifecycleScope.launch {
            graph.sessionNotificationSender.updateSchedule()
        }

        // While the user edits bookmarks, refresh placed widgets from the same Apollo cache.
        // The launcher handles placement, resize and periodic updates outside the app.
        val process = ProcessLifecycleOwner.get()
        process.lifecycleScope.launch {
            process.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                observeWidgetBookmarks()
            }
        }

        // All Livery developer options read from one AppSettings row in a single subscription.
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            val settings = graph.appSettings
            settings.liveryDevSettingsFlow.collectLatest { dev ->
                ConfettiLiveryDevOptions.backgroundDelay = if (dev.slowLoading) ConfettiLiveryDevOptions.SLOW else Duration.ZERO
                ConfettiLiveryDevOptions.armOverride = dev.enabledOverride
                ConfettiLiveryDevOptions.forcedSeason = dev.forcedSeason
                val preview = dev.preview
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
        val repository = graph.repository
        combine(graph.authentication.currentUser, repository.getConferenceFlow()) { user, conference ->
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
