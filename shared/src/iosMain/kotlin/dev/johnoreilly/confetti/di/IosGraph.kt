@file:OptIn(ExperimentalSettingsApi::class)

package dev.johnoreilly.confetti.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.ApolloClientAwarenessInterceptor
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.apollographql.cache.normalized.sql.SqlNormalizedCacheFactory
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.coroutines.FlowSettings
import com.russhwolf.settings.coroutines.toFlowSettings
import dev.johnoreilly.confetti.appconfig.ApplicationInfo
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.presentation.ConferencesViewModel
import dev.johnoreilly.confetti.presentation.JobConferenceRefresh
import dev.johnoreilly.confetti.presentation.SessionsViewModel
import dev.johnoreilly.confetti.dev.johnoreilly.confetti.work.SessionNotificationSender
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.IosDateService
import dev.johnoreilly.confetti.work.NotificationSender
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraph
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults

/** The iOS app's dependency graph. */
@DependencyGraph(
    AppScope::class,
    additionalScopes = [AppUiScope::class],
    bindingContainers = [IosBindings::class, NativeComponentsBindings::class, NoAssistantBindings::class],
)
interface IosGraph : AppGraph {
    val conferenceRefresh: JobConferenceRefresh

    // For the iOS app's tests.
    val conferencesViewModel: ConferencesViewModel.Factory
    val sessionsViewModel: SessionsViewModel.Factory
}

/** The app's one [IosGraph], which the iOS app keeps for as long as it runs. */
fun createIosGraph(): IosGraph = createGraph()

/** What Confetti needs from iOS: its settings, files and clock. */
@BindingContainer
object IosBindings {
    @Provides
    fun authentication(): Authentication = Authentication.Disabled

    @Provides
    @SingleIn(AppScope::class)
    fun flowSettings(): FlowSettings =
        NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults).toFlowSettings()

    @Provides
    fun dateService(): DateService = IosDateService()

    @Provides
    fun apolloClientBuilder(): ApolloClient.Builder = ApolloClient.Builder()
        .serverUrl("https://confetti-app.dev/graphql")
        .addHttpInterceptor(ApolloClientAwarenessInterceptor("confetti-ios", "fixme"))

    @Provides
    fun notificationSender(): NotificationSender = SessionNotificationSender()

    @Provides
    fun applicationInfo(): ApplicationInfo = getApplicationInfo()

    @Provides
    fun cacheFactory(): ConferenceCacheFactory = ConferenceCacheFactory { conference, uid ->
        MemoryCacheFactory(10 * 1024 * 1024)
            .chain(SqlNormalizedCacheFactory("$conference$uid.db"))
    }
}


private fun getApplicationInfo(): ApplicationInfo {
    val versionName = NSBundle.mainBundle.infoDictionary
        ?.get("CFBundleShortVersionString") as? String ?: ""
    return ApplicationInfo(versionName)
}
