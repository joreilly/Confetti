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
}

/** An [Application] that keeps the app's dependency graph, for what Android creates itself. */
interface GraphOwner {
    val graph: Any
}

/**
 * The app's graph, as the part of it a caller needs. For what Android creates (activities, services,
 * receivers, widgets) and so can't be given its dependencies; anything the app creates should be.
 */
inline fun <reified T : Any> Context.graph(): T {
    val graph = (applicationContext as? GraphOwner)?.graph ?: error("$applicationContext has no dependency graph")
    return graph as? T ?: error("${graph::class.qualifiedName} is not a ${T::class.qualifiedName}")
}
