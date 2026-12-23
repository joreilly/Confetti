package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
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
import ee.schimke.composeai.rccreation.compose.modifier.width
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.sqrt

/*
 * Android Makers (Paris, every April): a printed programme. Warm cream cards with a coral band
 * across the top, deep-navy type, and a session's time in a stub of its own down the left edge,
 * like the tear-off end of a ticket.
 */

/**
 * Android Makers' designs: in the base catalog (catalogs/confetti), for the conferences their
 * audience matches, so they reach every app that sends its conference as a fact, with no catalog
 * or app code of their own.
 */
val AndroidMakersDesigns: List<DesignDef> = designs(
    AndroidMakersLook, "androidmakers", "Android Makers",
    id = "androidmakers", variant = "androidmakers",
    // Every Android Makers, 2023 on: the conference ids all start with it.
    audience = mapOf(ConferenceSeries.CONFERENCE_FACT to "androidmakers*"),
    header = { with(ContractScope(ConferenceContract, AndroidMakersLook)) { AndroidMakersHeader() } },
    session = { with(ContractScope(SessionContract, AndroidMakersLook)) { AndroidMakersSession() } },
    speaker = { with(ContractScope(SpeakerContract, AndroidMakersLook)) { AndroidMakersSpeaker() } },
    promo = { with(ContractScope(PromoContract, AndroidMakersLook)) { AndroidMakersPromo() } },
    breakRow = { with(ContractScope(BreakContract, AndroidMakersLook)) { AndroidMakersBreak() } },
    topBarTitle = { with(ContractScope(TitleContract, AndroidMakersLook)) { AndroidMakersTitle() } },
    speakerHeader = { with(ContractScope(SpeakerHeaderContract, AndroidMakersLook)) { AndroidMakersSpeakerHeader() } },
    sessionHeader = { with(ContractScope(SessionHeaderContract, AndroidMakersLook)) { AndroidMakersSessionHeader() } },
    section = { with(ContractScope(SectionContract, AndroidMakersLook)) { AndroidMakersSection() } },
    // At the contracts' limits: a two-line name and tagline, the venue and the tickets button.
    headerHeightDp = 330,
    sessionHeightDp = 160,
    speakerHeightDp = 165,
    promoHeightDp = 250,
    // Six links take two rows under a two-line name.
    speakerHeaderHeightDp = 420,
    // A five-line title, then the time and the room.
    sessionHeaderHeightDp = 300,
)


@Composable
private fun amColors(): BrandColors = lookColors(AndroidMakersLook)

/** The coral band every Android Makers card starts with. */
@Composable
private fun Band(c: BrandColors) {
    RemoteBox(modifier = RemoteModifier.fillMaxWidth().height(6.rdp).background(c.primary)) {}
}

@Composable
context(_: ContractScope<ConferenceContract>)
fun AndroidMakersHeader() {
    val c = amColors()
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(20.rdp))
            .background(c.surface)
            .border(1.rdp, c.onSurface.copy(alpha = 0.12f.rf), RemoteRoundedCornerShape(20.rdp)),
    ) {
        Band(c)
        RemoteColumn(
            modifier = RemoteModifier
                .fillMaxWidth()
                // A soft coral and teal light behind the copy, drifting on the player's clock.
                .meshGlows(listOf(
                    Glow(tint(AndroidMakersLook.primary, 0.14f), x = 330f, y = 20f, radius = 170f, periodSeconds = 36f),
                    Glow(tint(AndroidMakersLook.tertiary, 0.10f), x = 20f, y = 220f, radius = 160f, periodSeconds = 28f, phase = 2f),
                ))
                // Paris: the Eiffel Tower in the corner, behind the copy, sparkling on the hour after dark.
                .drawWithContent {
                    eiffelTower(c.primary.copy(alpha = 0.28f.rf), bright = c.primary.copy(alpha = 0.5f.rf))
                    drawContent()
                }
                .padding(start = 20.rdp, top = 16.rdp, end = 20.rdp, bottom = 20.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Chip(text { dates }, c.onSurface, c.surface, corner = 6)
                LivePill(flag { live }, c.primary, c.onPrimary, text = "LIVE")
            }
            Label(text { name }, c.onSurface, size = 30, weight = FontWeight.ExtraBold, maxLines = 3, modifier = RemoteModifier.padding(top = 4.rdp))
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
            ) { Label("Get tickets →".rs, c.onPrimary, size = 13, weight = FontWeight.Bold) }
        }
    }
}

@Composable
context(_: ContractScope<SessionContract>)
fun AndroidMakersSession() {
    val c = amColors()
    val bookmarked = flag { bookmarked }
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(16.rdp))
            .background(c.surface)
            // The card's outline takes the live colour while the session is on.
            .border(1.rdp, liveOutline(flag { live }, c.primary, otherwise = c.onSurface.copy(alpha = 0.12f.rf)), RemoteRoundedCornerShape(16.rdp))
            // A folded corner while it's bookmarked.
            .drawWithContent {
                drawContent()
                dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = 16)
            }
            .clickable(action { open }),
    ) {
        // The stub: the time, and the room under it, in a coral-tinted column of their own.
        RemoteColumn(
            modifier = RemoteModifier
                .width(84.rdp)
                .background(tint(AndroidMakersLook.primary, 0.10f))
                .padding(horizontal = 10.rdp, vertical = 14.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            Label(text { time }, c.primary, size = 13, weight = FontWeight.Bold, maxLines = 2)
            Label(text { room }, c.muted, size = 11, weight = FontWeight.Medium, maxLines = 3)
            LivePill(flag { live }, c.primary, c.onPrimary, text = "LIVE")
        }
        RemoteColumn(
            modifier = RemoteModifier.weight(1f.rf).padding(start = 14.rdp, top = 12.rdp, end = 4.rdp, bottom = 12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            Label(text { title }, c.onSurface, size = 16, weight = FontWeight.Bold, maxLines = 7)
            SpeakerLinks(c.muted, size = 13)
            Chip(text { tag }, tint(AndroidMakersLook.tertiary, 0.14f), c.tertiary, corner = 6, modifier = RemoteModifier.padding(top = 2.rdp))
        }
        RemoteBox(
            modifier = RemoteModifier.padding(top = 4.rdp, end = 4.rdp).size(44.rdp, 44.rdp).clickable(action { bookmark }),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("♥".rs, "♡".rs), bookmarked.select(c.primary, c.muted), size = 22)
        }
    }
}

@Composable
context(_: ContractScope<SpeakerContract>)
fun AndroidMakersSpeaker() {
    val c = amColors()
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(16.rdp))
            .background(c.surface)
            .border(1.rdp, c.onSurface.copy(alpha = 0.12f.rf), RemoteRoundedCornerShape(16.rdp))
            .clickable(action { open })
            .padding(12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        // The photo in a coral ring.
        RemoteBox(
            modifier = RemoteModifier.size(68.rdp, 68.rdp).clip(RemoteCircleShape).background(c.primary).padding(3.rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteImage(
                bitmap = image { photo },
                contentDescription = null,
                modifier = RemoteModifier.size(62.rdp, 62.rdp).clip(RemoteCircleShape).background(c.surface),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { name }, c.onSurface, size = 18, weight = FontWeight.Bold, maxLines = 3)
            Label(text { tagline }, c.muted, size = 13, weight = FontWeight.Normal, maxLines = 3)
            Label(text { sessions }, c.primary, size = 12, weight = FontWeight.SemiBold)
        }
    }
}

@Composable
context(_: ContractScope<PromoContract>)
fun AndroidMakersPromo() {
    val c = amColors()
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(20.rdp))
            .background(c.surface)
            .border(1.rdp, c.onSurface.copy(alpha = 0.12f.rf), RemoteRoundedCornerShape(20.rdp)),
    ) {
        Band(c)
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(start = 16.rdp, top = 10.rdp, end = 8.rdp, bottom = 16.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
                Label(text { eyebrow }, c.primary, size = 12, weight = FontWeight.Bold, modifier = RemoteModifier.weight(1f.rf))
                RemoteBox(
                    modifier = RemoteModifier.size(36.rdp, 36.rdp).clickable(action { dismiss }),
                    contentAlignment = RemoteAlignment.Center,
                ) { Label("✕".rs, c.muted, size = 14) }
            }
            Label(text { headline }, c.onSurface, size = 20, weight = FontWeight.ExtraBold, maxLines = 2, modifier = RemoteModifier.padding(end = 8.rdp))
            Label(text { body }, c.muted, size = 14, weight = FontWeight.Normal, maxLines = 3, modifier = RemoteModifier.padding(end = 8.rdp))
            val url = text { url }
            RemoteBox(
                modifier = RemoteModifier
                    .padding(top = 6.rdp)
                    .clip(RemoteCircleShape)
                    .background(c.onSurface)
                    .clickable(action({ ctaAction }, url))
                    .padding(horizontal = 18.rdp, vertical = 8.rdp),
            ) { Label(text { cta }, c.surface, size = 13, weight = FontWeight.Bold) }
        }
    }
}

/** A break: a dashed-looking tear line of dots either side of the glyph, the title and time centred. */
@Composable
context(_: ContractScope<BreakContract>)
fun AndroidMakersBreak() {
    val c = amColors()
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(16.rdp))
            .background(tint(AndroidMakersLook.primary, 0.08f))
            .padding(horizontal = 16.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(14.rdp),
    ) {
        AnimatedBreakIcon(c.primary, steam = c.muted)
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(text { title }, c.onSurface, size = 15, weight = FontWeight.Bold, maxLines = 2)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                LivePill(flag { live }, c.primary, c.onPrimary, text = "NOW")
                Label(text { time } + "  ·  ".rs + text { room }, c.muted, size = 12, weight = FontWeight.Medium, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}

/** The top bar's title, centred, with a coral dot before it. */
@Composable
context(_: ContractScope<TitleContract>)
fun AndroidMakersTitle() {
    val c = amColors()
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
            RemoteBox(modifier = RemoteModifier.size(8.rdp, 8.rdp).clip(RemoteCircleShape).background(c.primary)) {}
            Label(text { title }, c.onSurface, size = 20, weight = FontWeight.ExtraBold)
        }
    }
}

/**
 * The top of a speaker's page: the photo in a coral ring, the name and tagline centred under it,
 * then their links, three to a row, as outlined navy chips.
 */
@Composable
context(_: ContractScope<SpeakerHeaderContract>)
fun AndroidMakersSpeakerHeader() {
    val c = amColors()
    RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth().padding(vertical = 8.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteBox(
            modifier = RemoteModifier.size(148.rdp, 148.rdp).clip(RemoteCircleShape).background(c.primary).padding(4.rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteImage(
                bitmap = image { photo },
                contentDescription = null,
                modifier = RemoteModifier.size(140.rdp, 140.rdp).clip(RemoteCircleShape).background(c.surface).clickable(action { openPhoto }),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        Label(text { name }, c.onSurface, size = 26, weight = FontWeight.ExtraBold, maxLines = 3, modifier = RemoteModifier.padding(top = 10.rdp))
        Label(text { tagline }, c.muted, size = 15, weight = FontWeight.Medium, maxLines = 2)
        val socials = SpeakerHeaderContract.socials
        val count = listCount(socials)
        for (row in 0 until socials.max / AM_LINKS_PER_ROW) {
            val first = row * AM_LINKS_PER_ROW
            RemoteRow(
                modifier = RemoteModifier.visibility(count.isGreaterThan(first.ri).visibleIf()).padding(top = 4.rdp),
                horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
            ) {
                for (i in first until first + AM_LINKS_PER_ROW) {
                    val url = listText(socials, i, SpeakerHeaderContract.socialUrl)
                    RemoteBox(
                        modifier = RemoteModifier
                            .visibility(count.isGreaterThan(i.ri).visibleIf())
                            .clip(RemoteRoundedCornerShape(50.rdp))
                            .border(1.rdp, c.onSurface, RemoteRoundedCornerShape(50.rdp))
                            .clickable(action({ openSocial }, url))
                            .padding(horizontal = 12.rdp, vertical = 5.rdp),
                    ) { Label(listText(socials, i, SpeakerHeaderContract.socialLabel), c.onSurface, size = 12, weight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

private const val AM_LINKS_PER_ROW = 3

/**
 * The top of a session's page: the coral band, the title in navy, then the time and the room as a
 * stub-like row. The room is a link to the venue map where the app has one.
 */
@Composable
context(_: ContractScope<SessionHeaderContract>)
fun AndroidMakersSessionHeader() {
    val c = amColors()
    val roomLink = flag { roomLink }
    val room = text { room }
    RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth(),
        verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
        RemoteBox(modifier = RemoteModifier.size(48.rdp, 6.rdp).clip(RemoteCircleShape).background(c.primary)) {}
        // The session page is where its title is read: all of it, however many lines.
        Label(text { title }, c.onSurface, size = 26, weight = FontWeight.ExtraBold, maxLines = Int.MAX_VALUE, modifier = RemoteModifier.padding(bottom = 8.rdp))
        Chip(text { time }, tint(AndroidMakersLook.primary, 0.12f), c.primary, corner = 6)
        RemoteRow(
            modifier = RemoteModifier
                .visibility(room.isNotEmpty.visibleIf())
                .clip(RemoteRoundedCornerShape(6.rdp))
                .clickable(action { openRoom })
                .padding(vertical = 6.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
            horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
        ) {
            Label("📍".rs, c.muted, size = 16, weight = FontWeight.Normal)
            // Unweighted: a weighted label takes the row and leaves the chevron no room.
            Label(room, roomLink.select(c.primary, c.onSurface), size = 14, weight = FontWeight.SemiBold)
            Label("›".rs, c.primary, size = 18, weight = FontWeight.Medium, modifier = RemoteModifier.visibility(roomLink.visibleIf()))
        }
    }
}

/** A section header: the title in navy capitals-weight over a short coral rule. Opaque, as it is sticky. */
@Composable
context(_: ContractScope<SectionContract>)
fun AndroidMakersSection() {
    val c = amColors()
    RemoteRow(
        modifier = RemoteModifier.fillMaxSize().background(c.surface).padding(horizontal = 16.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(10.rdp),
    ) {
        Label(text { title }, c.onSurface, size = 15, weight = FontWeight.ExtraBold)
        RemoteBox(modifier = RemoteModifier.weight(1f.rf).height(2.rdp).background(tint(AndroidMakersLook.primary, 0.5f))) {}
    }
}

// ---------------------------------------------------------------------------------------------
// Paris: the Eiffel Tower
// ---------------------------------------------------------------------------------------------

/** The tower's outline in a 60 × 100 dp box, base on the bottom edge: drawn scaled by the density. */
private val EiffelTowerPath = RemotePath(64).apply {
    moveTo(30f, 0f)
    lineTo(31.5f, 12f)                   // the spire
    lineTo(33f, 31f)
    lineTo(36.5f, 33f)                   // second platform
    lineTo(36.5f, 35.5f)
    lineTo(35.5f, 35.5f)
    lineTo(39.5f, 60f)
    lineTo(44f, 62f)                     // first platform
    lineTo(44f, 65f)
    lineTo(42f, 65f)
    quadTo(46f, 86f, 56f, 100f)          // right leg
    lineTo(47f, 100f)
    quadTo(30f, 72f, 13f, 100f)          // the arch
    lineTo(4f, 100f)
    quadTo(14f, 86f, 18f, 65f)           // left leg
    lineTo(16f, 65f)
    lineTo(16f, 62f)
    lineTo(20.5f, 60f)
    lineTo(24.5f, 35.5f)
    lineTo(23.5f, 35.5f)
    lineTo(23.5f, 33f)
    lineTo(27f, 31f)
    lineTo(28.5f, 12f)
    close()
}

/** Where the lights sit on the tower, in the same 60 × 100 dp box. */
private val TowerLights: List<Pair<Float, Float>> = kotlin.random.Random(1889).let { r ->
    List(40) {
        // Weighted to the wide base, like the real tower's 20,000 bulbs.
        val y = 6f + 92f * sqrt(r.nextFloat())
        val half = 1.5f + (y / 100f) * (y / 100f) * 22f
        Pair(30f + (r.nextFloat() * 2f - 1f) * half, y)
    }
}

/** Like the real tower: for five minutes from each hour, from 17:00 until 01:00, on the device's clock. */
private fun towerSparkles(): RemoteBoolean {
    val hour = RemoteTimeVariables.hourOfDay
    val minute = RemoteTimeVariables.minuteOfDay % 60
    val afterDark = hour.isGreaterThanOrEqualTo(17.ri) or hour.isLessThan(1.ri)
    return afterDark and minute.isLessThan(5.ri)
}

/**
 * The tower in the bottom-end corner, in [color] ([bright] while [towerSparkles], with flashing
 * golden lights). Sized to the header: 100 dp tall at most, less on a short one.
 */
private fun RemoteDrawScope.eiffelTower(color: RemoteColor, bright: RemoteColor) {
    val dp = 1.rdp.toPx()
    val t = RemoteTimeVariables.animationTime
    val on = towerSparkles()
    val sparkling = on.select(1f.rf, 0f.rf)
    // The tower's box is 100 dp tall: fit it to the header, less 16 dp of margin.
    val fit = min((height / dp - 16f) / 100f, 1f)
    val unit = dp * fit
    translate(width - unit * 60f - dp * 12f, height - unit * 100f - dp * 8f) {
        scale(unit, RemoteOffset(0f.rf, 0f.rf)) {
            drawPath(EiffelTowerPath, RemotePaint { this.color = on.select(bright, color) })
            for ((i, light) in TowerLights.withIndex()) {
                // Each bulb flashes on its own beat, lit for about a third of it.
                val flash = (sin(t * (7f + i % 5) + i * 2.3f) - 0.15f) * 1.4f
                val r = max(flash, 0f) * 2.2f * sparkling
                // A soft glow, then the bulb.
                drawCircle(RemotePaint { this.color = tint(Color(0xFFFFE082), 0.35f) }, r * 1.9f, RemoteOffset(light.first.rf, light.second.rf))
                drawCircle(RemotePaint { this.color = tint(Color(0xFFFFF8E1), 1f) }, r, RemoteOffset(light.first.rf, light.second.rf))
            }
        }
    }
}
