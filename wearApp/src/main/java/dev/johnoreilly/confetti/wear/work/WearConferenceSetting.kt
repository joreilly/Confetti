package dev.johnoreilly.confetti.wear.work

import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.work.ConferenceSetting
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Inject
class WearConferenceSetting(
    val phoneSettingsSync: PhoneSettingsSync,
    repository: ConfettiRepository,
) : ConferenceSetting(repository) {
    override fun selectedConference(): Flow<String> {
        return phoneSettingsSync.conferenceFlow.map { it.conference }
    }
}