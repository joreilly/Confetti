package dev.johnoreilly.confetti.livery

import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import ee.schimke.livery.compose.CardFailurePolicy
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a Livery card does in each build when its player can't draw it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CardFailurePolicyTest {
    private val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) = Unit
    }

    /** Release: the slot draws Confetti's own composable, never a crash. */
    @Test fun releaseFallsBackToTheAppsOwnCard() {
        assertEquals(CardFailurePolicy.Fallback, cardFailurePolicy(debug = false))
    }

    /** Debug: the broken design shows a warning in its place, for whoever is testing it. */
    @Test fun debugShowsAWarning() {
        assertTrue(cardFailurePolicy(debug = true) is CardFailurePolicy.Warning)
    }

    /** The app's styling carries the policy to every slot's host. */
    @Test fun theAppsStylingCarriesThePolicy() {
        val styling = confettiLiveryStyling(
            ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics,
            refresh = false, failurePolicy = CardFailurePolicy.Fallback,
        )
        assertEquals(CardFailurePolicy.Fallback, styling.failurePolicy)
    }
}
