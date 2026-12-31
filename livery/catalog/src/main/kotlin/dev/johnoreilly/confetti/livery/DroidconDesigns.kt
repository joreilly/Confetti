package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.alpha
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
import ee.schimke.composeai.rccreation.compose.modifier.width
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

/*
 * droidcon: dark, terminal-flavoured, square-ish corners, Android green accents, uppercase
 * monospace-like labels and a green rule down the left edge.
 */

/** droidcon's designs, captured into catalogs/droidcon. */
val DroidconDesigns: List<DesignDef> = designs(
    Droidcon, "default", "droidcon",
    header = { DroidconHeader() },
    session = { DroidconSession() },
    speaker = { with(ContractScope(SpeakerContract, Droidcon)) { DroidconSpeaker() } },
    promo = { DroidconPromo() },
    breakRow = { DroidconBreak() },
    topBarTitle = { DroidconTitle() },
    // Space Mono is wide: the tagline wraps, and the tickets button needs the extra rows.
    headerHeightDp = 250,
    // At the contracts' limits: a two-line name and tagline push the speaker's sessions out at 130dp,
    // and a three-line body the promo's CTA at 200dp.
    speakerHeightDp = 160,
    promoHeightDp = 250,
    sessionWidget = { DroidconSessionWidget() },
    sessionWear = { SessionWearWidget(DroidconWearWidget, it) },
    speakerHeader = { with(ContractScope(SpeakerHeaderContract, Droidcon)) { DroidconSpeakerHeader() } },
    sessionHeader = { with(ContractScope(SessionHeaderContract, Droidcon)) { DroidconSessionHeader() } },
    section = { with(ContractScope(SectionContract, Droidcon)) { DroidconSection() } },
    // Space Mono is wide: a sixty-character name takes three lines, and six links three rows.
    speakerHeaderHeightDp = 450,
    sessionHeaderHeightDp = 230,
)

@Composable
fun DroidconHeader() {
    val C = ConferenceContract
    val c = brandColors(Droidcon)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(8.rdp))
            .background(c.surface)
            // A faint terminal glow: green and blue light drifting behind the copy.
            .meshGlows(listOf(
                Glow(c.primary.copy(alpha = 0.2f.rf), x = 320f, y = 30f, radius = 200f, periodSeconds = 32f),
                Glow(c.tertiary.copy(alpha = 0.16f.rf), x = 40f, y = 240f, radius = 190f, periodSeconds = 24f, phase = 3f),
            ))
            // Snow over the holidays (LiveryEffects.kt), in the terminal green.
            .snowfall(c.primary.copy(alpha = 0.35f.rf))
            .border(1.rdp, c.primary, RemoteRoundedCornerShape(8.rdp))
            .padding(20.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
            Label("> ".rs + input(C.dates), c.primary, size = 13)
            LivePill(inputBool(C.live), c.primary, c.onPrimary, text = "HAPPENING NOW")
        }
        Label(input(C.name), c.onSurface, size = 30, weight = FontWeight.ExtraBold, maxLines = 2)
        // One line: with a two-line name in Space Mono, a second leaves the tickets button no room.
        Label(input(C.tagline), c.muted, size = 15, weight = FontWeight.Normal, maxLines = 1)
        Label("◉ ".rs + input(C.location), c.tertiary, size = 13, weight = FontWeight.SemiBold)
        // Only when the app has somewhere to send people: no URL, no button.
        val ticketsUrl = input(C.ticketsUrl)
        RemoteBox(
            modifier = RemoteModifier
                .visibility(ticketsUrl.isNotEmpty.visibleIf())
                .padding(top = 8.rdp)
                .clip(RemoteRoundedCornerShape(4.rdp))
                .background(c.primary)
                .clickable(emit(C.tickets, ticketsUrl))
                .padding(horizontal = 14.rdp, vertical = 6.rdp),
        ) { Label("GET TICKETS →".rs, c.onPrimary, size = 13) }
    }
}

/**
 * [surface] with a 4dp [rule] down the left edge, and the content after it. The rule is only drawn
 * where it shows: as a background under the whole card, its colour fringed the card's right corners.
 */
private fun RemoteModifier.ruledSurface(surface: RemoteColor, rule: RemoteColor): RemoteModifier = this
    .background(surface)
    .drawWithContent {
        drawRect(RemotePaint { color = rule }, RemoteOffset(0f.rf, 0f.rf), RemoteSize(4.rdp.toPx(), height))
        drawContent()
    }
    .padding(start = 4.rdp)

private fun RemoteModifier.droidconSessionSurface(
    c: BrandColors, live: RemoteBoolean, bookmarked: RemoteBoolean, launcher: Boolean = false,
): RemoteModifier {
    val corner = if (launcher) LauncherCornerDp else 6
    return this
        .clip(RemoteRoundedCornerShape(corner.rdp))
        // A folded corner while it's bookmarked.
        .drawWithContent {
            drawContent()
            dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = corner)
        }
        // An outline in the live colour while it's on.
        .sessionOutline(liveOutline(live, c.primary), corner, launcher)
        // The green rule down the left edge.
        .ruledSurface(c.surface, rule = c.primary)
}

@Composable
fun DroidconSession() {
    val C = SessionContract
    val c = brandColors(Droidcon)
    val bookmarked = inputBool(C.bookmarked)
    val live = inputBool(C.live)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .droidconSessionSurface(c, live, bookmarked)
            .clickable(emit(C.open)),
    ) {
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(start = 14.rdp, top = 12.rdp, end = 8.rdp, bottom = 12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(input(C.time), c.primary, size = 12)
                LivePill(inputBool(C.live), c.primary, c.onPrimary)
                SessionRoom(c.muted, RemoteModifier.weight(1f.rf), prefix = "@ ")
            }
            SessionTitle(c.onSurface, size = 17, maxLines = 6)
            SessionSpeakers(DroidconSpeakerButton, c)
            Chip("#".rs + input(C.tag), c.tertiary.copy(alpha = 0.18f.rf), c.tertiary, corner = 4)
        }
        RemoteBox(
            // Hidden where the app has no bookmarks (a TV display).
            modifier = RemoteModifier.visibility(inputBool(C.bookmarkable).visibleIf()).padding(8.rdp).size(40.rdp, 40.rdp).bookmarkAction(emit(C.bookmark), bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("★".rs, "☆".rs), bookmarked.select(c.secondary, c.muted), size = 22)
        }
    }
}

@Composable
context(_: ContractScope<SpeakerContract>)
fun DroidconSpeaker() {
    val c = colors()
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(6.rdp))
            .background(c.surface)
            .border(1.rdp, c.muted, RemoteRoundedCornerShape(6.rdp))
            .clickable(action { open })
            .padding(12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        RemoteBox(
            modifier = RemoteModifier.size(64.rdp, 64.rdp).clip(RemoteRoundedCornerShape(6.rdp)).background(c.primary).padding(2.rdp),
        ) {
            RemoteImage(
                bitmap = image(60) { photo },
                contentDescription = null,
                modifier = RemoteModifier.fillMaxSize().clip(RemoteRoundedCornerShape(4.rdp)),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label("SPEAKER".rs, c.primary, size = 11)
            Label(text { name }, c.onSurface, size = 18, weight = FontWeight.Bold, maxLines = 2)
            Label(text { tagline }, c.muted, size = 13, weight = FontWeight.Normal, maxLines = 2)
            Label(text { sessions }, c.secondary, size = 12, weight = FontWeight.Medium)
        }
    }
}

@Composable
fun DroidconPromo() {
    val C = PromoContract
    val c = brandColors(Droidcon)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(8.rdp))
            .background(c.primary)
            .padding(16.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(RemoteModifier.fillMaxWidth(), verticalAlignment = RemoteAlignment.CenterVertically) {
            Label("// ".rs + input(C.eyebrow), c.onPrimary, size = 12, modifier = RemoteModifier.weight(1f.rf))
            RemoteBox(RemoteModifier.size(28.rdp, 28.rdp).clickable(emit(C.dismiss)), contentAlignment = RemoteAlignment.Center) {
                Label("✕".rs, c.onPrimary, size = 14)
            }
        }
        Label(input(C.headline), c.onPrimary, size = 22, weight = FontWeight.ExtraBold, maxLines = 2)
        Label(input(C.body), c.onPrimary, size = 14, weight = FontWeight.Normal, maxLines = 3)
        RemoteBox(
            modifier = RemoteModifier
                .padding(top = 6.rdp)
                .clip(RemoteRoundedCornerShape(4.rdp))
                .background(c.onPrimary)
                .clickable(emit(C.ctaAction, input(C.url)))
                .padding(horizontal = 14.rdp, vertical = 8.rdp),
        ) { Label(input(C.cta), c.primary, size = 13) }
    }
}

/** The next session, on a launcher widget: as much as fits, nothing that needs a scroll. */
@Composable
fun DroidconSessionWidget() {
    val c = brandColors(Droidcon)
    LauncherSession(
        RemoteModifier.fillMaxSize().droidconSessionSurface(
            c, inputBool(SessionContract.live), inputBool(SessionContract.bookmarked), launcher = true,
        ),
        c, horizontalPadding = 9,
    )
}



/** An agenda break, droidcon-style: a muted rule down the left, the time in caps over the title. */
@Composable
fun DroidconBreak() {
    val C = BreakContract
    val c = brandColors(Droidcon)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(6.rdp))
            .ruledSurface(c.surface, rule = c.muted.copy(alpha = 0.5f.rf))
            .padding(horizontal = 14.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
    ) {
        AnimatedBreakIcon(c.primary, steam = c.muted)
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(input(C.time), c.primary, size = 12)
                LivePill(inputBool(C.live), c.primary, c.onPrimary)
                Label("@ ".rs + input(C.room), c.muted, size = 12, weight = FontWeight.Medium, modifier = RemoteModifier.weight(1f.rf))
            }
            Label(input(C.title), c.onSurface, size = 15, weight = FontWeight.Bold)
        }
    }
}

/** The top bar's title, droidcon-style: Space Mono with a blinking green cursor. */
@Composable
fun DroidconTitle() {
    val c = brandColors(Droidcon)
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
            Label(input(TitleContract.title), c.onSurface, size = 18)
            Label("_".rs, c.primary, size = 18, modifier = RemoteModifier.alpha(pulse()))
        }
    }
}

/**
 * A speaker's page, droidcon-style: the session card's green rule down the left, and from the
 * droidcon London site its speaker tiles (a rounded-square photo in a green frame, the name in
 * green) and its bracketed labels (`( WHO? )`). The links are `→` tags in the site's blue.
 */
@Composable
context(_: ContractScope<SpeakerHeaderContract>)
fun DroidconSpeakerHeader() {
    val c = colors()
    // From the top, and the card only as tall as what's on it: centred in a document as tall as
    // the longest speaker, a short one left an empty band above the photo.
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(6.rdp))
            .ruledSurface(c.surface, rule = c.primary),
    ) {
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(16.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteBox(
                modifier = RemoteModifier
                    .size(112.rdp, 112.rdp)
                    .clip(RemoteRoundedCornerShape(6.rdp))
                    .background(c.primary)
                    .padding(3.rdp)
                    .photoAction(action { openPhoto }, text { name }),
            ) {
                RemoteImage(
                    bitmap = image(106) { photo },
                    contentDescription = null,
                    modifier = RemoteModifier.fillMaxSize().clip(RemoteRoundedCornerShape(4.rdp)).background(c.surface),
                    contentScale = RemoteContentScale.Crop,
                    alpha = 1f.rf,
                )
            }
            Label("( WHO? )".rs, c.tertiary, size = 12, modifier = RemoteModifier.padding(top = 6.rdp))
            Label(text { name }, c.primary, size = 22, weight = FontWeight.Bold, maxLines = 3)
            Label(text { tagline }, c.onSurface, size = 14, weight = FontWeight.Normal, maxLines = 2)
            val socials = SpeakerHeaderContract.socials
            val count = listCount(socials)
            for (row in 0 until socials.max / DROIDCON_LINKS_PER_ROW) {
                val first = row * DROIDCON_LINKS_PER_ROW
                RemoteRow(
                    modifier = RemoteModifier.visibility(count.isGreaterThan(first.ri).visibleIf()).padding(top = 4.rdp),
                    horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
                ) {
                    for (i in first until first + DROIDCON_LINKS_PER_ROW) {
                        val url = listText(socials, i, SpeakerHeaderContract.socialUrl)
                        RemoteBox(
                            modifier = RemoteModifier
                                .visibility(count.isGreaterThan(i.ri).visibleIf())
                                .clip(RemoteRoundedCornerShape(4.rdp))
                                .border(1.rdp, c.tertiary, RemoteRoundedCornerShape(4.rdp))
                                .clickable(action({ openSocial }, url))
                                .padding(horizontal = 8.rdp, vertical = 4.rdp),
                        ) { Label("→ ".rs + listText(socials, i, SpeakerHeaderContract.socialLabel), c.tertiary, size = 12) }
                    }
                }
            }
        }
    }
}

/** Space Mono is wide: two twelve-character `→` tags to a row fit a phone, a third doesn't. */
private const val DROIDCON_LINKS_PER_ROW = 2

/**
 * A session's page, droidcon-style: the agenda card grown up, the green rule down the left, with
 * the droidcon London site's `( WHEN? )` and `( WHERE? )` labels over the time and the room (the
 * room in blue with `→` where it opens the map).
 */
@Composable
context(_: ContractScope<SessionHeaderContract>)
fun DroidconSessionHeader() {
    val c = colors()
    val roomLink = flag { roomLink }
    val room = text { room }
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(6.rdp))
            .ruledSurface(c.surface, rule = c.primary),
    ) {
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(16.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
        ) {
            // The session page is where its title is read: all of it, however many lines.
            Label(text { title }, c.onSurface, size = 22, weight = FontWeight.Bold, maxLines = Int.MAX_VALUE)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(10.rdp)) {
                Label("( WHEN? )".rs, c.tertiary, size = 12)
                Label(text { time }, c.primary, size = 13)
            }
            RemoteRow(
                modifier = RemoteModifier
                    .visibility(room.isNotEmpty.visibleIf())
                    .clip(RemoteRoundedCornerShape(4.rdp))
                    .clickable(action { openRoom })
                    .padding(vertical = 4.rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
                horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
            ) {
                Label("( WHERE? )".rs, c.tertiary, size = 12)
                Label(room, roomLink.select(c.tertiary, c.onSurface), size = 13, weight = FontWeight.Medium)
                Label("→".rs, c.tertiary, size = 13, modifier = RemoteModifier.visibility(roomLink.visibleIf()))
            }
        }
    }
}

/** A section header, droidcon-style: the title in the site's brackets, in green, then a rule to the edge. */
@Composable
context(_: ContractScope<SectionContract>)
fun DroidconSection() {
    val c = colors()
    RemoteRow(
        modifier = RemoteModifier.fillMaxSize().background(pageColor()).padding(horizontal = 16.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
    ) {
        Label("( ".rs + text { title } + " )".rs, c.primary, size = 13)
        RemoteBox(modifier = RemoteModifier.weight(1f.rf).height(1.rdp).background(c.muted.copy(alpha = 0.5f.rf))) {}
    }
}
