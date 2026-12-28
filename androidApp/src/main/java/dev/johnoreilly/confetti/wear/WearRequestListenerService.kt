package dev.johnoreilly.confetti.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.di.PhoneGraph
import dev.johnoreilly.confetti.di.graph
import kotlinx.coroutines.runBlocking

/**
 * Applies the watch's [WearRequests] on the phone, which owns the conference and the sign-in.
 * Each change syncs back to the watch through [WearSettingsSync], so it lands on both devices.
 */
class WearRequestListenerService : WearableListenerService() {
    private val repository: ConfettiRepository by lazy { graph<PhoneGraph>().repository }
    private val signInProcess: SignInProcess by lazy { graph<PhoneGraph>().signInProcess }

    // Called on a background thread; block it until the change is stored.
    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WearRequests.SET_CONFERENCE -> {
                val (conference, themeColor) =
                    WearRequests.decodeConference(messageEvent.data) ?: return
                runBlocking { repository.setConference(conference, themeColor) }
            }

            WearRequests.SIGN_OUT -> runBlocking { signInProcess.signOut() }
        }
    }
}
