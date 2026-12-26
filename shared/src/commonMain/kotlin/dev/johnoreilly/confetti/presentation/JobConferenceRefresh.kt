package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.ApolloClientCache
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.work.updateCache
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Inject
class JobConferenceRefresh(
    private val confettiRepository: ConfettiRepository,
    private val apolloClientCache: ApolloClientCache,
) {
    private val coroutineScope: CoroutineScope = MainScope()

    private var refreshJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        coroutineScope.launch {
            updateCache(
                true,
                fetchImages = false,
                conference = confettiRepository.getConferenceFlow().first(),
                apolloClientCache = apolloClientCache,
                cacheImages = null
            )
        }
    }
}