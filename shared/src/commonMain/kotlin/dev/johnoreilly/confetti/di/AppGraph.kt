package dev.johnoreilly.confetti.di

import com.apollographql.cache.normalized.api.NormalizedCacheFactory
import dev.johnoreilly.confetti.ApolloClientCache
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.presentation.AppViewModel
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.ViewModelGraph

/**
 * What every Confetti app's dependency graph has. Each app declares its own graph
 * (`@DependencyGraph(AppScope::class, bindingContainers = [...])`), from its platform's bindings and
 * its own, and hands the parts of it to what it builds.
 */
interface ConfettiGraph {
    val repository: ConfettiRepository
    val apolloClientCache: ApolloClientCache
    val appSettings: AppSettings
}

/** The graph of an app that draws the shared interface (`App`). */
interface AppGraph : ConfettiGraph, ViewModelGraph {
    val conferenceComponents: ConferenceComponents
    val appViewModel: AppViewModel.Factory
}

/** Where a conference's responses are kept on this platform. */
fun interface ConferenceCacheFactory {
    fun create(conference: String, uid: String?): NormalizedCacheFactory
}

/** Draws conferences with Confetti's own components. */
@BindingContainer
object NativeComponentsBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun conferenceComponents(): ConferenceComponents = NativeComponents()
}

/** For an app with no conference assistant. */
@BindingContainer
object NoAssistantBindings {
    @Provides
    fun conferenceAssistant(): ConferenceAssistant? = null
}
