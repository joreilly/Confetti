package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.text.RemoteTextAlign
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.border
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.rotate
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.linearGradient
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteTileMode
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sin
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/*
 * KotlinConf: the Kotlin gradient (purple → magenta → coral), big soft corners, white type, and a
 * gradient that drifts slowly on the player's clock.
 */

/** KotlinConf's designs, captured into catalogs/kotlinconf. */
val KotlinConfDesigns: List<DesignDef> = designs(
    KotlinConf, "kotlinconf", "KotlinConf",
    header = { KotlinConfHeader() },
    session = { KotlinConfSession() },
    speaker = { KotlinConfSpeaker() },
    promo = { KotlinConfPromo() },
    breakRow = { KotlinConfBreak() },
    topBarTitle = { KotlinConfTitle() },
    // Poppins' tall line height: at the contracts' limits (their `long` examples) a two-line name,
    // title, tagline or body needs the room for the row below it (location, tag, sessions, CTA).
    headerHeightDp = 290,
    sessionHeightDp = 170,
    // A two-line name and tagline at the grid's narrowest column.
    speakerHeightDp = 290,
    promoHeightDp = 275,
    sessionWidget = { KotlinConfSessionWidget() },
    sessionWear = { SessionWearWidget(KotlinConfWearWidget, it) },
    speakerHeader = { with(ContractScope(SpeakerHeaderContract, KotlinConf)) { KotlinConfSpeakerHeader() } },
    sessionHeader = { with(ContractScope(SessionHeaderContract, KotlinConf)) { KotlinConfSessionHeader() } },
    section = { with(ContractScope(SectionContract, KotlinConf)) { KotlinConfSection() } },
    // Poppins' tall lines: a two-line name and tagline and two rows of links; three title lines.
    speakerHeaderHeightDp = 400,
    sessionHeaderHeightDp = 250,
    sectionHeightDp = 44,
)

private val White = Color.White

/**
 * Session designs made for some sessions only, each with a variant of its own so the plain query's
 * `default` still wins for the rest. KotlinConf's data (Sessionize) marks its keynote only by title,
 * so that one is made for the talk itself (`session=<id>`, KotlinConf 2026's opening keynote);
 * session formats and tracks are tags (`tag=Lightning talk`, `tag=Android`).
 */
val KotlinConfKeynoteDesigns: List<DesignDef> = listOf(
    DesignDef(
        "kotlinconf-session-keynote", SessionContract, KotlinConf, "KotlinConf opening keynote", "kotlinconf",
        templates = sessionInApp(200) { KotlinConfKeynoteSession() },
        variant = "keynote",
        tags = mapOf("session" to KOTLINCONF_2026_KEYNOTE),
    ),
    DesignDef(
        "kotlinconf-session-lightning", SessionContract, KotlinConf, "KotlinConf lightning talk", "kotlinconf",
        templates = sessionInApp(200) { KotlinConfSession(badge = "⚡ Lightning talk") },
        variant = "lightning",
        tags = mapOf("tag" to "Lightning talk"),
    ),
)

/** Sessionize's id for KotlinConf 2026's opening keynote, which Confetti keeps as the session id. */
const val KOTLINCONF_2026_KEYNOTE = "1148503"

@Composable
fun KotlinConfKeynoteSession() {
    val C = SessionContract
    val c = brandColors(KotlinConf)
    val onBrand = c.onPrimary
    val bookmarked = inputBool(C.bookmarked)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            .background(kotlinGradient(c))
            // An outline in the live colour while it's on.
            .border(1.5f.rdp, liveOutline(inputBool(C.live), c.tertiary), RemoteRoundedCornerShape(24.rdp))
            // A folded corner while it's bookmarked.
            .drawWithContent {
                drawContent()
                dogEar(bookmarked, fold = onBrand, flap = c.primary.copy(alpha = 0.5f.rf), cornerDp = 24)
            }
            .clickable(emit(C.open))
            .padding(18.rdp),
        horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
    ) {
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(6.rdp)) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Chip("Keynote".rs, onBrand, c.primary)
                LivePill(inputBool(C.live), c.tertiary, onBrand, text = "Live")
                Label(input(C.time), onBrand, size = 13, weight = FontWeight.SemiBold, modifier = RemoteModifier.weight(1f.rf))
            }
            Label(input(C.title), onBrand, size = 22, weight = FontWeight.Black, maxLines = 6)
            // Clear of the room below, which would cover the bottom of the names' touch targets.
            SessionSpeakers(
                KotlinConfSpeakerButton, BrandColors(onBrand, c.primary, onBrand, onBrand, c.surface, onSurface = onBrand, muted = c.muted),
                size = 15, weight = FontWeight.SemiBold, color = onBrand, modifier = RemoteModifier.padding(bottom = 8.rdp),
            )
            Label(input(C.room), onBrand, size = 13, weight = FontWeight.Medium)
        }
        RemoteBox(
            modifier = RemoteModifier
                // Hidden where the app has no bookmarks (a TV display).
                .visibility(inputBool(C.bookmarkable).visibleIf())
                .size(40.rdp, 40.rdp)
                .clip(RemoteCircleShape)
                .background(bookmarked.select(onBrand, onBrand.copy(alpha = 0.2f.rf)))
                .border(1.5f.rdp, onBrand, RemoteCircleShape)
                .bookmarkAction(emit(C.bookmark), bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("♥".rs, "♡".rs), bookmarked.select(c.primary, onBrand), size = 18)
        }
    }
}

/** The Kotlin gradient, its direction turning once every ~30 s. */
internal fun kotlinGradient(c: BrandColors, drift: Boolean = true): RemoteBrush {
    val t = RemoteTimeVariables.animationTime * 0.2f
    val dx = if (drift) cos(t) * 300f else 300f.rf
    val dy = if (drift) sin(t) * 300f else 300f.rf
    return RemoteBrush.linearGradient(
        colors = listOf(c.primary, c.secondary, c.tertiary),
        start = RemoteOffset(0f.rf, 0f.rf),
        end = RemoteOffset(dx + 300f, dy + 120f),
        tileMode = RemoteTileMode.Mirror,
    )
}

@Composable
fun KotlinConfHeader(shader: Boolean = false) {
    val C = ConferenceContract
    val c = brandColors(KotlinConf)
    val onBrand = c.onPrimary
    RemoteBox(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            // Purple underneath, magenta and coral drifting over it: radial glows, or the AGSL
            // mesh gradient for the shader experiment (KotlinConfShaderDesigns.kt).
            .background(c.primary)
            .let {
                if (shader) it.background(meshGradientShader(c))
                else it.meshGlows(listOf(
                    Glow(c.secondary.copy(alpha = 0.85f.rf), x = 300f, y = 40f, radius = 230f, drift = 50f, periodSeconds = 28f),
                    Glow(c.tertiary.copy(alpha = 0.75f.rf), x = 50f, y = 180f, radius = 200f, drift = 50f, periodSeconds = 36f, phase = 2.5f),
                    Glow(c.secondary.copy(alpha = 0.35f.rf), x = 120f, y = 0f, radius = 160f, drift = 60f, periodSeconds = 22f, phase = 5f),
                ))
            }
            // Snow over the holidays (LiveryEffects.kt).
            .snowfall(onBrand.copy(alpha = 0.75f.rf)),
    ) {
        // A slowly turning "K" diamond in the corner: decoration, on the player's clock.
        RemoteBox(RemoteModifier.fillMaxWidth().padding(top = 14.rdp, end = 18.rdp), contentAlignment = RemoteAlignment.TopEnd) {
          RemoteBox(
            modifier = RemoteModifier
                .size(88.rdp, 88.rdp)
                .rotate(RemoteTimeVariables.animationTime * 12f)
                .clip(RemoteRoundedCornerShape(18.rdp))
                .border(6.rdp, onBrand.copy(alpha = 0.35f.rf), RemoteRoundedCornerShape(18.rdp)),
          )
        }
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().padding(22.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
        ) {
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Label(input(C.dates), onBrand, size = 14, weight = FontWeight.SemiBold)
                LivePill(inputBool(C.live), onBrand, c.primary, text = "Live now")
            }
            Label(input(C.name), onBrand, size = 32, weight = FontWeight.Black, maxLines = 2)
            Label(input(C.tagline), onBrand, size = 15, weight = FontWeight.Normal, maxLines = 1)
            // The venue and the tickets button on lines of their own: side by side, a long venue
            // pushed the button out of the card.
            RemoteColumn(
                modifier = RemoteModifier.padding(top = 8.rdp),
                verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
            ) {
                Chip(input(C.location), onBrand.copy(alpha = 0.2f.rf), onBrand)
                // Only when the app has somewhere to send people: no URL, no button.
                val ticketsUrl = input(C.ticketsUrl)
                RemoteBox(
                    modifier = RemoteModifier
                        .visibility(ticketsUrl.isNotEmpty.visibleIf())
                        .clip(RemoteCircleShape)
                        .background(onBrand)
                        .clickable(emit(C.tickets, ticketsUrl))
                        .padding(horizontal = 14.rdp, vertical = 5.rdp),
                ) { Label("Get tickets".rs, c.primary, size = 13) }
            }
        }
    }
}

private fun RemoteModifier.kotlinConfSessionSurface(
    c: BrandColors, live: RemoteBoolean, bookmarked: RemoteBoolean, launcher: Boolean = false,
): RemoteModifier {
    val corner = if (launcher) LauncherCornerDp else 20
    return this
        .clip(RemoteRoundedCornerShape(corner.rdp))
        .background(c.surface)
        // The card's outline takes the live colour while the session is on.
        .sessionOutline(liveOutline(live, c.tertiary, otherwise = c.primary), corner, launcher)
        // A folded corner while it's bookmarked.
        .drawWithContent {
            drawContent()
            dogEar(bookmarked, fold = c.primary, flap = c.onPrimary.copy(alpha = 0.35f.rf), cornerDp = corner)
        }
}

@Composable
fun KotlinConfSession(
    /** A label above the title, for a design made for some sessions only. */
    badge: String? = null,
) {
    val C = SessionContract
    val c = brandColors(KotlinConf)
    val bookmarked = inputBool(C.bookmarked)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .kotlinConfSessionSurface(c, inputBool(C.live), bookmarked)
            .clickable(emit(C.open))
            .padding(16.rdp),
        horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
    ) {
        RemoteColumn(RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(6.rdp)) {
            if (badge != null) Label(badge.rs, c.tertiary, size = 13, weight = FontWeight.Black)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                Chip(input(C.time), c.primary, c.onPrimary)
                LivePill(inputBool(C.live), c.tertiary, c.onPrimary, text = "Live")
                SessionRoom(c.muted, RemoteModifier.weight(1f.rf), size = 13)
            }
            SessionTitle(c.onSurface, size = 18, maxLines = 6)
            SessionSpeakers(KotlinConfSpeakerButton, c, size = 14)
            Label(input(C.tag), c.secondary, size = 12, weight = FontWeight.SemiBold)
        }
        RemoteBox(
            modifier = RemoteModifier
                // Hidden where the app has no bookmarks (a TV display).
                .visibility(inputBool(C.bookmarkable).visibleIf())
                .size(40.rdp, 40.rdp)
                .clip(RemoteCircleShape)
                .background(bookmarked.select(c.primary, c.surface))
                .border(1.5f.rdp, c.primary, RemoteCircleShape)
                .bookmarkAction(emit(C.bookmark), bookmarked),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(bookmarked.select("♥".rs, "♡".rs), bookmarked.select(c.onPrimary, c.onSurface), size = 18)
        }
    }
}

@Composable
fun KotlinConfSpeaker() {
    val C = SpeakerContract
    val c = brandColors(KotlinConf)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            .background(c.surface)
            .clickable(emit(C.open))
            .padding(18.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        // Gradient ring around the photo.
        RemoteBox(
            modifier = RemoteModifier.size(96.rdp, 96.rdp).clip(RemoteCircleShape).background(kotlinGradient(c)).padding(4.rdp),
        ) {
            RemoteImage(
                bitmap = inputImage(C.photo, 88),
                contentDescription = null,
                modifier = RemoteModifier.fillMaxSize().clip(RemoteCircleShape).background(c.surface),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        Label(input(C.name), c.onSurface, size = 20, weight = FontWeight.Bold, maxLines = 2, align = RemoteTextAlign.Center)
        Label(input(C.tagline), c.muted, size = 14, weight = FontWeight.Normal, maxLines = 2, align = RemoteTextAlign.Center)
        Chip(input(C.sessions), c.primary, c.onPrimary)
    }
}

@Composable
fun KotlinConfPromo() {
    val C = PromoContract
    val c = brandColors(KotlinConf)
    val onBrand = c.onPrimary
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            .background(kotlinGradient(c))
            .padding(18.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(RemoteModifier.fillMaxWidth(), verticalAlignment = RemoteAlignment.CenterVertically) {
            Label(input(C.eyebrow), onBrand, size = 13, weight = FontWeight.SemiBold, modifier = RemoteModifier.weight(1f.rf))
            RemoteBox(
                RemoteModifier.size(28.rdp, 28.rdp).clip(RemoteCircleShape).background(onBrand.copy(alpha = 0.2f.rf)).clickable(emit(C.dismiss)),
                contentAlignment = RemoteAlignment.Center,
            ) { Label("✕".rs, onBrand, size = 13) }
        }
        Label(input(C.headline), onBrand, size = 22, weight = FontWeight.Black, maxLines = 2)
        Label(input(C.body), onBrand, size = 14, weight = FontWeight.Normal, maxLines = 3)
        RemoteBox(
            modifier = RemoteModifier
                .padding(top = 6.rdp)
                .clip(RemoteCircleShape)
                .background(onBrand)
                .clickable(emit(C.ctaAction, input(C.url)))
                .padding(horizontal = 16.rdp, vertical = 8.rdp),
        ) { Label(input(C.cta), c.primary, size = 14) }
    }
}

@Composable
fun KotlinConfSessionWidget() {
    val c = brandColors(KotlinConf)
    LauncherSession(
        RemoteModifier.fillMaxSize().kotlinConfSessionSurface(
            c, inputBool(SessionContract.live), inputBool(SessionContract.bookmarked), launcher = true,
        ),
        c, titleWeight = FontWeight.Black,
    )
}




/** An agenda break, KotlinConf-style: a soft wash of the brand purple, the time as a pill. */
@Composable
fun KotlinConfBreak() {
    val C = BreakContract
    val c = brandColors(KotlinConf)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            // The card's own surface first: the wash alone would leave the text on whatever is behind.
            .background(c.surface)
            .background(c.primary.copy(alpha = 0.14f.rf))
            .padding(horizontal = 18.rdp, vertical = 12.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
    ) {
        AnimatedBreakIcon(c.primary, steam = c.muted)
        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
            Label(input(C.title), c.onSurface, size = 16, weight = FontWeight.SemiBold)
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
                LivePill(inputBool(C.live), c.secondary, c.onPrimary, text = "Now")
                Label(input(C.time) + "  ·  ".rs + input(C.room), c.muted, size = 13, weight = FontWeight.Normal, modifier = RemoteModifier.weight(1f.rf))
            }
        }
    }
}

/** The top bar's title, KotlinConf-style: bold Poppins over a short bar of the Kotlin gradient. */
@Composable
fun KotlinConfTitle() {
    val c = brandColors(KotlinConf)
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
        RemoteColumn(modifier = RemoteModifier.fillMaxWidth(), horizontalAlignment = RemoteAlignment.CenterHorizontally, verticalArrangement = RemoteArrangement.spacedBy(3.rdp)) {
            Label(input(TitleContract.title), c.onSurface, size = 20)
            RemoteBox(modifier = RemoteModifier.size(44.rdp, 3.rdp).clip(RemoteRoundedCornerShape(2.rdp)).background(kotlinGradient(c, drift = false))) {}
        }
    }
}

/**
 * A speaker's page, KotlinConf-style: the speaker card's gradient ring, larger, on a card with the
 * kotlinconf.com site's soft gradient light at its corners; the name in heavy Poppins, and the links
 * as the site's solid dark pills ("Get tickets", "Submit").
 */
@Composable
context(_: ContractScope<SpeakerHeaderContract>)
fun KotlinConfSpeakerHeader() {
    val c = colors()
    // From the top, and the card only as tall as what's on it: centred in a document as tall as
    // the longest speaker, a short one left an empty band above the photo.
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            .background(c.surface)
            .meshGlows(listOf(
                Glow(c.secondary.copy(alpha = 0.18f.rf), x = 340f, y = 20f, radius = 170f, periodSeconds = 30f),
                Glow(c.tertiary.copy(alpha = 0.16f.rf), x = 20f, y = 380f, radius = 170f, periodSeconds = 26f, phase = 2f),
            ))
            .padding(18.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteBox(
            modifier = RemoteModifier
                .size(136.rdp, 136.rdp)
                .clip(RemoteCircleShape)
                .background(kotlinGradient(c))
                .padding(5.rdp)
                .photoAction(action { openPhoto }, text { name }),
        ) {
            RemoteImage(
                bitmap = image(126) { photo },
                contentDescription = null,
                modifier = RemoteModifier.fillMaxSize().clip(RemoteCircleShape).background(c.surface),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        Label(text { name }, c.onSurface, size = 24, weight = FontWeight.Black, maxLines = 2, modifier = RemoteModifier.padding(top = 6.rdp))
        Label(text { tagline }, c.muted, size = 14, weight = FontWeight.Normal, maxLines = 2)
        val socials = SpeakerHeaderContract.socials
        val count = listCount(socials)
        for (row in 0 until socials.max / KOTLINCONF_LINKS_PER_ROW) {
            val first = row * KOTLINCONF_LINKS_PER_ROW
            RemoteRow(
                modifier = RemoteModifier.visibility(count.isGreaterThan(first.ri).visibleIf()).padding(top = 4.rdp),
                horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
            ) {
                for (i in first until first + KOTLINCONF_LINKS_PER_ROW) {
                    val url = listText(socials, i, SpeakerHeaderContract.socialUrl)
                    RemoteBox(
                        modifier = RemoteModifier
                            .visibility(count.isGreaterThan(i.ri).visibleIf())
                            .clip(RemoteCircleShape)
                            .background(c.onSurface)
                            .clickable(action({ openSocial }, url))
                            .padding(horizontal = 10.rdp, vertical = 6.rdp),
                    ) { Label(listText(socials, i, SpeakerHeaderContract.socialLabel), c.surface, size = 12, weight = FontWeight.Medium) }
                }
            }
        }
    }
}

private const val KOTLINCONF_LINKS_PER_ROW = 3

/**
 * A session's page, KotlinConf-style: the session card grown up (its surface, its purple outline
 * and its time pill), with the kotlinconf.com site's soft gradient light at the corners, the title
 * in heavy Poppins, and the room as the site's solid dark pill (with `→` where it opens the map).
 */
@Composable
context(_: ContractScope<SessionHeaderContract>)
fun KotlinConfSessionHeader() {
    val c = colors()
    val roomLink = flag { roomLink }
    val room = text { room }
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxWidth()
            .clip(RemoteRoundedCornerShape(24.rdp))
            .background(c.surface)
            .meshGlows(listOf(
                Glow(c.secondary.copy(alpha = 0.2f.rf), x = 340f, y = 10f, radius = 160f, periodSeconds = 30f),
                Glow(c.tertiary.copy(alpha = 0.18f.rf), x = 300f, y = 230f, radius = 140f, periodSeconds = 24f, phase = 3f),
            ))
            .border(1.5f.rdp, c.primary, RemoteRoundedCornerShape(24.rdp))
            .padding(20.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(12.rdp),
    ) {
        // The session page is where its title is read: all of it, however many lines.
        Label(text { title }, c.onSurface, size = 24, weight = FontWeight.Black, maxLines = Int.MAX_VALUE)
        RemoteColumn(verticalArrangement = RemoteArrangement.spacedBy(8.rdp)) {
            Chip(text { time }, c.primary, c.onPrimary)
            RemoteBox(
                modifier = RemoteModifier
                    .visibility(room.isNotEmpty.visibleIf())
                    .clip(RemoteCircleShape)
                    .background(roomLink.select(c.onSurface, c.primary.copy(alpha = 0.12f.rf)))
                    .clickable(action { openRoom })
                    .padding(horizontal = 12.rdp, vertical = 5.rdp),
            ) { Label(room + roomLink.select("  →".rs, "".rs), roomLink.select(c.surface, c.onSurface), size = 12, weight = FontWeight.SemiBold) }
        }
    }
}

/** A section header, KotlinConf-style: the title in bold Poppins over a short bar of the gradient. */
@Composable
context(_: ContractScope<SectionContract>)
fun KotlinConfSection() {
    val c = colors()
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().background(pageColor()).padding(horizontal = 18.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(3.rdp, RemoteAlignment.CenterVertically),
    ) {
        Label(text { title }, c.onSurface, size = 16, weight = FontWeight.Bold)
        RemoteBox(modifier = RemoteModifier.size(32.rdp, 3.rdp).clip(RemoteRoundedCornerShape(2.rdp)).background(kotlinGradient(c, drift = false))) {}
    }
}
