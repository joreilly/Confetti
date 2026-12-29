@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.Test
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame

val SelectableConferenceAssistantTest by testSuite {
    test("the chosen engine answers, and an unavailable one is not replaced") {
        val engine = MutableStateFlow(AssistantEngine.ON_DEVICE)
        val assistant = assistant(engine)
        testScope.runCurrent()
        assertSame(onDevice, assistant.current)
        assertEquals(onDevice.available, assistant.availability())

        val held = assistant.current
        engine.value = AssistantEngine.CLOUD
        testScope.runCurrent()
        assertSame(cloud, assistant.current)
        assertEquals(Availability.Available, assistant.availability())
        // A conversation that is already open keeps its engine.
        assertEquals("on device", held.description)
    }

    test("it is on the device until the choice is read") {
        val assistant = assistant(MutableSharedFlow())
        testScope.runCurrent()
        assertSame(onDevice, assistant.current)
    }

    test("chosen waits for the choice") {
        val engine = MutableSharedFlow<AssistantEngine>()
        val chosen = async { assistant(engine).chosen() }
        testScope.runCurrent()
        assertFalse(chosen.isCompleted)

        engine.emit(AssistantEngine.CLOUD)
        assertSame(cloud, chosen.await())
    }

    test("an unknown stored engine is the default") {
        assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString("SOMETHING_ELSE"))
        assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString(null))
    }
}

/** Reads [engine] on the test's own scope, which ends with the test. */
private fun Test.ExecutionScope.assistant(engine: Flow<AssistantEngine>) =
    SelectableConferenceAssistant(engine, onDevice, cloud, testScope.backgroundScope)

private val onDevice = Fake("on device", Availability.Unavailable("no Gemini Nano"))
private val cloud = Fake("cloud", Availability.Available)

private class Fake(override val description: String, val available: Availability) : ConferenceAssistant {
    override suspend fun availability() = available
    override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat = error("not used")
}
