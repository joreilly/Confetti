package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.border
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.height
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs

/*
 * DevFest: every Google Developer Group's festival, in dozens of cities a year. Clean outlined
 * cards on the app's own page, the four-colour bar across the top, and blue as the action colour,
 * red, yellow and green as accents.
 */

/**
 * DevFest's designs: in the base catalog (catalogs/confetti), for every conference whose id
 * starts `devfest` (DevFest Lyon, Nantes, Venice, Warsaw, …), so a new city draws them with
 * nothing added anywhere.
 */
val DevFestDesigns: List<DesignDef> = designs(
    DevFestLook, "devfest", "DevFest",
    header = { with(ContractScope(ConferenceContract, DevFestLook)) { DevFestHeader() } },
    session = { with(ContractScope(SessionContract, DevFestLook)) { DevFestSession() } },
    speaker = { with(ContractScope(SpeakerContract, DevFestLook)) { DevFestSpeaker() } },
    promo = { with(ContractScope(PromoContract, DevFestLook)) { DevFestPromo() } },
    breakRow = { with(ContractScope(BreakContract, DevFestLook)) { DevFestBreak() } },
    topBarTitle = { with(ContractScope(TitleContract, DevFestLook)) { DevFestTitle() } },
    speakerHeader = { with(ContractScope(SpeakerHeaderContract, DevFestLook)) { DevFestSpeakerHeader() } },
    sessionHeader = { with(ContractScope(SessionHeaderContract, DevFestLook)) { DevFestSessionHeader() } },
    section = { with(ContractScope(SectionContract, DevFestLook)) { DevFestSection() } },
    id = "devfest", variant = "devfest",
    audience = mapOf(ConferenceSeries.CONFERENCE_FACT to "devfest*"),
    // At the contracts' limits: a two-line name and tagline, the venue and the button.
    headerHeightDp = 330,
    sessionHeightDp = 190,
    speakerHeightDp = 165,
    promoHeightDp = 250,
    // Six links take two rows under a two-line name.
    speakerHeaderHeightDp = 420,
    // A five-line title, then the time and the room.
    sessionHeaderHeightDp = 300,
)


private val YellowColor = Color(0xFFFBBC04)
private val Yellow = RemoteColor(YellowColor.toArgb())

@Composable
private fun dfColors(): BrandColors = lookColors(DevFestLook)

/** The four-colour bar: blue, red, yellow and green, in equal parts. */
@Composable
internal fun ColourBar(c: BrandColors, height: Int = 6, modifier: RemoteModifier = RemoteModifier.fillMaxWidth()) {
    RemoteRow(modifier = modifier.height(height.rdp)) {
        listOf(c.primary, c.secondary, Yellow, c.tertiary).forEach { colour ->
            RemoteBox(modifier = RemoteModifier.weight(1f.rf).fillMaxSize().background(colour)) {}
        }
    }
}

/** Four dots in the four colours: DevFest's mark beside a title. */
@Composable
internal fun Dots(c: BrandColors, size: Int = 6) {
    RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(3.rdp), verticalAlignment = RemoteAlignment.CenterVertically) {
        listOf(c.primary, c.secondary, Yellow, c.tertiary).forEach { colour ->
            RemoteBox(modifier = RemoteModifier.size(size.rdp, size.rdp).clip(RemoteCircleShape).background(colour)) {}
        }
    }
}

private val Outline = RemoteRoundedCornerShape(12.rdp)

@Composable
private fun RemoteModifier.card(c: BrandColors): RemoteModifier =
    clip(Outline).background(c.surface).border(1.rdp, c.onSurface.copy(alpha = 0.14f.rf), Outline)

@Composable
context(_: ContractScope<ConferenceContract>)
fun DevFestHeader() {
    val c = dfColors()
    // Snow over the holidays (LiveryEffects.kt).
    RemoteColumn(modifier = RemoteModifier.fillMaxWidth().card(c).snowfall(c.muted.copy(alpha = 0.35f.rf))) {
        ColourBar(c)
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(start = 20.rdp, top = 16.rdp, end = 20.rdp, bottom = 20.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Dots(c)
                Label(text { dates }, c.primary, size = 13, weight = FontWeight.Bold)
                LivePill(flag { live }, c.secondary, c.onPrimary, text = "Live")
            }
            Label(text { name }, c.onSurface, size = 30, weight = FontWeight.Bold, maxLines = 3, modifier = RemoteModifier.padding(top = 2.rdp))
            Label(text { tagline }, c.muted, size = 15, weight = FontWeight.Normal, maxLines = 3)
            Label("📍 ".rs + text { location }, c.onSurface, size = 13, weight = FontWeight.Medium, maxLines = 2)
            // Only when the app has somewhere to send people: no URL, no button.
            val ticketsUrl = text { ticketsUrl }
            RemoteBox(
                modifier = RemoteModifier
                    .visibility(ticketsUrl.isNotEmpty.visibleIf())
                    .padding(top = 8.rdp)
                    .clip(RemoteCircleShape)
                    .background(c.primary)
                    .clickable(action({ tickets }, ticketsUrl))
                    .padding(horizontal = 18.rdp, vertical = 8.rdp),
            ) { Label("Get tickets".rs, c.onPrimary, size = 13, weight = FontWeight.SemiBold) }
        }
    }
}

@Composable
context(_: ContractScope<SessionContract>)
fun DevFestSession() {
    val c = dfColors()
    val bookmarked = flag { bookmarked }
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .card(c)
            // An outline in the live colour while it's on.
            .border(1.5f.rdp, liveOutline(flag { live }, c.secondary), Outline)
            // A folded corner while it's bookmarked.
            .drawWithContent {
                drawContent()
                dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = 12)
            }
            .clickable(action { open }),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(start = 16.rdp, top = 12.rdp, end = 4.rdp, bottom = 12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(text { time }, c.primary, size = 12, weight = FontWeight.Bold)
                LivePill(flag { live }, c.secondary, c.onPrimary, text = "Live")
                Label(text { room }, c.muted, size = 12, weight = FontWeight.Medium, maxLines = 2, modifier = RemoteModifier.weight(1f.rf))
            }
            Label(text { title }, c.onSurface, size = 16, weight = FontWeight.SemiBold, maxLines = 6)
            SessionSpeakers(DevFestSpeakerButton, c)
            Chip(text { tag }, tint(DevFestLook.tertiary, 0.14f), c.tertiary, corner = 50, modifier = RemoteModifier.padding(top = 2.rdp))
        }
        RemoteBox(
            modifier = RemoteModifier.padding(end = 4.rdp).size(44.rdp, 44.rdp).bookmarkAction(action { bookmark }, bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("★".rs, "☆".rs), bookmarked.select(Yellow, c.muted), size = 22)
        }
    }
}

@Composable
context(_: ContractScope<SpeakerContract>)
fun DevFestSpeaker() {
    val c = dfColors()
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().card(c).clickable(action { open }).padding(12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        RemoteImage(
            bitmap = image(64) { photo },
            contentDescription = null,
            modifier = RemoteModifier.size(64.rdp, 64.rdp).clip(RemoteCircleShape).background(tint(DevFestLook.primary, 0.12f)),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { name }, c.onSurface, size = 18, weight = FontWeight.SemiBold, maxLines = 3)
            Label(text { tagline }, c.muted, size = 13, weight = FontWeight.Normal, maxLines = 3)
            Label(text { sessions }, c.primary, size = 12, weight = FontWeight.Medium)
        }
    }
}

@Composable
context(_: ContractScope<PromoContract>)
fun DevFestPromo() {
    val c = dfColors()
    RemoteColumn(modifier = RemoteModifier.fillMaxWidth().card(c)) {
        ColourBar(c, height = 4)
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(start = 16.rdp, top = 10.rdp, end = 8.rdp, bottom = 16.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
                Label(text { eyebrow }, c.secondary, size = 12, weight = FontWeight.Bold, modifier = RemoteModifier.weight(1f.rf))
                RemoteBox(
                    modifier = RemoteModifier.size(36.rdp, 36.rdp).clickable(action { dismiss }),
                    contentAlignment = RemoteAlignment.Center,
                ) { Label("✕".rs, c.muted, size = 14) }
            }
            Label(text { headline }, c.onSurface, size = 20, weight = FontWeight.Bold, maxLines = 2, modifier = RemoteModifier.padding(end = 8.rdp))
            Label(text { body }, c.muted, size = 14, weight = FontWeight.Normal, maxLines = 3, modifier = RemoteModifier.padding(end = 8.rdp))
            val url = text { url }
            RemoteBox(
                modifier = RemoteModifier
                    .padding(top = 6.rdp)
                    .clip(RemoteCircleShape)
                    .background(c.primary)
                    .clickable(action({ ctaAction }, url))
                    .padding(horizontal = 18.rdp, vertical = 8.rdp),
            ) { Label(text { cta }, c.onPrimary, size = 13, weight = FontWeight.SemiBold) }
        }
    }
}

/** A break: a yellow-tinted row, the glyph in a yellow circle. */
@Composable
context(_: ContractScope<BreakContract>)
fun DevFestBreak() {
    val c = dfColors()
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(Outline)
            .background(tint(YellowColor, 0.14f))
            .padding(horizontal = 16.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        val coffee = inputBool(BreakContract.coffee)
        val social = inputBool(BreakContract.social)
        RemoteBox(
            modifier = RemoteModifier
                .size(40.rdp, 40.rdp)
                .clip(RemoteCircleShape)
                .background(tint(YellowColor, 0.3f))
                // Steam from the cup on a coffee break, party lights round the 🎉 at a social.
                .drawWithContent {
                    drawContent()
                    breakEffects(coffee, social, steam = c.muted)
                },
            contentAlignment = RemoteAlignment.Center,
        ) { BreakIcon(c.onSurface) }
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { title }, c.onSurface, size = 15, weight = FontWeight.SemiBold, maxLines = 2)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                LivePill(flag { live }, c.secondary, c.onPrimary, text = "Now")
                Label(text { time } + "  ·  ".rs + text { room }, c.muted, size = 12, weight = FontWeight.Normal, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}

/**
 * The top bar's title, centred. No dots: the bar is narrow (between its buttons), and a
 * conference's whole name needs the room.
 */
@Composable
context(_: ContractScope<TitleContract>)
fun DevFestTitle() {
    val c = dfColors()
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
        Label(text { title }, c.onSurface, size = 20, weight = FontWeight.SemiBold)
    }
}

/** The top of a speaker's page: the photo, the name and tagline under it, links as blue outlined pills. */
@Composable
context(_: ContractScope<SpeakerHeaderContract>)
fun DevFestSpeakerHeader() {
    val c = dfColors()
    RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth().padding(vertical = 8.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteImage(
            bitmap = image(140) { photo },
            contentDescription = null,
            modifier = RemoteModifier
                .size(140.rdp, 140.rdp)
                .clip(RemoteCircleShape)
                .background(tint(DevFestLook.primary, 0.12f))
                .photoAction(action { openPhoto }, text { name }),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
        ColourBar(c, height = 4, modifier = RemoteModifier.padding(top = 10.rdp).size(64.rdp, 4.rdp).clip(RemoteCircleShape))
        Label(text { name }, c.onSurface, size = 26, weight = FontWeight.Bold, maxLines = 3, modifier = RemoteModifier.padding(top = 6.rdp))
        Label(text { tagline }, c.muted, size = 15, weight = FontWeight.Medium, maxLines = 2)
        val socials = SpeakerHeaderContract.socials
        val count = listCount(socials)
        for (row in 0 until socials.max / DF_LINKS_PER_ROW) {
            val first = row * DF_LINKS_PER_ROW
            RemoteRow(
                modifier = RemoteModifier.visibility(count.isGreaterThan(first.ri).visibleIf()).padding(top = 4.rdp),
                horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
            ) {
                for (i in first until first + DF_LINKS_PER_ROW) {
                    val url = listText(socials, i, SpeakerHeaderContract.socialUrl)
                    RemoteBox(
                        modifier = RemoteModifier
                            .visibility(count.isGreaterThan(i.ri).visibleIf())
                            .clip(RemoteRoundedCornerShape(50.rdp))
                            .border(1.rdp, c.primary, RemoteRoundedCornerShape(50.rdp))
                            .clickable(action({ openSocial }, url))
                            .padding(horizontal = 12.rdp, vertical = 5.rdp),
                    ) { Label(listText(socials, i, SpeakerHeaderContract.socialLabel), c.primary, size = 12, weight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

private const val DF_LINKS_PER_ROW = 3

/** The top of a session's page: a short colour bar, the title, the time and the room (a link to the map where there is one). */
@Composable
context(_: ContractScope<SessionHeaderContract>)
fun DevFestSessionHeader() {
    val c = dfColors()
    val roomLink = flag { roomLink }
    val room = text { room }
    RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth(),
        verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
        ColourBar(c, height = 4, modifier = RemoteModifier.size(64.rdp, 4.rdp).clip(RemoteCircleShape))
        // The session page is where its title is read: all of it, however many lines.
        Label(text { title }, c.onSurface, size = 26, weight = FontWeight.Bold, maxLines = Int.MAX_VALUE, modifier = RemoteModifier.padding(bottom = 8.rdp))
        Chip(text { time }, tint(DevFestLook.primary, 0.12f), c.primary, corner = 50)
        RemoteRow(
            modifier = RemoteModifier
                .visibility(room.isNotEmpty.visibleIf())
                .clip(RemoteRoundedCornerShape(8.rdp))
                .clickable(action { openRoom })
                .padding(vertical = 6.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
        ) {
            Label("📍".rs, c.muted, size = 16, weight = FontWeight.Normal)
            // Unweighted: a weighted label takes the row and leaves the chevron no room.
            Label(room, roomLink.select(c.primary, c.onSurface), size = 14, weight = FontWeight.Medium)
            Label("›".rs, c.primary, size = 18, weight = FontWeight.Medium, modifier = RemoteModifier.visibility(roomLink.visibleIf()))
        }
    }
}

/** A section header: the four dots and the title, on an opaque band (it's sticky). */
@Composable
context(_: ContractScope<SectionContract>)
fun DevFestSection() {
    val c = dfColors()
    RemoteRow(
        modifier = RemoteModifier.fillMaxSize().background(pageColor()).padding(horizontal = 16.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
    ) {
        Dots(c, size = 5)
        Label(text { title }, c.onSurface, size = 14, weight = FontWeight.Bold)
    }
}
