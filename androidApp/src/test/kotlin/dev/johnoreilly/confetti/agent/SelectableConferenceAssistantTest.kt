package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SelectableConferenceAssistantTest {

    private class Fake(override val description: String, val available: Availability) : ConferenceAssistant {
        override suspend fun availability() = available
        override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat = error("not used")
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val onDevice = Fake("on device", Availability.Unavailable("no Gemini Nano"))
    private val cloud = Fake("cloud", Availability.Available)

    @After fun tearDown() = scope.cancel()

    @Test
    fun `the chosen engine answers, and an unavailable one is not replaced`() = runBlocking {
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

    @Test
    fun `it is on the device until the choice is read`() {
        assertSame(onDevice, SelectableConferenceAssistant(MutableSharedFlow(), onDevice, cloud, scope).current)
    }

    @Test
    fun `chosen waits for the choice`() = runBlocking {
        val engine = MutableSharedFlow<AssistantEngine>()
        val chosen = async(Dispatchers.Unconfined) {
            SelectableConferenceAssistant(engine, onDevice, cloud, scope).chosen()
        }
        engine.emit(AssistantEngine.CLOUD)
        assertSame(cloud, chosen.await())
    }

    @Test
    fun `an unknown stored engine is the default`() {
        assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString("SOMETHING_ELSE"))
        assertEquals(AssistantEngine.ON_DEVICE, AssistantEngine.fromString(null))
    }
}
