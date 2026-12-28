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
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.composeai.rcdata.ExperimentalRcStructuredData
import ee.schimke.composeai.rcdata.creation.RemoteData
import ee.schimke.composeai.rcdata.creation.RemoteForEach
import ee.schimke.composeai.rcdata.creation.get
import ee.schimke.composeai.rcdata.creation.getValue
import ee.schimke.composeai.rcdata.creation.value
import ee.schimke.livery.live.LiveValues
import ee.schimke.livery.live.action

private val RemoteData<SessionList>.note by SessionList::note
private val RemoteData<SessionList>.sessions by SessionList::sessions
private val RemoteData<SessionRow>.title by SessionRow::title
private val RemoteData<SessionRow>.speakers by SessionRow::speakers
private val RemoteData<SessionRow>.where by SessionRow::where
private val RemoteData<SessionRow>.bookmarked by SessionRow::bookmarked

/** The list as one document: the row is written once, and the document repeats it for the data it has. */
@Composable
@RemoteComposable
fun LiveSessionsDesign(v: LiveValues<SessionList>) {
    val c = LiveSessionsContract
    val surface = v.host.color("theme.surface", Color(0xFFF7F2FA))
    val onSurface = v.host.color("theme.onSurface", Color(0xFF1D1B20))
    val primary = v.host.color("theme.primary", Color(0xFF6750A4))
    RemoteColumn(RemoteModifier.fillMaxWidth().padding(16.rdp), verticalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
        RemoteText(v.data[SessionList::title].value, color = onSurface, fontSize = 22.rsp, fontWeight = RemoteFontWeight.Bold)
        RemoteText(v.data.note, color = primary, fontSize = 13.rsp)
        RemoteForEach(v.data.sessions) { session ->
            RemoteRow(
                RemoteModifier.fillMaxWidth().clip(RemoteRoundedCornerShape(12.rdp)).background(surface).clickable(session.action(c.open)).padding(12.rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                RemoteColumn(RemoteModifier.weight(1.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
                    RemoteText(session.title, color = onSurface, fontSize = 16.rsp, fontWeight = RemoteFontWeight.Medium)
                    RemoteText(session.speakers, color = onSurface, fontSize = 13.rsp)
                    RemoteText(session.where, color = primary, fontSize = 13.rsp)
                }
                RemoteBox(RemoteModifier.size(48.rdp).clickable(session.action(c.bookmark)), contentAlignment = RemoteAlignment.Center) {
                    RemoteText(session.bookmarked.select("★".rs, "☆".rs), color = primary, fontSize = 24.rsp)
                }
            }
        }
    }
}
