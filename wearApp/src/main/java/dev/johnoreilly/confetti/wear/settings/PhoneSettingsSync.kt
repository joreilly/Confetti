@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.settings

import androidx.compose.ui.graphics.Color
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.ProtoDataStoreHelper.protoFlow
import com.google.android.horologist.data.TargetNodeId.PairedPhone
import com.google.android.horologist.data.WearDataLayerRegistry
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.wear.proto.WearSettings
import dev.johnoreilly.confetti.wear.ui.toColor
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEmpty

@SingleIn(AppScope::class)
@Inject
class PhoneSettingsSync(
    dataLayerRegistry: WearDataLayerRegistry,
    val repository: ConfettiRepository
) {
    val settingsFlow = dataLayerRegistry.protoFlow<WearSettings>(PairedPhone).onEmpty {
        emit(WearSettings())
    }.catch {
        // Fails on robolectric
        emit(WearSettings())
    }

    /**
     * The conference the phone's Confetti app has chosen, or null when it hasn't (or there is no
     * phone). The phone owns the choice: the watch follows it, and asks the phone to change it.
     */
    val phoneConferenceFlow: Flow<String?> =
        settingsFlow.map { it.conference.takeIf { conference -> conference.isNotBlank() } }
            .distinctUntilChanged()

    /** Whether the phone is signed in and shares its sign-in with the watch. */
    val phoneSignedInFlow: Flow<Boolean> =
        settingsFlow.map { it.idToken != null }.distinctUntilChanged()

    val conferenceFlow: Flow<ConferenceSelection> = combine(
        settingsFlow,
        repository.getConferenceFlow()
    ) { phoneSettings, conferenceSetting ->
        if (phoneSettings.conference.isNotBlank()) {
            ConferenceSelection(phoneSettings.conference, phoneSettings.color_scheme?.toColor())
        } else {
            ConferenceSelection(conferenceSetting)
        }
    }
}

data class ConferenceSelection(
    val conference: String,
    val colorScheme: Color? = null
)

