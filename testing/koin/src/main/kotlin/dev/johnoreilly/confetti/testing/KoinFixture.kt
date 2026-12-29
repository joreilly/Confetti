package dev.johnoreilly.confetti.testing

import de.infix.testBalloon.framework.core.TestFixture
import de.infix.testBalloon.framework.core.TestSuite
import de.infix.testBalloon.framework.core.TestSuiteScope
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin

/**
 * A `testFixture` for tests that use the global Koin: once the tests are done with [value], it's
 * closed (if it is [AutoCloseable]) and then Koin is stopped, so the next can start its own. That
 * also happens when a test fails, or when [value] does after starting Koin.
 *
 * ```
 * koinFixture { WidgetsFixture() } asContextForEach {
 *     test("drawsItsWidget") { … }
 * }
 * ```
 *
 * Either [value] starts Koin, or the application under test already did. It isn't started for you:
 * Koin's compiler plugin checks the definitions where `startKoin` is called.
 *
 * Don't add a `closeWith`, which would replace the one that stops Koin. Where Koin runs in a
 * Robolectric sandbox, call this in its `RobolectricTestSuiteContent`: outside, Koin is another one.
 */
fun <Value : Any> TestSuiteScope.koinFixture(value: suspend TestSuite.() -> Value): TestFixture<Value> =
    testFixture {
        try {
            value()
        } catch (failure: Throwable) {
            stopKoin()
            throw failure
        }
    } closeWith {
        try {
            (this as? AutoCloseable)?.close()
        } finally {
            stopKoin()
        }
    }

/** A [koinFixture] for an application under test that starts Koin itself: `get<PhotoCache>()` is the app's. */
fun TestSuiteScope.koinFixture(): TestFixture<AppKoin> = koinFixture { AppKoin }

/**
 * The Koin that the application under test started. Look its types up through this: Koin's compiler
 * plugin checks a direct `GlobalContext.get().get()` against the modules that the tests start
 * themselves, which don't have the app's definitions.
 */
object AppKoin {
    val koin: Koin get() = GlobalContext.get()

    inline fun <reified T : Any> get(): T = koin.get()
}
