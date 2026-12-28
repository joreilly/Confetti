package dev.johnoreilly.confetti.livery.cards.catalog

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
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.rc
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.livery.capture.cmp.LiveryValues
import ee.schimke.livery.protocol.ContractDef
import ee.schimke.livery.protocol.Projection
import ee.schimke.livery.protocol.ProjectionExample
import kotlinx.serialization.json.Json

/** A poll as the catalog draws it. The app has none of this file. */
object PollContract : ContractDef("confetti/poll-card", major = 1, title = "Poll") {
    val question = string("question", required = true, maxLength = 120)
    val status = string("status", default = "", maxLength = 60)
    val note = string("note", default = "", maxLength = 80)
    val options = list("options", max = 6) {
        string("id", required = true, maxLength = 64)
        string("text", required = true, maxLength = 80)
        string("votes", required = true, maxLength = 12)
        int("percent", min = 0, max = 100, default = 0)
        bool("mine", default = false)
    }
    val vote = action("vote", ANSWER, arg = "option", maxLength = 64)
    val theme = themeRoles()
}

/** `confetti.poll`, as Confetti's server sends it, onto [PollContract]. */
val PollProjection = Projection(
    id = "poll-card",
    kind = "confetti.poll",
    contract = PollContract.ref,
    inputs = mapOf(
        "question" to "value.question.truncate(120)",
        "status" to "(value.votes == 1 ? '1 vote' : string(value.votes) + ' votes') + (value.closed ? ' · closed' : '')",
        "note" to problem(closed = "This poll has closed", other = "Your vote couldn't be counted"),
    ),
    lists = mapOf(
        "options" to "value.options.map(o, {'id': o.id, 'text': o.text.truncate(80), 'votes': string(o.votes), " +
            "'percent': value.votes == 0 ? 0 : (o.votes * 200 + value.votes) / (value.votes * 2), 'mine': value.?myVote.orValue(null) == o.id})",
    ),
    examples = mapOf(
        "open" to example("""{"question":"What next?","closed":false,"myVote":"a","votes":3,"options":[{"id":"a","text":"Kotlin","votes":2},{"id":"b","text":"Swift","votes":1}]}"""),
        "new" to example("""{"question":"What next?","closed":false,"myVote":null,"votes":0,"options":[{"id":"a","text":"Kotlin","votes":0}]}"""),
        "refused" to example("""{"question":"What next?","closed":true,"myVote":null,"votes":1,"options":[{"id":"a","text":"Kotlin","votes":1}]}""", """{"problem":"CLOSED"}"""),
    ),
)

@Composable
@RemoteComposable
fun PollCard(v: LiveryValues) {
    val onSurface = v.color("theme.onSurface", Color(0xFF1D1B20))
    val primary = v.color("theme.primary", Color(0xFF6750A4))
    val options = PollContract.options
    val count = v.count(options)
    CardFrame(v) {
        RemoteText(v.string(PollContract.question), color = onSurface, fontSize = 18.rsp, fontWeight = RemoteFontWeight.Bold)
        for (i in 0 until options.spec.max) {
            RemoteColumn(
                RemoteModifier.fillMaxWidth().visibility(count.isGreaterThan(RemoteInt(i)).toRemoteInt())
                    .clip(RemoteRoundedCornerShape(12.rdp))
                    .clickable(v.action(PollContract.vote, v.string(options, i, options.field("id"))))
                    .padding(vertical = 8.rdp),
                verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
            ) {
                RemoteRow(RemoteModifier.fillMaxWidth(), horizontalArrangement = RemoteArrangement.SpaceBetween, verticalAlignment = RemoteAlignment.CenterVertically) {
                    RemoteRow {
                        RemoteText(v.bool(options, i, options.field("mine")).select("✓ ".rs, "".rs), color = primary, fontSize = 16.rsp, fontWeight = RemoteFontWeight.Bold)
                        RemoteText(v.string(options, i, options.field("text")), color = onSurface, fontSize = 16.rsp)
                    }
                    RemoteText(v.string(options, i, options.field("votes")), color = onSurface, fontSize = 16.rsp, fontWeight = RemoteFontWeight.Medium)
                }
                RemoteBox(RemoteModifier.fillMaxWidth().height(8.rdp).clip(RemoteRoundedCornerShape(4.rdp)).background(Color(0x1F79747E).rc)) {
                    RemoteBox(RemoteModifier.fillMaxWidth(v.int(options, i, options.field("percent")).toRemoteFloat() / 100f.rf).height(8.rdp).clip(RemoteRoundedCornerShape(4.rdp)).background(primary))
                }
            }
        }
        RemoteText(v.string(PollContract.status), color = onSurface, fontSize = 13.rsp)
        RemoteText(v.string(PollContract.note), color = primary, fontSize = 13.rsp)
    }
}

/** Written out, as a catalog would: it is in another place than the app, and can't use its code. */
internal const val ANSWER = "app:answer-card"

/** What to say about the app's `problem`, if it has one: the words are the catalog's too. */
internal fun problem(closed: String, other: String): String {
    fun text(words: String) = "'" + words.replace("'", "\\'") + "'"
    return "!has(context.problem) ? '' : context.problem == 'CLOSED' ? ${text(closed)} : context.problem == 'SIGN_IN_NEEDED' ? 'Sign in to answer' : " +
        "context.problem == 'NOT_SENT' ? ${text("Your answer couldn't be sent")} : ${text(other)}"
}

internal fun example(value: String, context: String = "{}") =
    ProjectionExample(Json.parseToJsonElement(value), Json.decodeFromString(context))

@Composable
@RemoteComposable
internal fun CardFrame(v: LiveryValues, content: @Composable @RemoteComposable () -> Unit) {
    RemoteColumn(
        RemoteModifier.fillMaxWidth().clip(RemoteRoundedCornerShape(16.rdp)).background(v.color("theme.surface", Color(0xFFF1ECF4))).padding(16.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) { content() }
}
