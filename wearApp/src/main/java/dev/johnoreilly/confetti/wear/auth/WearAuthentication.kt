package dev.johnoreilly.confetti.wear.auth

import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Authentication implementation for Wear OS that leverages phone authentication.
 *
 * This class primarily uses a default local authentication mechanism but adds the ability to
 * seamlessly sign in and sign out using an ID token synced from the user's phone.
 *
 * @param mobileTokenFlow Flow of ID tokens synced from the user's phone.
 * @param defaultAuthentication The default authentication mechanism to be used when
 * phone authentication is not available or fails.
 * @param coroutineScope The coroutine scope in which the authentication operations are performed.
 */
class WearAuthentication(
    private val mobileTokenFlow: Flow<String?>,
    val defaultAuthentication: Authentication,
    val coroutineScope: CoroutineScope,
) : Authentication by defaultAuthentication {
    override val currentUser: StateFlow<User?> = flow {
        coroutineScope {
            launch {
                var lastSyncedToken: String? = null
                mobileTokenFlow.distinctUntilChanged().collect { mobileToken ->
                    if (mobileToken != null) {
                        if (defaultAuthentication.currentUser.value == null || lastSyncedToken != null) {
                            defaultAuthentication.signIn(mobileToken)
                        }
                    } else if (lastSyncedToken != null) {
                        defaultAuthentication.signOut()
                    }
                    lastSyncedToken = mobileToken
                }
            }
            emitAll(defaultAuthentication.currentUser)
        }
    }.stateIn(
        coroutineScope,
        started = SharingStarted.Lazily,
        initialValue = defaultAuthentication.currentUser.value
    )
}