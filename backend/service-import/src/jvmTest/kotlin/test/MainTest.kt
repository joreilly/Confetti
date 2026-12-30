package test

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.backend.import.Sessionize.importDroidconLondon2024
import dev.johnoreilly.confetti.backend.import.SwiftConnection
import kotlinx.coroutines.runBlocking

val MainTest by testSuite {
    test("test", testConfig = TestConfig.disable()) {
        runBlocking {
            val updated = importDroidconLondon2024()
            println("Updated $updated sessions")
        }
    }
}
