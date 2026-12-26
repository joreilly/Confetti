package dev.johnoreilly.confetti.di

import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.DefaultAuthentication
import dev.johnoreilly.confetti.car.CarGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope

/** The car app's dependency graph. */
@DependencyGraph(
    AppScope::class,
    additionalScopes = [AppUiScope::class],
    bindingContainers = [
        AndroidBindings::class, DirectNetworkBindings::class, NativeComponentsBindings::class,
        NoAssistantBindings::class,
    ],
)
interface AutomotiveGraph : CarGraph {
    @Provides
    @SingleIn(AppScope::class)
    fun authentication(coroutineScope: CoroutineScope): Authentication = DefaultAuthentication(coroutineScope)

    @Provides
    @SingleIn(AppScope::class)
    fun signInProcess(context: Context, authentication: Authentication): SignInProcess = SignInProcess(
        credentialManager = CredentialManager.create(context),
        authentication = authentication,
        webClientId = context.getString(R.string.default_web_client_id),
    )

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): AutomotiveGraph
    }
}
