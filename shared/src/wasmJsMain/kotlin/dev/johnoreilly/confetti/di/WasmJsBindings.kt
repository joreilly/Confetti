@file:OptIn(ExperimentalSettingsApi::class, ApolloExperimental::class)

package dev.johnoreilly.confetti.di

import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.StorageSettings
import com.russhwolf.settings.coroutines.FlowSettings
import com.russhwolf.settings.coroutines.toFlowSettings
import com.russhwolf.settings.observable.makeObservable
import dev.johnoreilly.confetti.BuildKonfig
import dev.johnoreilly.confetti.appconfig.ApplicationInfo
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.dev.johnoreilly.confetti.work.SessionNotificationSender
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.WasmDateService
import dev.johnoreilly.confetti.work.NotificationSender
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn

/** What Confetti needs from a browser: its settings and clock. */
@BindingContainer
object WasmJsBindings {
    @Provides
    fun authentication(): Authentication = Authentication.Disabled

    @Provides
    @SingleIn(AppScope::class)
    fun flowSettings(): FlowSettings = StorageSettings().makeObservable().toFlowSettings()

    @Provides
    fun dateService(): DateService = WasmDateService()

    @Provides
    fun notificationSender(): NotificationSender = SessionNotificationSender()

    @Provides
    fun applicationInfo(): ApplicationInfo = ApplicationInfo(BuildKonfig.VERSION_NAME)

    @Provides
    fun cacheFactory(): ConferenceCacheFactory = ConferenceCacheFactory { _, _ ->
        MemoryCacheFactory(10 * 1024 * 1024)
    }
}

