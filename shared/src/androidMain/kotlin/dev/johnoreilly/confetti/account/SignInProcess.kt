package dev.johnoreilly.confetti.account

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.SignInSuccess

class SignInProcess(
    val credentialManager: CredentialManager,
    val authentication: Authentication,
    val webClientId: String,
    val useSignInWithGoogle: Boolean = true,
) {
    /**
     * Initiates the sign-in process.
     *
     * This function attempts to sign in the user using Sign in With Google.
     * It first checks if `useSignInWithGoogle` is enabled and builds the appropriate credential option.
     * When using [GetGoogleIdOption], it tries previously authorized accounts first and falls back to
     * all Google accounts on the device if none are authorized yet.
     * Then, it sends a request to the Credential Manager to obtain a credential.
     * If successful, it extracts the ID token from the credential and passes it to [Authentication].
     * In case of errors, it handles exceptions and logs them.
     *
     * @see https://developer.android.com/identity/sign-in/credential-manager-siwg
     *
     * @param activityContext The context of the activity initiating the sign-in process.
     * @return true when the user ended up signed in to Firebase.
     */
    suspend fun signIn(activityContext: Context): Boolean {
        val result = try {
            getCredential(activityContext)
        } catch (e: NoCredentialException) {
            println("NoCredentialException")
            return false
        } catch (e: GetCredentialCancellationException) {
            return false
        } catch (e: GetCredentialException) {
            println("Auth failed $e")
            return false
        }

        val idToken = when (val credential = result.credential) {
            is GoogleIdTokenCredential -> credential.idToken
            is CustomCredential -> GoogleIdTokenCredential.createFrom(credential.data).idToken
            else -> {
                println("Unknown auth $credential")
                return false
            }
        }
        return authentication.signIn(idToken) == SignInSuccess
    }

    private suspend fun getCredential(activityContext: Context): GetCredentialResponse {
        if (useSignInWithGoogle) {
            return requestCredential(
                activityContext,
                GetSignInWithGoogleOption.Builder(webClientId).build(),
            )
        }
        return try {
            requestCredential(activityContext, googleIdOption(filterByAuthorizedAccounts = true))
        } catch (_: NoCredentialException) {
            requestCredential(activityContext, googleIdOption(filterByAuthorizedAccounts = false))
        }
    }

    private fun googleIdOption(filterByAuthorizedAccounts: Boolean) =
        GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(webClientId)
            .build()

    private suspend fun requestCredential(
        activityContext: Context,
        option: CredentialOption,
    ): GetCredentialResponse = credentialManager.getCredential(
        context = activityContext,
        request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build(),
    )

    /**
     * Signs the user out of the application.
     *
     * This function performs the following actions:
     * 1. Clears the stored user credentials using [CredentialManager].
     * 2. Signs the user out via [Authentication].
     */
    suspend fun signOut() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            println("ClearCredentialException $e")
        }

        authentication.signOut()
    }
}
