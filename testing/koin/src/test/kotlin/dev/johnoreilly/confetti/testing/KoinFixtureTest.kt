package dev.johnoreilly.confetti.testing

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.addPermits
import de.infix.testBalloon.framework.core.aroundEachTest
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

/** Tests run in order, so each suite's last one sees what the fixture left behind. */
val KoinFixtureTest by testSuite {
    testSuite("eachTestHasAKoinOfItsOwn") {
        var first: Koin? = null
        koinFixture { startCounting() } asContextForEach {
            test("the first") {
                first = this
                assertEquals(1, get<Counter>().next())
            }
            test("the second") {
                assertNotSame(first, this)
                assertEquals(1, get<Counter>().next())
            }
        }
        test("then it's stopped") { assertNull(GlobalContext.getOrNull()) }
    }

    testSuite("theAppsKoinIsTheContext") {
        // Outside the fixture, as an application starts it.
        val startedByTheApp = TestConfig.aroundEachTest { test ->
            startCounting()
            test()
        }
        koinFixture() asContextForEach {
            test("the first", testConfig = startedByTheApp) { assertEquals(1, get<Counter>().next()) }
            test("the second", testConfig = startedByTheApp) { assertEquals(1, get<Counter>().next()) }
        }
        test("then it's stopped") { assertNull(GlobalContext.getOrNull()) }
    }

    testSuite("theValueIsClosedWhileKoinRuns") {
        val closing = Closing()
        koinFixture { closing.also { startCounting() } } asContextForEach {
            test("open") { assertNull(countWhenClosed) }
        }
        test("then it's closed") {
            assertEquals(1, closing.countWhenClosed)
            assertNull(GlobalContext.getOrNull())
        }
    }

    testSuite("koinIsStoppedAfterAFailure") {
        fun failsWith(message: String) = TestConfig
            .addPermits(TestConfig.Permit.WrapperWithoutInnerInvocation)
            .aroundEachTest { test -> assertEquals(message, assertFailsWith<IllegalStateException> { test() }.message) }
        koinFixture { startCounting() } asContextForEach {
            test("of a test", testConfig = failsWith("test")) {
                assertNotNull(GlobalContext.getOrNull())
                error("test")
            }
        }
        test("then it's stopped after the test") { assertNull(GlobalContext.getOrNull()) }

        koinFixture<Koin> {
            startCounting()
            error("fixture")
        } asContextForEach {
            test("of the fixture", testConfig = failsWith("fixture")) { }
        }
        test("then it's stopped after the fixture") { assertNull(GlobalContext.getOrNull()) }

        koinFixture { FailsToClose().also { startCounting() } } asContextForEach {
            test("of closing", testConfig = failsWith("closing")) { }
        }
        test("then it's stopped after closing") { assertNull(GlobalContext.getOrNull()) }
    }
}

private class Counter {
    private var count = 0
    fun next() = ++count
}

private fun startCounting(): Koin = startKoin { modules(module { single { Counter() } }) }.koin

private class Closing : AutoCloseable {
    var countWhenClosed: Int? = null

    override fun close() {
        countWhenClosed = GlobalContext.get().get<Counter>().next()
    }
}

private class FailsToClose : AutoCloseable {
    override fun close() = error("closing")
}
