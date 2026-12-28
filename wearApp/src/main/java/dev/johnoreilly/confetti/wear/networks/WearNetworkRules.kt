package dev.johnoreilly.confetti.wear.networks

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * What the watch may send, and when. Wear OS picks the network, and only moves to the watch's own
 * LTE when the phone and Wi-Fi are out of reach.
 *
 * - On LTE, requests fail unless the wearer turned on "Allow LTE".
 * - Firebase's logs wait until the watch is charging. Firebase keeps them and tries again later.
 */
class WearNetworkRules(
    private val isOnLte: () -> Boolean,
    private val allowLte: suspend () -> Boolean,
    private val isCharging: () -> Boolean,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if ("firelog" in request.url.pathSegments && !isCharging()) {
            throw IOException("Log requests only while charging")
        }
        // Requests run on background threads, so reading the setting may block.
        if (isOnLte() && !runBlocking { allowLte() }) throw IOException("LTE not allowed")
        return chain.proceed(request)
    }
}

/** Whether Wear OS is currently sending the app's traffic over the watch's own mobile data. */
fun ConnectivityManager.isOnLte(): Boolean =
    getNetworkCapabilities(activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
