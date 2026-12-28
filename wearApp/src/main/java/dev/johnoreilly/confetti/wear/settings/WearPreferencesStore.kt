package dev.johnoreilly.confetti.wear.settings

import android.content.Context
import dev.johnoreilly.confetti.wear.proto.WearPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

class WearPreferencesStore(
    val context: Context,
    coroutineScope: CoroutineScope
) {
    val dataStore = context.wearPreferencesStore

    /** Whether the app may use the watch's own LTE. Off until it's turned on in the settings. */
    suspend fun allowLte(): Boolean = dataStore.data.first().networkPreferences?.allowLte ?: false

    val preferences: StateFlow<WearPreferences> = dataStore.data.stateIn(
        coroutineScope, started = SharingStarted.Eagerly, WearPreferences()
    )
}