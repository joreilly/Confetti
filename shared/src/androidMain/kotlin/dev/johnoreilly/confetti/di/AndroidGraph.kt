package dev.johnoreilly.confetti.di

import android.app.Application
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.work.ConfettiWorkerFactory
import dev.johnoreilly.confetti.work.SessionNotificationSender
import kotlinx.coroutines.CoroutineScope

/** The graph of an Android app that signs in, notifies and refreshes in the background. */
interface AndroidGraph : ConfettiGraph {
    val authentication: Authentication
    val appScope: CoroutineScope
    val notificationManager: NotificationManagerCompat
    val sessionNotificationSender: SessionNotificationSender
    val workManager: WorkManager
    val workerFactory: ConfettiWorkerFactory

    /** The [Application] of an app with this graph. */
    interface Owner {
        val graph: AndroidGraph
    }
}

/**
 * The app's graph, for what Android creates (activities, services, receivers, widgets) and so can't be
 * given its dependencies; anything the app creates should be. Each graph has an accessor like this one,
 * and an `Owner` for the [Application]s that have it to implement.
 */
val Context.androidGraph: AndroidGraph get() = graphOwner<AndroidGraph.Owner>().graph

/** The [Application] as the [Owner] of a graph. Only for the graphs' own accessors, such as [androidGraph]. */
inline fun <reified Owner : Any> Context.graphOwner(): Owner =
    applicationContext as? Owner ?: error("$applicationContext is not a ${Owner::class.qualifiedName}")
