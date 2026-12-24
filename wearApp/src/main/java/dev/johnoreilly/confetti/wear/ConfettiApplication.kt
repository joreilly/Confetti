@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear

import android.app.Application
import android.content.pm.PackageManager
import androidx.wear.phone.interactions.notifications.BridgingConfig
import androidx.wear.phone.interactions.notifications.BridgingManager
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.okhttp.impl.RequestTypeHolder.Companion.withDefaultRequestType
import com.google.android.horologist.networks.okhttp.urlconnection.FirebaseUrlFactory
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.crashlytics.setCustomKeys
import dev.johnoreilly.confetti.BuildConfig
import dev.johnoreilly.confetti.di.GraphOwner
import dev.johnoreilly.confetti.wear.di.WearAppGraph
import dev.johnoreilly.confetti.wear.di.WearGraph
import dev.johnoreilly.confetti.work.setupDailyRefresh
import dev.zacsweers.metro.createGraphFactory
import java.net.URL

class ConfettiApplication : Application(), GraphOwner, Configuration.Provider, SingletonImageLoader.Factory {

    override val graph: WearGraph by lazy { createGraphFactory<WearAppGraph.Factory>().create(this) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(graph.workerFactory).build()

    override fun newImageLoader(context: PlatformContext): ImageLoader = graph.imageLoader

    override fun onCreate() {
        super.onCreate()

        if (packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) {
            BridgingManager.fromContext(this).setConfig(
                BridgingConfig.Builder(this, /* isBridgingEnabled = */ true)
                    .build()
            )
        }

        val isFirebaseInstalled =
            FirebaseApp.getApps(this).isNotEmpty() || FirebaseApp.initializeApp(this) != null

        if (isFirebaseInstalled) {
            if (!BuildConfig.DEBUG) {
                Firebase.crashlytics.isCrashlyticsCollectionEnabled = true
                Firebase.crashlytics.setCustomKeys {
                    key("appName", "wearApp")
                }
            }
        }

        val callFactory = graph.callFactory
        try {
            URL.setURLStreamHandlerFactory(FirebaseUrlFactory { request ->
                val requestType = if (request.url.pathSegments.contains("firelog")) {
                    RequestType.LogsRequest
                } else {
                    RequestType.ApiRequest
                }

                val finalRequest = request.withDefaultRequestType(requestType)

                callFactory.newCall(finalRequest)
            })
        } catch (_: Error) {
            // The factory can be set once per JVM. A real process creates the Application once,
            // but Robolectric (tests, a preview render per activity) creates it again in one JVM.
        }

        setupDailyRefresh(graph.workManager)

        // The widgets and complications follow the selected conference.
        graph.repository.addConferenceListener { _, _ -> graph.surfaceUpdater.updateAll() }
    }
}
