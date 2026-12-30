@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.di

import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.WearDataLayerRegistry
import com.google.android.horologist.datalayer.phone.PhoneDataLayerAppHelper
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.agent.AdkConferenceAssistant
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.MlKitConferenceAssistant
import dev.johnoreilly.confetti.agent.SelectableConferenceAssistant
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.DefaultAuthentication
import dev.johnoreilly.confetti.car.CarGraph
import dev.johnoreilly.confetti.sdui.LauncherWidgetGraph
import dev.johnoreilly.confetti.sdui.SduiBindings
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.wear.WearSettingsSync
import dev.johnoreilly.confetti.work.AvatarType
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope

/** The phone app's dependency graph, which also serves its car screens and launcher widget. */
@DependencyGraph(
    AppScope::class,
    bindingContainers = [
        AndroidBindings::class, DirectNetworkBindings::class, PhoneBindings::class, SduiBindings::class,
    ],
)
interface PhoneGraph : AppGraph, AndroidGraph, CarGraph, LauncherWidgetGraph {
    val wearSettingsSync: WearSettingsSync

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): PhoneGraph
    }

    /** The application of an app with this graph, and so with each part of it. */
    interface Owner : AndroidGraph.Owner, CarGraph.Owner, LauncherWidgetGraph.Owner {
        override val graph: PhoneGraph
    }
}

val Context.phoneGraph: PhoneGraph get() = graphOwner<PhoneGraph.Owner>().graph

/** What only the phone app has: sign-in, the assistant, and the watch it keeps in step. */
@BindingContainer
object PhoneBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun authentication(coroutineScope: CoroutineScope, wearSettingsSync: WearSettingsSync): Authentication =
        DefaultAuthentication(
            coroutineScope = coroutineScope,
            onTokenChanged = { idToken -> wearSettingsSync.updateIdToken(idToken) },
        )

    @Provides
    @SingleIn(AppScope::class)
    fun signInProcess(context: Context, authentication: Authentication): SignInProcess = SignInProcess(
        credentialManager = CredentialManager.create(context),
        authentication = authentication,
        webClientId = context.getString(R.string.default_web_client_id),
    )

    @Provides
    @SingleIn(AppScope::class)
    fun phoneDataLayerAppHelper(context: Context, registry: WearDataLayerRegistry): PhoneDataLayerAppHelper =
        PhoneDataLayerAppHelper(context, registry)

    @Provides
    @SingleIn(AppScope::class)
    fun conferenceAssistant(
        context: Context,
        settings: AppSettings,
        repository: ConfettiRepository,
        components: ConferenceComponents,
        coroutineScope: CoroutineScope,
    ): ConferenceAssistant? = SelectableConferenceAssistant(
        engine = settings.assistantEngineFlow,
        onDevice = MlKitConferenceAssistant(context, repository),
        cloud = AdkConferenceAssistant(context, repository, ui = components::assistantUi),
        scope = coroutineScope,
    )

    @Provides
    fun avatarType(): AvatarType = { photoUrl }
}
