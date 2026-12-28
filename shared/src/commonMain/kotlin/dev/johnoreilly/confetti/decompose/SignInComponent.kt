package dev.johnoreilly.confetti.decompose

import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.auth.Authentication
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

interface SignInComponent {

    fun signIn(idToken: String)
    fun onCloseClicked()
}

class SignInViewModel(
    private val onClosed: () -> Unit,
) : ViewModel(), SignInComponent, KoinComponent {

    private val authentication: Authentication by inject()

    override fun signIn(idToken: String) {
        viewModelScope.launch {
            authentication.signIn(idToken)
        }
    }

    override fun onCloseClicked() {
        onClosed()
    }
}
