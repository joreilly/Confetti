package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

/**
 * The assistant for the [engine] chosen in the developer settings.
 *
 * It never falls back from one engine to the other: that would send questions to the cloud without
 * anyone having chosen it. Until the choice has been read, it is the default, on the device.
 */
class SelectableConferenceAssistant(
    private val engine: Flow<AssistantEngine>,
    private val onDevice: ConferenceAssistant,
    private val cloud: ConferenceAssistant,
    scope: CoroutineScope,
) : ConferenceAssistant {

    private val selected = engine.stateIn(scope, SharingStarted.Eagerly, AssistantEngine.Default)

    override val current: ConferenceAssistant get() = assistant(selected.value)

    override suspend fun chosen(): ConferenceAssistant = assistant(engine.first())

    override val offersEngines: Boolean get() = true

    override val description: String get() = current.description

    override suspend fun availability(): Availability = chosen().availability()

    override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat =
        current.startChat(conference, history)

    private fun assistant(engine: AssistantEngine) = when (engine) {
        AssistantEngine.ON_DEVICE -> onDevice
        AssistantEngine.CLOUD -> cloud
    }
}
