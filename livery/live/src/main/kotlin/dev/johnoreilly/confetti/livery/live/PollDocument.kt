@file:OptIn(ExperimentalRcCreationApi::class, ExperimentalRcStructuredData::class, ExperimentalRcWireExtension::class)

package dev.johnoreilly.confetti.livery.live

import ee.schimke.composeai.rccreation.bridge.ExperimentalRcCreationApi
import ee.schimke.composeai.rccreation.bridge.RcDocumentHost
import ee.schimke.composeai.rccreation.bridge.RcExtensionForm
import ee.schimke.composeai.rccreation.bridge.rcDocumentHost
import ee.schimke.composeai.rccreation.common.RcPlatformProfiles
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo
import ee.schimke.composeai.rcdata.ExperimentalRcStructuredData
import ee.schimke.composeai.rcdata.RcDataFeed
import ee.schimke.composeai.rcdata.RcDataStep
import ee.schimke.composeai.rcdata.RcJson
import ee.schimke.composeai.rcdata.RcStructuredData
import ee.schimke.composeai.rcdata.creation.RcDataFeeds
import ee.schimke.composeai.rcdata.rcDataPath
import ee.schimke.composeai.rcplayer.editstream.RcStreamOptions
import ee.schimke.composeai.rcplayer.protocol.ExperimentalRcWireExtension
import ee.schimke.composeai.rcplayer.protocol.RcWireExtensions
import ee.schimke.composeai.rcreactive.rcJsonChanges
import ee.schimke.livery.live.LiveContract
import ee.schimke.livery.live.LiveValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * The poll as one person sees it, for a server to stream: [PollDesign] again, with each of [cards]
 * written into it. What is sent is an ordinary Remote Compose document and its changes, so the
 * player needs neither the data, nor its extension, nor any code for polls. A tap calls [vote].
 */
suspend fun CoroutineScope.pollDocument(display: RemoteCreationDisplayInfo, cards: Flow<PollCard>, vote: (optionId: String) -> Unit): RcDocumentHost {
    var shown = JSON.encodeToJsonElement(PollCard.serializer(), cards.first())
    val feeds = RcDataFeeds(listOf(RcDataFeed(LiveContract.SOURCE, RcJson, RcJson.parse(shown.toString())))) { event ->
        (event.path.lastOrNull() as? RcDataStep.Key)?.let { vote(it.value) }
    }
    launch {
        cards.collect { card ->
            val next = JSON.encodeToJsonElement(PollCard.serializer(), card)
            val changes = rcJsonChanges(shown, next, KEYS)
            if (changes.isNotEmpty()) feeds.change(LiveContract.SOURCE, changes)
            shown = next
        }
    }
    return rcDocumentHost(
        display,
        options = RcStreamOptions(extensions = RcWireExtensions(RcStructuredData)),
        profile = RcPlatformProfiles.ANDROIDX.withVendorExtensions(),
        extensions = listOf(feeds),
        extensionForm = RcExtensionForm.Flattened,
    ) { PollDesign(LiveValues.of(PollContract)) }
}

private val JSON = Json { encodeDefaults = true }
private val KEYS = mapOf(rcDataPath(".choices") to RcDataStep.Field("id"))
