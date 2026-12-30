package dev.johnoreilly.confetti.testing

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.v2.runComposeUiTest
import de.infix.testBalloon.framework.core.Test
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.TestFixture
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.shared.TestElementName
import de.infix.testBalloon.framework.shared.TestRegistering

/**
 * A fixture whose tests draw with Compose:
 *
 * ```
 * testFixture { GridFixture() } asContextForEach {
 *     composeTest("showsEveryRoom") { compose.setContent { … } }
 * }
 * ```
 *
 * [compose] is there while the test runs, so not yet in the fixture's `init`, and no longer in its
 * `close`.
 */
open class ComposeFixture {
    lateinit var compose: ComposeUiTest
        private set

    internal fun drawWith(compose: ComposeUiTest) {
        this.compose = compose
    }
}

/** A test that draws with Compose, in the test environment Compose itself brings: no JUnit rule. */
@TestRegistering
fun <Fixture : ComposeFixture> TestFixture.Scope<suspend Fixture.(Test.ExecutionScope) -> Unit>.composeTest(
    @TestElementName name: String,
    testConfig: TestConfig = TestConfig,
    action: suspend Fixture.() -> Unit,
) = test(
    name,
    // Compose brings a test scope of its own, with its own clock.
    TestConfig.testScope(isEnabled = false).chainedWith(testConfig),
) {
    runComposeUiTest {
        drawWith(this)
        action()
    }
}
