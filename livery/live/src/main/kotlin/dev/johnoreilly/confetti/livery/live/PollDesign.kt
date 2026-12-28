@file:OptIn(ExperimentalRcStructuredData::class)

package dev.johnoreilly.confetti.livery.live

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteText
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.height
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.composeai.rcdata.ExperimentalRcStructuredData
import ee.schimke.composeai.rcdata.creation.RemoteData
import ee.schimke.composeai.rcdata.creation.RemoteForEach
import ee.schimke.composeai.rcdata.creation.getValue
import ee.schimke.livery.live.LiveValues
import ee.schimke.livery.live.action

private val RemoteData<PollCard>.question by PollCard::question
private val RemoteData<PollCard>.status by PollCard::status
private val RemoteData<PollCard>.note by PollCard::note
private val RemoteData<PollCard>.choices by PollCard::choices
private val RemoteData<PollChoice>.text by PollChoice::text
private val RemoteData<PollChoice>.votes by PollChoice::votes
private val RemoteData<PollChoice>.percent by PollChoice::percent
private val RemoteData<PollChoice>.mine by PollChoice::mine

/** A question over its choices, each on a bar as long as its share of the votes. */
@Composable
@RemoteComposable
fun PollDesign(v: LiveValues<PollCard>) {
    val surface = v.host.color("theme.surface", Color(0xFFF1ECF4))
    val bar = v.host.color("theme.primaryContainer", Color(0xFFD0BCFF))
    val onSurface = v.host.color("theme.onSurface", Color(0xFF1D1B20))
    val primary = v.host.color("theme.primary", Color(0xFF6750A4))
    RemoteColumn(RemoteModifier.fillMaxWidth().padding(16.rdp), verticalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
        RemoteText(v.data.question, color = onSurface, fontSize = 20.rsp, fontWeight = RemoteFontWeight.Bold)
        RemoteForEach(v.data.choices) { choice ->
            RemoteBox(
                RemoteModifier.fillMaxWidth().height(48.rdp).clip(RemoteRoundedCornerShape(12.rdp)).background(surface).clickable(choice.action(PollContract.vote)),
                contentAlignment = RemoteAlignment.CenterStart,
            ) {
                RemoteBox(RemoteModifier.fillMaxWidth(choice.percent.toRemoteFloat() / 100f.rf).height(48.rdp).background(bar))
                RemoteRow(RemoteModifier.fillMaxWidth().padding(horizontal = 12.rdp), verticalAlignment = RemoteAlignment.CenterVertically) {
                    RemoteText(choice.mine.select("✓ ".rs, "".rs), color = primary, fontSize = 16.rsp, fontWeight = RemoteFontWeight.Bold)
                    RemoteText(choice.text, RemoteModifier.weight(1f.rf), color = onSurface, fontSize = 16.rsp)
                    RemoteText(choice.votes.toRemoteString(), color = onSurface, fontSize = 16.rsp, fontWeight = RemoteFontWeight.Medium)
                }
            }
        }
        RemoteText(v.data.status, color = onSurface, fontSize = 13.rsp)
        RemoteText(v.data.note, color = primary, fontSize = 13.rsp)
    }
}
