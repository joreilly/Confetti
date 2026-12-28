package dev.johnoreilly.confetti.livery.cards.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteText
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.livery.capture.cmp.LiveryValues
import ee.schimke.livery.protocol.ContractDef
import ee.schimke.livery.protocol.Projection

/** A rating as the catalog draws it, published after the app and the poll. */
object RatingContract : ContractDef("confetti/rating-card", major = 1, title = "Rating") {
    val title = string("title", required = true, maxLength = 120)
    val status = string("status", default = "", maxLength = 60)
    val note = string("note", default = "", maxLength = 80)
    val mine = int("mine", default = 0, min = 0, max = 5)
    val rate = action("rate", ANSWER, arg = "stars", maxLength = 1)
    val theme = themeRoles()
}

/** `confetti.rating`, as Confetti's server sends it, onto [RatingContract]. */
val RatingProjection = Projection(
    id = "rating-card",
    kind = "confetti.rating",
    contract = RatingContract.ref,
    inputs = mapOf(
        "title" to "value.title.truncate(120)",
        // One digit after the point: 4.25 is 43 tenths.
        "status" to "value.count == 0 ? 'No ratings yet' : string(int(double(value.average) * 10.0 + 0.5) / 10) + '.' + " +
            "string(int(double(value.average) * 10.0 + 0.5) % 10) + (value.count == 1 ? ' from 1 person' : ' from ' + string(value.count) + ' people')",
        "note" to problem(closed = "Ratings have closed", other = "Your rating couldn't be counted"),
        "mine" to "value.mine == null ? 0 : value.mine",
    ),
    examples = mapOf(
        "rated" to example("""{"title":"How was it?","average":4.25,"count":4,"mine":5}"""),
        "new" to example("""{"title":"How was it?","average":null,"count":0,"mine":null}"""),
    ),
)

@Composable
@RemoteComposable
fun RatingCard(v: LiveryValues) {
    val onSurface = v.color("theme.onSurface", Color(0xFF1D1B20))
    val primary = v.color("theme.primary", Color(0xFF6750A4))
    val mine = v.int(RatingContract.mine)
    CardFrame(v) {
        RemoteText(v.string(RatingContract.title), color = onSurface, fontSize = 18.rsp, fontWeight = RemoteFontWeight.Bold)
        RemoteRow(RemoteModifier.fillMaxWidth(), horizontalArrangement = RemoteArrangement.spacedBy(4.rdp)) {
            for (star in 1..5) {
                RemoteBox(RemoteModifier.size(48.rdp).clickable(v.action(RatingContract.rate, mapOf("stars" to "$star"))), contentAlignment = RemoteAlignment.Center) {
                    RemoteText(mine.isGreaterThan(RemoteInt(star - 1)).select("★".rs, "☆".rs), color = primary, fontSize = 32.rsp)
                }
            }
        }
        RemoteText(v.string(RatingContract.status), color = onSurface, fontSize = 13.rsp)
        RemoteText(v.string(RatingContract.note), color = primary, fontSize = 13.rsp)
    }
}
