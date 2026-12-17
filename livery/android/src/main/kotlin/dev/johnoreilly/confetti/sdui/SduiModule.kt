package dev.johnoreilly.confetti.sdui

import dev.johnoreilly.confetti.livery.BuildConfig
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.confettiComponents
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * The phone app's sdui Koin module, added after the app's own: it overrides shared's
 * `ConferenceComponents` binding (Confetti's own composables) with the sdui experiment's, built
 * from the app's Context, OkHttpClient and AnalyticsLogger. Livery draws only once Remote Config's
 * `livery_enabled` is `true`; until then every conference draws Confetti's own composables and
 * Livery is never built. Its settings are this module's own (BuildConfig), not the app's.
 */
val sduiModule = module {
    single<ConferenceComponents> {
        confettiComponents(
            context = androidContext(),
            okHttp = get(),
            analytics = get(),
            templatesUrl = BuildConfig.TEMPLATES_URL,
            arms = FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = false),
            pullRequestTemplatesUrl = BuildConfig.PULL_REQUEST_TEMPLATES_URL,
        )
    }
}
