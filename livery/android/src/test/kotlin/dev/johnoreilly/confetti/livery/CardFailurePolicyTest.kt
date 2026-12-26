package dev.johnoreilly.confetti.livery

import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import ee.schimke.livery.compose.CardFailurePolicy
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** What a Livery card does in each build when its player can't draw it. */
val CardFailurePolicyTest by testSuite {
    robolectricTestSuite<CardFailurePolicyTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
        },
    )
}

internal class CardFailurePolicyTestContent : RobolectricTestSuiteContent({
    testFixture { CardFailurePolicyTestFixture() } asContextForEach {
        /** Release: the slot draws Confetti's own composable, never a crash. */
        test("releaseFallsBackToTheAppsOwnCard") {
            assertEquals(CardFailurePolicy.Fallback, cardFailurePolicy(debug = false))
        }

        /** Debug: the broken design shows a warning in its place, for whoever is testing it. */
        test("debugShowsAWarning") {
            assertTrue(cardFailurePolicy(debug = true) is CardFailurePolicy.Warning)
        }

        /** The app's styling carries the policy to every slot's host. */
        test("theAppsStylingCarriesThePolicy") {
            val styling = confettiLiveryStyling(
                ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics,
                refresh = false, failurePolicy = CardFailurePolicy.Fallback,
            )
            assertEquals(CardFailurePolicy.Fallback, styling.failurePolicy)
        }
    }
})

private class CardFailurePolicyTestFixture {
    val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) = Unit
    }
}
