@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.wear.phone.interactions.notifications.BridgingConfig
import androidx.wear.phone.interactions.notifications.BridgingManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.okhttp.impl.RequestTypeHolder.Companion.withDefaultRequestType
import com.google.android.horologist.networks.okhttp.urlconnection.FirebaseUrlFactory
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.crashlytics.setCustomKeys
import dev.johnoreilly.confetti.BuildConfig
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.di.initKoin
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.wear.sdui.wearSduiModule
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryWidgetComponents
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import dev.johnoreilly.confetti.wear.di.appModule
import dev.johnoreilly.confetti.work.setupDailyRefresh
import okhttp3.Call
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import java.net.URL

class ConfettiApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader = get()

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

        val androidContext = this@ConfettiApplication
        if (GlobalContext.getOrNull() == null) {
            // After the app's own: Livery's components and widget updater, drawn only where
            // Remote Config's livery_enabled turns Livery on (see WearSduiModule).
            initWearApp(androidContext, extraModules = listOf(wearSduiModule)) {
                workManagerFactory()
            }
        }

        val callFactory = get<Call.Factory>()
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

        setupDailyRefresh(get())

        // The picker offers Livery's widgets or the app's own, as the switch says for this launch.
        LiveryWidgetComponents.sync(this, get<FirebaseSduiArms>().liveryEnabled)

        // The widgets and complications follow the selected conference.
        get<ConfettiRepository>().addConferenceListener { _, _ -> get<SurfaceUpdater>().updateAll() }
    }

    companion object {
        fun initWearApp(
            androidContext: Context,
            extraModules: List<Module> = listOf(),
            extraDeclaration: KoinAppDeclaration = {}
        ) {
            initKoin {
                androidLogger()
                androidContext(androidContext)
                modules(appModule, *extraModules.toTypedArray())
                extraDeclaration()
            }
        }
    }
}
