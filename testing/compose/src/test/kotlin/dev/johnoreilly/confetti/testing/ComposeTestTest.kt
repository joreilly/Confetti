package dev.johnoreilly.confetti.testing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.addPermits
import de.infix.testBalloon.framework.core.aroundEachTest
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlin.test.assertFailsWith

val ComposeTestTest by testSuite {
    robolectricTestSuite<ComposeTestTestContent>("SDK 35", testConfig = TestConfig.robolectric { sdk = 35 })
}

internal class ComposeTestTestContent : RobolectricTestSuiteContent({
    testFixture { ComposeFixture() } asContextForEach {
        val fails = TestConfig
            .addPermits(TestConfig.Permit.WrapperWithoutInnerInvocation)
            .aroundEachTest { test -> assertFailsWith<AssertionError> { test() } }
        composeTest("failsWhenItsActionDoes", testConfig = fails) {
            compose.setContent { BasicText("here") }
            compose.onNode(hasText("missing")).assertIsDisplayed()
        }
    }

    testFixture { CounterFixture() } asContextForEach {
        for (test in listOf("eachTestHasAFixtureOfItsOwn", "andDrawsItAgain")) {
            composeTest(test) {
                showCounter()
                compose.onNode(hasText("0 clicks")).performClick()
                compose.onNode(hasText("1 clicks")).assertIsDisplayed()
            }
        }
    }
})

private class CounterFixture : ComposeFixture() {
    private var clicks by mutableIntStateOf(0)

    fun showCounter() = compose.setContent { BasicText("$clicks clicks", Modifier.clickable { clicks++ }) }
}
