package dev.johnoreilly.confetti.wear.settings

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import dev.johnoreilly.confetti.wear.WearRequests
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.tasks.await

/**
 * Asks the paired phone, which owns the conference and the sign-in, to change them. The phone's
 * settings sync then brings the change back here. Without a reachable phone nothing is sent and
 * the watch's own change stands until the phone's settings next arrive.
 */
@SingleIn(AppScope::class)
@Inject
class PhoneRequests(private val context: Context) {
    suspend fun setConference(conference: String, themeColor: String?): Boolean =
        send(WearRequests.SET_CONFERENCE, WearRequests.encodeConference(conference, themeColor))

    suspend fun signOut(): Boolean = send(WearRequests.SIGN_OUT, ByteArray(0))

    private suspend fun send(path: String, data: ByteArray): Boolean = try {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        val messageClient = Wearable.getMessageClient(context)
        // A phone without Confetti installed drops the message.
        nodes.forEach { node -> messageClient.sendMessage(node.id, path, data).await() }
        nodes.isNotEmpty()
    } catch (e: Exception) {
        Log.w("PhoneRequests", "Couldn't send $path to the phone", e)
        false
    }
}
