package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame

val SelectableConferenceAssistantTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    testFixture { SelectableConferenceAssistantTestFixture() } closeWith { tearDown() } asContextForEach {
        test("the chosen engine answers, and an unavailable one is not replaced") {
            val engine = MutableStateFlow(AssistantEngine.ON_DEVICE)
            val assistant = SelectableConferenceAssistant(engine, onDevice, cloud, scope)
            assertSame(onDevice, assistant.current)
            assertEquals(onDevice.available, assistant.availability())

            val held = assistant.current
            engine.value = AssistantEngine.CLOUD
            assertSame(cloud, assistant.current)
            assertEquals(Availability.Available, assistant.availability())
            // A conversation that is already open keeps its engine.
            assertEquals("on device", held.description)
        }

        test("it is on the device until the choice is read") {
            assertSame(onDevice, SelectableConferenceAssistant(MutableSharedFlow(), onDevice, cloud, scope).current)
        }

        test("an unknown stored engine is the default") {
            assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString("SOMETHING_ELSE"))
            assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString(null))
        }
    }
}

private class SelectableConferenceAssistantTestFixture {
    val scope = CoroutineScope(Dispatchers.Unconfined)
    val onDevice = Fake("on device", Availability.Unavailable("no Gemini Nano"))
    val cloud = Fake("cloud", Availability.Available)

    fun tearDown() = scope.cancel()
}

private class Fake(override val description: String, val available: Availability) : ConferenceAssistant {
    override suspend fun availability() = available
    override fun startChat(conference: String): ConferenceAssistant.Chat = error("not used")
}
