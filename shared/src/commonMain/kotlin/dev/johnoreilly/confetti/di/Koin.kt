@file:OptIn(ExperimentalSettingsApi::class)

package dev.johnoreilly.confetti.di

import com.apollographql.cache.normalized.api.NormalizedCacheFactory
import com.russhwolf.settings.ExperimentalSettingsApi
import dev.johnoreilly.confetti.ApolloClientCache
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.NativeComponents
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

expect fun platformModule(): Module

// Each app calls startKoin itself, with this module and its own: the Koin compiler plugin checks
// the definitions where startKoin is called, so a shared wrapper would hide the app's from it.
fun commonModule() = module {
    includes(platformModule())

    singleOf(::ConfettiRepository)
    singleOf(::AppSettings)
    singleOf(::ApolloClientCache)

    // What the app draws its conference components with: Confetti's own, unless a platform's
    // module overrides it.
    single<ConferenceComponents> { NativeComponents() }
}

expect fun getNormalizedCacheFactory(conference: String, uid: String?): NormalizedCacheFactory
