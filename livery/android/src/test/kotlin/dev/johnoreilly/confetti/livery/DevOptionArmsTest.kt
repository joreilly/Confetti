package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.testSuite
import org.junit.Assert.assertEquals

val DevOptionArmsTest by testSuite {
    testFixture { DevOptionArmsTestFixture() } closeWith { reset() } asContextForEach {
        test("withNoOverrideRemoteConfigDecides") {
            assertEquals(SduiExperiment.NATIVE, remoteConfigNative.arm("droidcon"))
        }

        test("theOverrideWinsEitherWay") {
            ConfettiLiveryDevOptions.armOverride = true
            assertEquals(SduiExperiment.LIVERY, remoteConfigNative.arm("droidcon"))
            ConfettiLiveryDevOptions.armOverride = false
            assertEquals(SduiExperiment.NATIVE, DevOptionArms { SduiExperiment.LIVERY }.arm("droidcon"))
        }

        /** Previewing a pull request's catalogs draws them, even with the override off. */
        test("aPreviewDrawsLivery") {
            ConfettiLiveryDevOptions.armOverride = false
            ConfettiLiveryDevOptions.previewPullRequest = 2141
            assertEquals(SduiExperiment.LIVERY, remoteConfigNative.arm("kotlinconf"))
        }

        test("aPullRequestsCatalogUrl") {
            assertEquals(
                "https://raw.githubusercontent.com/joreilly/Confetti/refs/heads/livery-review/pr-2141-droidcon/channel/",
                pullRequestCatalogUrl(BuildConfig.PULL_REQUEST_TEMPLATES_URL, 2141, "droidcon"),
            )
        }
    }
}

private class DevOptionArmsTestFixture {
    val remoteConfigNative = DevOptionArms { SduiExperiment.NATIVE }

    fun reset() {
        ConfettiLiveryDevOptions.armOverride = null
        ConfettiLiveryDevOptions.previewPullRequest = null
    }
}
