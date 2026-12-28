package dev.johnoreilly.confetti.wear.networks

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Fails requests while the watch is on its own LTE, unless the wearer turned on "Allow LTE". Wear OS
 * only moves to LTE when the phone and Wi-Fi are out of reach, so nothing else needs choosing.
 */
class LteInterceptor(
    private val isOnLte: () -> Boolean,
    private val allowLte: suspend () -> Boolean,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // Requests run on OkHttp's threads, so reading the setting may block.
        if (isOnLte() && !runBlocking { allowLte() }) throw IOException("LTE not allowed")
        return chain.proceed(chain.request())
    }
}

/** Whether Wear OS is currently sending the app's traffic over the watch's own mobile data. */
fun ConnectivityManager.isOnLte(): Boolean =
    getNetworkCapabilities(activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
