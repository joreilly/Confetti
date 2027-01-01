package dev.johnoreilly.confetti.work

import dev.johnoreilly.confetti.ConfettiRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow

@Inject
open class ConferenceSetting(
    val repository: ConfettiRepository
) {
    open fun selectedConference(): Flow<String> {
        return repository.getConferenceFlow()
    }
}