package dev.johnoreilly.confetti.presentation

import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.auth.Authentication
import kotlinx.coroutines.launch

interface SignInComponent {

    fun signIn(idToken: String)
    fun onCloseClicked()
}

@AssistedInject
class SignInViewModel(
    @Assisted private val onClosed: () -> Unit,
    private val authentication: Authentication,
) : ViewModel(), SignInComponent {

    override fun signIn(idToken: String) {
        viewModelScope.launch {
            authentication.signIn(idToken)
        }
    }

    override fun onCloseClicked() {
        onClosed()
    }

    @AssistedFactory
    interface Factory {
        fun create(
            onClosed: () -> Unit,
        ): SignInViewModel
    }
}
