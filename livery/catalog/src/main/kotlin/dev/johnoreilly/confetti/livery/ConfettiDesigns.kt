package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

/*
 * The base template: Confetti's own look, for every conference that has no catalog of its own.
 * Material-flavoured (tonal cards, rounded corners, the app's purple, orange and blue as theme
 * roles), so a conference without designs looks like Confetti, drawn by Livery.
 *
 * Each design is written against its contract through a context parameter: `text { title }`
 * reads the session contract's title, and another contract's input doesn't compile.
 */

/** The base catalog's designs, captured into catalogs/confetti. */
val ConfettiDesigns: List<DesignDef> = designs(
    Confetti, "default", "Confetti",
    header = { with(ContractScope(ConferenceContract, Confetti)) { ConfettiHeader() } },
    session = { with(ContractScope(SessionContract, Confetti)) { ConfettiSession() } },
    speaker = { with(ContractScope(SpeakerContract, Confetti)) { ConfettiSpeaker() } },
    promo = { with(ContractScope(PromoContract, Confetti)) { ConfettiPromo() } },
    breakRow = { ConfettiBreak() },
    topBarTitle = { ConfettiTitle() },
    speakerHeader = { with(ContractScope(SpeakerHeaderContract, Confetti)) { ConfettiSpeakerHeader() } },
    sessionHeader = { with(ContractScope(SessionHeaderContract, Confetti)) { ConfettiSessionHeader() } },
    section = { with(ContractScope(SectionContract, Confetti)) { ConfettiSection() } },
    sessionWidget = { ConfettiSessionWidget() },
    sessionWear = { SessionWearWidget(ConfettiWearWidget, it) },
    // At the contracts' limits: a two-line name and tagline leave the tickets button no room at
    // 210dp, and a two-line headline and three-line body the promo's CTA none at 200dp.
    headerHeightDp = 250,
    promoHeightDp = 240,
    // A two-line name and tagline at the grid's narrowest column.
    speakerHeightDp = 130,
)

@Composable
context(_: ContractScope<ConferenceContract>)
fun ConfettiHeader() {
    val c = colors()
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(16.rdp))
            .background(c.primary)
            // A slow mesh of the brand's other two colours under the copy.
            .meshGlows(listOf(
                Glow(c.secondary.copy(alpha = 0.45f.rf), x = 310f, y = 10f, radius = 190f, periodSeconds = 34f),
                Glow(c.tertiary.copy(alpha = 0.4f.rf), x = 30f, y = 200f, radius = 180f, periodSeconds = 26f, phase = 2f),
                Glow(c.onPrimary.copy(alpha = 0.08f.rf), x = 180f, y = 100f, radius = 130f, drift = 60f, periodSeconds = 40f, phase = 4f),
            ))
            // Snow over the holidays (LiveryEffects.kt).
            .snowfall(c.onPrimary.copy(alpha = 0.7f.rf))
            .padding(20.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
            Label(text { dates }, c.onPrimary, size = 13, weight = FontWeight.Medium)
            LivePill(flag { live }, c.onPrimary, c.primary, text = "Live")
        }
        Label(text { name }, c.onPrimary, size = 28, weight = FontWeight.Bold, maxLines = 2)
        Label(text { tagline }, c.onPrimary, size = 15, weight = FontWeight.Normal, maxLines = 2)
        Label(text { location }, c.onPrimary.copy(alpha = 0.8f.rf), size = 13, weight = FontWeight.Medium)
        // Only when the app has somewhere to send people: no URL, no button.
        val ticketsUrl = text { ticketsUrl }
        RemoteBox(
            modifier = RemoteModifier
                .visibility(ticketsUrl.isNotEmpty.visibleIf())
                .padding(top = 8.rdp)
                .clip(RemoteCircleShape)
                .background(c.onPrimary)
                .clickable(action({ tickets }, ticketsUrl))
                .padding(horizontal = 16.rdp, vertical = 6.rdp),
        ) { Label("Get tickets".rs, c.primary, size = 13, weight = FontWeight.SemiBold) }
    }
}

private fun RemoteModifier.confettiSessionSurface(
    c: BrandColors, live: RemoteBoolean, bookmarked: RemoteBoolean, launcher: Boolean = false,
): RemoteModifier {
    val corner = if (launcher) LauncherCornerDp else 12
    return this
        .clip(RemoteRoundedCornerShape(corner.rdp))
        .background(c.surface)
        // A red outline while the talk is on air (clear otherwise).
        .sessionOutline(onAirOutline(live), corner, launcher)
        // A folded corner while it's bookmarked.
        .drawWithContent {
            drawContent()
            dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = corner)
        }
}

@Composable
context(_: ContractScope<SessionContract>)
fun ConfettiSession() {
    val c = colors()
    val bookmarked = flag { bookmarked }
    val live = flag { live }
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .confettiSessionSurface(c, live, bookmarked)
            .clickable(action { open }),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(start = 16.rdp, top = 12.rdp, end = 8.rdp, bottom = 12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(text { time }, c.primary, size = 12, weight = FontWeight.SemiBold)
                OnAirPill(live)
                SessionRoom(c.muted, RemoteModifier.weight(1f.rf))
            }
            SessionTitle(c.onSurface, weight = FontWeight.SemiBold, maxLines = 6)
            SessionSpeakers(ConfettiSpeakerButton, c)
            Chip(text { tag }, c.tertiary.copy(alpha = 0.15f.rf), c.tertiary, corner = 8)
        }
        RemoteBox(
            // Hidden where the app has no bookmarks (a TV display).
            modifier = RemoteModifier.visibility(flag { bookmarkable }.visibleIf()).padding(8.rdp).size(40.rdp, 40.rdp).bookmarkAction(action { bookmark }, bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("★".rs, "☆".rs), bookmarked.select(c.primary, c.muted), size = 22)
        }
    }
}

@Composable
context(_: ContractScope<SpeakerContract>)
fun ConfettiSpeaker() {
    val c = colors()
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(12.rdp))
            .background(c.surface)
            .clickable(action { open })
            .padding(12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        RemoteImage(
            bitmap = image(64) { photo },
            contentDescription = null,
            modifier = RemoteModifier.size(64.rdp, 64.rdp).clip(RemoteCircleShape),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { name }, c.onSurface, size = 18, weight = FontWeight.SemiBold, maxLines = 2)
            Label(text { tagline }, c.muted, size = 13, weight = FontWeight.Normal, maxLines = 2)
            Label(text { sessions }, c.primary, size = 12, weight = FontWeight.Medium)
        }
    }
}

@Composable
context(_: ContractScope<PromoContract>)
fun ConfettiPromo() {
    val c = colors()
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(16.rdp))
            .background(c.surface)
            .padding(16.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
            Label(text { eyebrow }, c.secondary, size = 12, weight = FontWeight.SemiBold, modifier = RemoteModifier.weight(1f.rf))
            RemoteBox(
                modifier = RemoteModifier.size(32.rdp, 32.rdp).clickable(action { dismiss }),
                contentAlignment = RemoteAlignment.Center,
            ) { Label("✕".rs, c.muted, size = 14) }
        }
        Label(text { headline }, c.onSurface, size = 20, weight = FontWeight.Bold, maxLines = 2)
        Label(text { body }, c.muted, size = 14, weight = FontWeight.Normal, maxLines = 3)
        val url = text { url }
        RemoteBox(
            modifier = RemoteModifier
                .padding(top = 6.rdp)
                .clip(RemoteCircleShape)
                .background(c.primary)
                .clickable(action({ ctaAction }, url))
                .padding(horizontal = 16.rdp, vertical = 8.rdp),
        ) { Label(text { cta }, c.onPrimary, size = 13, weight = FontWeight.SemiBold) }
    }
}

/** An agenda break, as Confetti draws it: a tonal row, the glyph in a circle, the time and room under the title. */
@Composable
fun ConfettiBreak() {
    val C = BreakContract
    val c = brandColors(Confetti)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(12.rdp))
            .background(c.surface)
            .padding(horizontal = 16.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        val coffee = inputBool(C.coffee)
        val social = inputBool(C.social)
        RemoteBox(
            modifier = RemoteModifier
                .size(40.rdp, 40.rdp)
                .clip(RemoteCircleShape)
                .background(c.primary.copy(alpha = 0.12f.rf))
                // Steam from the cup on a coffee break, party lights round the 🎉 at a social.
                .drawWithContent {
                    drawContent()
                    breakEffects(coffee, social, steam = c.muted)
                },
            contentAlignment = RemoteAlignment.Center,
        ) { BreakIcon(c.primary) }
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(input(C.title), c.onSurface, size = 15, weight = FontWeight.SemiBold)
            // The pill first, as in the session card: a pill after a weighted column overflows the row.
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                LivePill(inputBool(C.live), c.secondary, c.onPrimary, text = "Now")
                Label(input(C.time) + "  ·  ".rs + input(C.room), c.muted, size = 12, weight = FontWeight.Normal, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}

/** The top bar's title, as Material's centred title in the brand's colours. */
@Composable
fun ConfettiTitle() {
    val c = brandColors(Confetti)
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
        Label(input(TitleContract.title), c.onSurface, size = 20, weight = FontWeight.SemiBold)
    }
}

/**
 * The top of a speaker's page, as Confetti draws it: the photo in a circle, the name and tagline
 * centred under it, then their links, three to a row. The document is as tall as its longest
 * name, tagline and six links: a shorter one starts at the top, not centred under an empty band.
 */
@Composable
context(_: ContractScope<SpeakerHeaderContract>)
fun ConfettiSpeakerHeader() {
    val c = colors()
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
                .background(c.surface)
                .photoAction(action { openPhoto }, text { name }),
            contentScale = RemoteContentScale.Crop,
            alpha = 1f.rf,
        )
        Label(text { name }, c.onSurface, size = 26, weight = FontWeight.Bold, maxLines = 2, modifier = RemoteModifier.padding(top = 10.rdp))
        Label(text { tagline }, c.muted, size = 15, weight = FontWeight.Medium, maxLines = 2)
        val socials = SpeakerHeaderContract.socials
        val count = listCount(socials)
        for (row in 0 until socials.max / LINKS_PER_ROW) {
            val first = row * LINKS_PER_ROW
            RemoteRow(
                modifier = RemoteModifier.visibility(count.isGreaterThan(first.ri).visibleIf()).padding(top = 4.rdp),
                horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
            ) {
                for (i in first until first + LINKS_PER_ROW) {
                    val url = listText(socials, i, SpeakerHeaderContract.socialUrl)
                    Chip(
                        listText(socials, i, SpeakerHeaderContract.socialLabel),
                        c.primary.copy(alpha = 0.12f.rf), c.primary, corner = 8,
                        modifier = RemoteModifier
                            .visibility(count.isGreaterThan(i.ri).visibleIf())
                            .clickable(action({ openSocial }, url)),
                    )
                }
            }
        }
    }
}

private const val LINKS_PER_ROW = 3

/**
 * The top of a session's page, as Confetti draws it: the title in the primary colour, then when and
 * where. The room is a link to the venue map where the app has one.
 */
@Composable
context(_: ContractScope<SessionHeaderContract>)
fun ConfettiSessionHeader() {
    val c = colors()
    val roomLink = flag { roomLink }
    val room = text { room }
    RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth(),
        verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
    ) {
        // The session page is where its title is read: all of it, however many lines.
        Label(text { title }, c.primary, size = 26, weight = FontWeight.Bold, maxLines = Int.MAX_VALUE, modifier = RemoteModifier.padding(bottom = 12.rdp))
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth().padding(vertical = 8.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
        ) {
            Label("🕒".rs, c.muted, size = 16, weight = FontWeight.Normal)
            Label(text { time }, c.onSurface, size = 14, weight = FontWeight.Medium)
        }
        RemoteRow(
            modifier = RemoteModifier
                .visibility(room.isNotEmpty.visibleIf())
                .fillMaxWidth()
                .clip(RemoteRoundedCornerShape(8.rdp))
                .clickable(action { openRoom })
                .padding(vertical = 8.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
        ) {
            Label("📍".rs, c.muted, size = 16, weight = FontWeight.Normal)
            // Unweighted: a weighted label takes the row and leaves the chevron no room.
            Label(room, roomLink.select(c.primary, c.onSurface), size = 14, weight = FontWeight.Medium)
            Label("›".rs, c.primary, size = 18, weight = FontWeight.Medium, modifier = RemoteModifier.visibility(roomLink.visibleIf()))
        }
    }
}

/**
 * A section header, as Confetti draws it: a tonal band with the title in bold. Sticky in a list,
 * so the band is opaque; a short bar in the primary colour stands in for Confetti's icon.
 */
@Composable
context(_: ContractScope<SectionContract>)
fun ConfettiSection() {
    val c = colors()
    RemoteRow(
        modifier = RemoteModifier.fillMaxSize().background(pageColor()).padding(horizontal = 16.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
    ) {
        RemoteBox(modifier = RemoteModifier.size(4.rdp, 16.rdp).clip(RemoteRoundedCornerShape(2.rdp)).background(c.primary)) {}
        Label(text { title }, c.onSurface, size = 14, weight = FontWeight.Bold)
    }
}

@Composable
private fun ConfettiSessionWidget() {
    val c = brandColors(Confetti)
    LauncherSession(
        RemoteModifier.fillMaxSize().confettiSessionSurface(
            c, inputBool(SessionContract.live), inputBool(SessionContract.bookmarked), launcher = true,
        ),
        c, titleWeight = FontWeight.SemiBold,
    )
}
