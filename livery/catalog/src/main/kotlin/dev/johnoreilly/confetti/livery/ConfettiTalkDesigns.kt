package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.action.valueChangeAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.border
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.onTouchDown
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.MutableRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.layout.createParticles
import ee.schimke.composeai.rccreation.compose.layout.impulse
import ee.schimke.composeai.rccreation.compose.layout.particlesLoop
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloatArray
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.PI

/**
 * Designs made for one speaker or one talk, in the catalog of the conference they're at. Each is
 * picked by a tag, as KotlinConf's keynote is: the app asks for `session=<id>` and `speaker=<id>`
 * first, and a design tagged with it wins over the catalog's design for everyone. Each has a variant
 * of its own, so the plain query's `default` still wins for everyone else.
 *
 * - The talks about Confetti itself draw as their conference's session card, and every press
 *   sprinkles confetti over it ([ConfettiBurst]).
 * - John O'Reilly, who started Confetti, has a card of his own ([CreatorSpeaker]) wherever he speaks.
 */
// Before the designs that read it: a file's properties initialise in order.
/** John O'Reilly's speaker ids: Sessionize's, and droidcon Italy 2025's own. */
private val CREATOR_SPEAKER_IDS = listOf("0392772c-28d4-47f6-bd39-47d743fb4a81", "DZDWL8")

val ConfettiTalkDesigns: List<DesignDef> = listOf(
    // Android Makers 2023: its catalog is the base one, which draws Android Makers' look.
    DesignDef(
        "androidmakers-session-confetti-talk", SessionContract, AndroidMakersLook, "Android Makers: the Confetti talk", "androidmakers",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 160) {
            ConfettiBurst { with(ContractScope(SessionContract, AndroidMakersLook)) { AndroidMakersSession() } }
        }),
        variant = "confetti-talk",
        // The session tag alone, as KotlinConf's talk and keynote: with an audience as well, it tied
        // with Android Makers' own design for every Android Makers 2023 session, and the tie went to
        // whichever template's sha256 sorted first.
        tags = mapOf("session" to ANDROIDMAKERS_2023_CONFETTI_TALK),
    ),
    DesignDef(
        "kotlinconf-session-confetti-talk", SessionContract, KotlinConf, "KotlinConf: the Confetti talk", "kotlinconf",
        templates = listOf(TemplateDef("in-app", IN_APP, 360, 170) { ConfettiBurst(corner = 20) { KotlinConfSession() } }),
        variant = "confetti-talk",
        tags = mapOf("session" to KOTLINCONF_2023_CONFETTI_TALK),
    ),
) + listOf(Confetti, Droidcon, KotlinConf).flatMap { brand ->
    // Sessionize's id for him at every conference but one, which has its own.
    CREATOR_SPEAKER_IDS.mapIndexed { i, speakerId ->
        DesignDef(
            "${brand.series}-speaker-creator" + if (i == 0) "" else "-$i", SpeakerContract, brand, "John O'Reilly's card", "default",
            templates = listOf(TemplateDef("in-app", IN_APP, 360, 215) { with(ContractScope(SpeakerContract, brand)) { CreatorSpeaker() } }),
            variant = "creator" + if (i == 0) "" else "-$i",
            tags = mapOf("speaker" to speakerId),
        )
    }
}

/** Sessionize's ids for the talks about Confetti, which Confetti keeps as the session ids. */
const val ANDROIDMAKERS_2023_CONFETTI_TALK = "450710"
const val KOTLINCONF_2023_CONFETTI_TALK = "368995"

/** How long one press's confetti flies, in seconds. */
private const val BURST_SECONDS = 1.6f

/** Confetti's own colours: the garland's. */
private val ConfettiColors = listOf(
    Color(0xFFE4572E), Color(0xFFFFC145), Color(0xFF1B998B), Color(0xFF7F52FF), Color(0xFF2196F3), Color(0xFFEA4C89),
)

/** [ConfettiColors] as red, green and blue lists that a piece's colour index looks up. */
private val ConfettiReds = RemoteFloatArray(*ConfettiColors.map { it.red }.toFloatArray())
private val ConfettiGreens = RemoteFloatArray(*ConfettiColors.map { it.green }.toFloatArray())
private val ConfettiBlues = RemoteFloatArray(*ConfettiColors.map { it.blue }.toFloatArray())

/**
 * [content] as it is, with a burst of confetti over it from every press, drawn with Remote
 * Compose's particle system: the press stores the document's animation time and starts an impulse
 * that seeds [pieces] particles (each its own direction, speed, spin, colour and shape) and draws
 * them every frame until the burst lands. Taps still reach [content]'s own actions.
 */
@Composable
fun ConfettiBurst(pieces: Int = 48, corner: Int = 16, content: @Composable () -> Unit) {
    // Long before any press: nothing flies until the first one.
    val pressedAt = remember { MutableRemoteFloat(-1000f) }
    RemoteBox(
        modifier = RemoteModifier
            .fillMaxWidth()
            // Over the card only: a list's next card isn't sprinkled.
            .clip(RemoteRoundedCornerShape(corner.rdp))
            // An expression, not the bare time variable: rc-players' player has no float expression
            // for a bare variable and drops the action ("Missing float action expression").
            .onTouchDown(valueChangeAction(pressedAt, max(RemoteTimeVariables.animationTime, 0f)))
            .drawWithContent {
                drawContent()
                confetti(pressedAt, pieces)
            },
    ) { content() }
}

/** [pieces] of confetti from a press at [pressedAt]: thrown up from the card's middle, then falling. */
private fun RemoteDrawScope.confetti(pressedAt: RemoteFloat, pieces: Int) {
    val dp = 1.rdp.toPx()
    impulse(BURST_SECONDS.rf, pressedAt) {
        val burst = createParticles(pieces) {
            listOf(
                // Direction, in radians from straight up: ±70°.
                (random() * 140f - 70f) * (PI.toFloat() / 180f),
                // Speed, dp/s.
                random() * 280f + 200f,
                // Spin, degrees/s, either way.
                random() * 1800f - 900f,
                // Colour index, 0..5.
                floor(random() * (ConfettiColors.size - 0.001f)),
                // Shape: 1 for a strip (two in three), 0 for a square.
                floor(random() * 1.5f),
            )
        }
        val (direction, speed, spin, colour, strip) = burst
        process {
            particlesLoop(burst) {
                val t = RemoteTimeVariables.animationTime - pressedAt
                // Shrinks away over the burst's last third of a second.
                val alive = clamp((BURST_SECONDS.rf - t) * 3f, 0f, 1f)
                val x = width / 2f + sin(direction) * speed * dp * t
                val y = height * 0.65f - cos(direction) * speed * dp * t + dp * 450f * t * t
                val w = (strip * 4f + 7f) * dp * alive
                val h = (7f - strip * 2.5f) * dp * alive
                val paint = RemotePaint { color = RemoteColor.rgb(ConfettiReds[colour], ConfettiGreens[colour], ConfettiBlues[colour]) }
                rotate(spin * t, RemoteOffset(x, y)) {
                    drawRect(paint, RemoteOffset(x - w / 2f, y - h / 2f), RemoteSize(w, h))
                }
            }
        }
    }
}

/**
 * John O'Reilly's card: Confetti's garland across the top, his photo in a ring of its colours, and
 * a chip that says whose app this is. Fixed colours, so it's the same card in every catalog.
 */
@Composable
context(_: ContractScope<SpeakerContract>)
fun CreatorSpeaker() {
    val ink = Color(0xFF1F1B3A)
    val paper = Color(0xFFFFFBF2)
    val accent = ConfettiColors[0]
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(18.rdp))
            .background(tint(paper, 1f))
            .border(1.5f.rdp, tint(accent, 0.45f), RemoteRoundedCornerShape(18.rdp))
            .drawWithContent {
                drawContent()
                garland()
            }
            .clickable(action { open })
            .padding(start = 14.rdp, top = 16.rdp, end = 14.rdp, bottom = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        RemoteBox(
            modifier = RemoteModifier.size(70.rdp, 70.rdp).clip(RemoteCircleShape).background(tint(ConfettiColors[1], 1f)).padding(3.rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteImage(
                bitmap = image { photo },
                contentDescription = null,
                modifier = RemoteModifier.size(64.rdp, 64.rdp).clip(RemoteCircleShape).background(tint(paper, 1f)),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(3.rdp)) {
            Label(text { name }, tint(ink, 1f), size = 18, weight = FontWeight.Bold, maxLines = 4)
            Label(text { tagline }, tint(ink, 0.7f), size = 13, weight = FontWeight.Normal, maxLines = 3)
            // The sessions line gets the column's full width: beside the chip a long one was cut short.
            Chip("🎊 Made Confetti".rs, tint(accent, 1f), tint(Color.White, 1f), corner = 10)
            Label(text { sessions }, tint(accent, 1f), size = 12, weight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}

/** A row of confetti pieces along the card's top edge. */
private fun RemoteDrawScope.garland() {
    val dp = 1.rdp.toPx()
    val y = dp * 7f
    for (i in 0 until 18) {
        val x = width * ((i + 0.5f) / 18f)
        val paint = RemotePaint { color = tint(ConfettiColors[i % ConfettiColors.size], 0.9f) }
        val wobble = y + dp * (if (i % 2 == 0) -2f else 2f)
        if (i % 3 == 0) {
            drawCircle(paint, dp * 2.4f, RemoteOffset(x, wobble))
        } else {
            rotate(((i * 47) % 120 - 60).toFloat().rf, RemoteOffset(x, wobble)) {
                drawRect(paint, RemoteOffset(x - dp * 4.5f, wobble - dp * 1.5f), RemoteSize(dp * 9f, dp * 3f))
            }
        }
    }
}
