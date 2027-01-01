package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.ComponentContext
import dev.johnoreilly.confetti.auth.Authentication
import kotlinx.coroutines.launch
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface SignInComponent {

    fun signIn(idToken: String)
    fun onCloseClicked()
}

@AssistedInject
class DefaultSignInComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val onClosed: () -> Unit,
    private val authentication: Authentication,
) : SignInComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()

    override fun signIn(idToken: String) {
        coroutineScope.launch {
            authentication.signIn(idToken)
        }
    }

    override fun onCloseClicked() {
        onClosed()
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            onClosed: () -> Unit,
        ): DefaultSignInComponent
    }
}
