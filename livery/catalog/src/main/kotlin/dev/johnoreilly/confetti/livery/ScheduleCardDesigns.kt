package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.modifier.width
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri

/*
 * A session in the schedule grid (`confetti/schedule-card@1`): the title from the top, and at the
 * bottom a button for each speaker that opens their page ([SpeakerButton]). The conferences share the
 * layout and take their surface, type and photo frame from the same cards their chat items do
 * ([ChatItemLook]).
 *
 * A card is as tall as its session is long, so a design has a template for each of four heights,
 * and the app asks for the one that fits: a talk stacks its speakers, a 20-minute one puts them side
 * by side, a lightning talk is its title, and a 5-minute one is a single line of it.
 */

private class ScheduleLook(
    val card: ChatItemLook,
    val corner: Int,
    val speaker: SpeakerButtonLook,
    /** The card's own fill and corners, where the chat item's don't suit a card this size. */
    val surface: RemoteModifier.(BrandColors) -> RemoteModifier = card.surface,
    /** A rule in the conference's colour down the edge, where the session has no track of its own. */
    val rule: Boolean = false,
)

private val ConfettiSchedule = ScheduleLook(ConfettiChatItem, corner = 12, speaker = ConfettiSpeakerButton)
private val DroidconSchedule = ScheduleLook(
    DroidconChatItem, corner = 6, speaker = DroidconSpeakerButton,
    // The chat item's rule is a second fill under the card, which shows as a hairline round its corners.
    surface = { c -> clip(RemoteRoundedCornerShape(6.rdp)).background(c.surface) },
    rule = true,
)
private val KotlinConfSchedule = ScheduleLook(KotlinConfChatItem, corner = 16, speaker = KotlinConfSpeakerButton)
private val AndroidMakersSchedule = ScheduleLook(AndroidMakersChatItem, corner = 14, speaker = AndroidMakersSpeakerButton)
private val DevFestSchedule = ScheduleLook(DevFestChatItem, corner = 12, speaker = DevFestSpeakerButton)

val ScheduleCardDesigns: List<DesignDef> = listOf(
    scheduleCard(Confetti, "Confetti", "default", ConfettiSchedule),
    scheduleCard(Droidcon, "droidcon", "default", DroidconSchedule),
    scheduleCard(KotlinConf, "KotlinConf", "kotlinconf", KotlinConfSchedule),
    // In the base catalog, for the conferences their audience matches, as their other designs are.
    scheduleCard(AndroidMakersLook, "Android Makers", "androidmakers", AndroidMakersSchedule, id = "androidmakers"),
    scheduleCard(DevFestLook, "DevFest", "devfest", DevFestSchedule, id = "devfest"),
)

/** The shortest card that stacks its speakers under a two-line title, and the shortest with room for one row of them. */
private const val TALL_DP = 116
private const val MEDIUM_DP = 74

/** The shortest card with room for a line of its title and the padding round it. */
private const val SHORT_DP = 28

/** The largest a speaker's photo is drawn, in dp: the one size every photo of a card is kept at. */
private const val PHOTO = 24

private enum class Height { Tall, Medium, Short, Line }

/** [id]: null for a series' own design, else the look's name, also its variant and its conferences' id prefix. */
private fun scheduleCard(brand: ConferenceBrand, title: String, example: String, look: ScheduleLook, id: String? = null): DesignDef {
    fun template(name: String, target: String, heightDp: Int, height: Height) = TemplateDef(name, target, 276, heightDp) {
        with(ContractScope(ScheduleCardContract, brand)) { ScheduleTile(look, height) }
    }
    return DesignDef(
        "${id ?: brand.series}-schedule-card", ScheduleCardContract, brand, "$title schedule card", example,
        listOf(
            template("in-app", inAppGrid(minHeightDp = TALL_DP), 156, Height.Tall),
            template("in-app-medium", inAppGrid(minHeightDp = MEDIUM_DP, maxHeightDp = TALL_DP - 1), 76, Height.Medium),
            template("in-app-short", inAppGrid(minHeightDp = SHORT_DP, maxHeightDp = MEDIUM_DP - 1), 36, Height.Short),
            template("in-app-line", inAppGrid(maxHeightDp = SHORT_DP - 1), 16, Height.Line),
        ),
        variant = id ?: "default",
        audience = id?.let { mapOf(ConferenceSeries.CONFERENCE_FACT to "$it*") }.orEmpty(),
    )
}

@Composable
context(_: ContractScope<ScheduleCardContract>)
private fun ScheduleTile(look: ScheduleLook, height: Height) {
    val c = look.card.colors()
    val surface = look.surface
    val bookmarked = flag { bookmarked }
    val vertical = when (height) {
        Height.Tall -> 8
        Height.Medium -> 6
        Height.Short -> 4
        Height.Line -> 0
    }
    RemoteBox(
        modifier = RemoteModifier
            .fillMaxSize()
            .surface(c)
            .drawWithContent {
                drawContent()
                dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = look.corner)
            }
            .clickable(action { open }),
    ) {
        if (look.rule) RemoteBox(RemoteModifier.width(4.rdp).fillMaxSize().background(c.primary)) {}
        // The session's track down the edge: clear without one.
        RemoteBox(RemoteModifier.width(4.rdp).fillMaxSize().background(inputColor(ScheduleCardContract.track))) {}
        if (height == Height.Line) {
            RemoteBox(
                RemoteModifier.fillMaxSize().padding(start = 12.rdp, end = 18.rdp),
                contentAlignment = RemoteAlignment.CenterStart,
            ) {
                Label(text { title }, c.onSurface, size = 10, weight = look.card.titleWeight)
            }
        } else RemoteColumn(RemoteModifier.fillMaxSize().padding(start = 12.rdp, top = vertical.rdp, end = 10.rdp, bottom = vertical.rdp)) {
            Label(
                text { title }, c.onSurface,
                size = if (height == Height.Tall) 15 else if (height == Height.Medium) 13 else 12,
                weight = look.card.titleWeight,
                maxLines = if (height == Height.Tall) 4 else 2,
                // Takes what the speakers leave, so they sit at the bottom under a short title too.
                modifier = RemoteModifier.weight(1f.rf).fillMaxWidth().padding(end = 8.rdp),
            )
            when (height) {
                Height.Tall -> StackedSpeakers(look, c)
                Height.Medium -> SpeakerRow(look, c)
                Height.Short, Height.Line -> {}
            }
        }
    }
}

@Composable
context(_: ContractScope<ScheduleCardContract>)
private fun StackedSpeakers(look: ScheduleLook, c: BrandColors) {
    val C = ScheduleCardContract
    val count = listCount(C.speakers)
    for (i in 0 until C.MAX_SPEAKERS) {
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth().visibility(count.isGreaterThan(i.ri).visibleIf()).padding(top = 4.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            Speaker(look, c, i, photoDp = PHOTO)
            if (i == C.MAX_SPEAKERS - 1) More(c)
        }
    }
}

@Composable
context(_: ContractScope<ScheduleCardContract>)
private fun SpeakerRow(look: ScheduleLook, c: BrandColors) {
    val C = ScheduleCardContract
    val count = listCount(C.speakers)
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().visibility(count.isGreaterThan(0.ri).visibleIf()),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        for (i in 0 until C.MAX_SPEAKERS) {
            RemoteBox(RemoteModifier.weight(1f.rf).visibility(count.isGreaterThan(i.ri).visibleIf())) { Speaker(look, c, i, photoDp = 20) }
        }
        More(c)
    }
}

@Composable
context(_: ContractScope<ScheduleCardContract>)
private fun Speaker(look: ScheduleLook, c: BrandColors, index: Int, photoDp: Int) {
    val C = ScheduleCardContract
    SpeakerButton(
        look.speaker, c,
        name = listText(C.speakers, index, C.speakerName),
        photo = inputImage(C.photos[index], PHOTO),
        open = action({ openSpeaker }, listText(C.speakers, index, C.speakerId)),
        photoDp = photoDp,
    )
}

/** How many more speakers there are, after the last one's card. */
@Composable
context(_: ContractScope<ScheduleCardContract>)
private fun More(c: BrandColors) {
    val more = text { more }
    Label(more, c.muted, size = 12, weight = FontWeight.Medium, modifier = RemoteModifier.visibility(more.isNotEmpty.visibleIf()))
}
