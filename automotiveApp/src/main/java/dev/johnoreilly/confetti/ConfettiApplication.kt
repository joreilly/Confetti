package dev.johnoreilly.confetti

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.crashlytics.setCustomKeys
import com.google.firebase.Firebase
import dev.johnoreilly.confetti.car.CarGraph
import dev.johnoreilly.confetti.di.AutomotiveGraph
import dev.zacsweers.metro.createGraphFactory

class ConfettiApplication : Application(), CarGraph.Owner {

    override val graph: AutomotiveGraph by lazy { createGraphFactory<AutomotiveGraph.Factory>().create(this) }

    private val isFirebaseInstalled
        get() = try {
            FirebaseApp.getInstance()
            true
        } catch (ise: IllegalStateException) {
            false
        }

    override fun onCreate() {
        super.onCreate()

        if (isFirebaseInstalled) {
            if (!BuildConfig.DEBUG) {
                Firebase.crashlytics.setCrashlyticsCollectionEnabled(true)
                Firebase.crashlytics.setCustomKeys {
                    key("appName", "automotiveApp")
                }
            } else {
                Firebase.crashlytics.setCrashlyticsCollectionEnabled(false)
            }
        }
    }
}
