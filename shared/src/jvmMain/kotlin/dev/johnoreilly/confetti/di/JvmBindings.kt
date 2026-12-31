@file:OptIn(ExperimentalSettingsApi::class)

package dev.johnoreilly.confetti.di

import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.apollographql.cache.normalized.sql.SqlNormalizedCacheFactory
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.russhwolf.settings.PreferencesSettings
import com.russhwolf.settings.coroutines.FlowSettings
import com.russhwolf.settings.coroutines.toFlowSettings
import dev.johnoreilly.confetti.BuildKonfig
import dev.johnoreilly.confetti.appconfig.ApplicationInfo
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.dev.johnoreilly.confetti.work.SessionNotificationSender
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.JvmDateService
import dev.johnoreilly.confetti.work.NotificationSender
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import java.util.prefs.Preferences

/** What Confetti needs from a JVM: its settings, files and clock. */
@BindingContainer
object JvmBindings {
    @Provides
    fun authentication(): Authentication = Authentication.Disabled

    @Provides
    @SingleIn(AppScope::class)
    fun observableSettings(): ObservableSettings = PreferencesSettings(Preferences.userRoot())

    @Provides
    @SingleIn(AppScope::class)
    fun flowSettings(settings: ObservableSettings): FlowSettings = settings.toFlowSettings()

    @Provides
    fun dateService(): DateService = JvmDateService()

    @Provides
    fun notificationSender(): NotificationSender = SessionNotificationSender()

    @Provides
    fun applicationInfo(): ApplicationInfo = ApplicationInfo(BuildKonfig.VERSION_NAME)

    @Provides
    fun cacheFactory(): ConferenceCacheFactory = ConferenceCacheFactory { conference, uid ->
        MemoryCacheFactory(10 * 1024 * 1024)
            .chain(SqlNormalizedCacheFactory("jdbc:sqlite:$conference$uid.db"))
    }
}

