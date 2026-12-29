@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.wear.auth

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.SignInResult
import dev.johnoreilly.confetti.auth.SignInSuccess
import dev.johnoreilly.confetti.auth.User
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

val WearAuthenticationTest by testSuite {
    test("signsInOnColdStartWhenPhoneTokenPresent") {
        val defaultAuth = FakeAuthentication()
        val tokens = MutableStateFlow<String?>("token-1")
        val wearAuth = WearAuthentication(tokens, defaultAuth, testScope.backgroundScope)

        val user = wearAuth.currentUser.first { it != null }

        assertEquals("token-1", user?.uid)
        assertEquals(listOf("token-1"), defaultAuth.signInTokens)
    }

    test("signsInAndSignsOutLiveWhenPhoneTokenChanges") {
        val defaultAuth = FakeAuthentication()
        val tokens = MutableStateFlow<String?>(null)
        val wearAuth = WearAuthentication(tokens, defaultAuth, testScope.backgroundScope)

        testScope.backgroundScope.launch { wearAuth.currentUser.collect {} }
        testScope.runCurrent()
        assertNull(wearAuth.currentUser.value)

        // Phone signs in while watch is already running
        tokens.value = "token-live"
        assertEquals("token-live", wearAuth.currentUser.first { it != null }?.uid)

        // Phone signs out while watch is running
        tokens.value = null
        assertNull(wearAuth.currentUser.first { it == null })
        assertEquals(1, defaultAuth.signOutCount)
    }

    test("keepsDirectWatchSignInWhenPhoneRemainsSignedOut") {
        val defaultAuth = FakeAuthentication()
        val tokens = MutableStateFlow<String?>(null)
        val wearAuth = WearAuthentication(tokens, defaultAuth, testScope.backgroundScope)

        testScope.backgroundScope.launch { wearAuth.currentUser.collect {} }
        wearAuth.signIn("direct-watch-token")
        testScope.runCurrent()

        assertEquals("direct-watch-token", wearAuth.currentUser.value?.uid)
        assertEquals(0, defaultAuth.signOutCount)
    }
}

private class FakeUser(override val uid: String) : User {
    override val name: String = "User $uid"
    override val email: String? = "$uid@example.com"
    override val photoUrl: String? = null
    override suspend fun token(forceRefresh: Boolean): String? = uid
}

private class FakeAuthentication(initialUser: User? = null) : Authentication {
    private val _currentUser = MutableStateFlow(initialUser)
    override val currentUser: StateFlow<User?> = _currentUser

    val signInTokens = mutableListOf<String>()
    var signOutCount = 0

    override suspend fun signIn(idToken: String): SignInResult {
        signInTokens += idToken
        _currentUser.value = FakeUser(uid = idToken)
        return SignInSuccess
    }

    override fun signOut() {
        signOutCount++
        _currentUser.value = null
    }
}
