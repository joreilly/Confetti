package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxHeight
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.height
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.semantics
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.modifier.width
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteDp
import ee.schimke.composeai.rccreation.compose.state.RemoteValue
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.text.RemoteTextAlign
import ee.schimke.composeai.rcwidget.RcWearContainer

/*
 * The watch's conference widgets, as each series draws them: Now & Next (`confetti/now-next@1`),
 * the countdown (`confetti/countdown@1`) and the venue (`confetti/venue@1`). Drawn in the series'
 * Wear container (WearWidgetFrame: its background, illustration and the watch's own shape), its
 * type colours and its prefix. One design family, three looks: Confetti's base and droidcon's and
 * KotlinConf's overrides, picked by the conference's series as every Livery slot is.
 */

/** The Wear widget designs of one series. */
fun conferenceWearWidgets(style: WearWidgetStyle, title: String, example: String): List<DesignDef> {
    val series = style.brand.series
    return listOf(
        DesignDef("$series-now-next", NowNextContract, style.brand, "$title Now & Next", example,
            wearTemplates { NowNextWearWidget(style, it) }),
        DesignDef("$series-countdown", CountdownContract, style.brand, "$title countdown", example,
            // One number doesn't need a large container: the app offers the small one only.
            wearTemplates(large = false) { CountdownWearWidget(style) }),
        DesignDef("$series-venue", VenueContract, style.brand, "$title venue", example,
            wearTemplates { VenueWearWidget(style, it) }),
    )
}

/** Every series' conference Wear widgets: Confetti's base, droidcon's and KotlinConf's. */
val ConferenceWearWidgetDesigns: List<DesignDef> =
    conferenceWearWidgets(ConfettiWearWidget, "Confetti", "default") +
        conferenceWearWidgets(DroidconWearWidget, "droidcon", "default") +
        conferenceWearWidgets(KotlinConfWearWidget, "KotlinConf", "kotlinconf")

/**
 * One time slot: its label ("Now", "Next") in a pill and its start, then its sessions, each with
 * its first speaker's photo, bookmarked first. Chevrons out at the container's edges step back and
 * forward through the agenda. Small: the first session. Large: as many as the watch's container
 * has room for, up to three.
 */
@Composable
fun NowNextWearWidget(style: WearWidgetStyle, size: WearWidgetSize) {
    val C = NowNextContract
    val c = brandColors(style.brand)
    // A round host reserves the widest inset for its corners. The middle rows only
    // need to clear the step buttons. Keep the heading inside the curve.
    val padding = RemoteDp.createNamedRemoteDp(
        RcWearContainer.HORIZONTAL_PADDING, wearDefaults(size).horizontalPaddingDp, RemoteValue.Domain.User,
    )
    val small = size == WearWidgetSize.Small
    val inset = if (small) max(CHEVRON_WIDTH.rdp, padding) else CHEVRON_WIDTH.rdp
    val vertical = if (small) verticalPadding(size) else min(verticalPadding(size), 11.rdp)
    WearWidgetFrame(
        style, size,
        // Livery writes the size a watch reports into a template's plain full-size layers, but Wear OS 7
        // draws a widget on its own page 8 dp larger on each side. A layer with semantics keeps its
        // measured size, as the other widgets' do by their tap: the background then reaches the edges.
        modifier = RemoteModifier.semantics {},
        fullBleed = true,
        overlay = {
            StepChevrons(
                previous = inputBool(C.hasPrevious), next = inputBool(C.hasNext),
                onPrevious = emit(C.previous), onNext = emit(C.next),
                color = style.timeColor(c), dim = c.muted,
            )
        },
    ) {
        val height = contentHeight(vertical).toPx()
        fun fits(linesDp: Int) = height.isGreaterThanOrEqualTo(linesDp.rdp.toPx())
        val stacked = fits(38)
        val third = fits(108) and listCount(C.sessions).isGreaterThan(2.ri)
        val room = fits(if (small) 54 else 84)
        RemoteColumn(
            modifier = RemoteModifier.fillMaxSize().padding(inset, vertical),
            verticalArrangement = RemoteArrangement.Center,
        ) {
            val endInset = max(0.rdp, min(padding, 28.rdp) - inset)
            SlotHeading(style, c, stacked, endInset)
            if (small) {
                RemoteRow(
                    RemoteModifier.fillMaxWidth(),
                    verticalAlignment = RemoteAlignment.CenterVertically,
                    horizontalArrangement = RemoteArrangement.spacedBy(4.rdp),
                ) {
                    // In a single line the time still opens the agenda and the title opens the session.
                    Label(
                        input(C.time), style.timeColor(c), size = 11,
                        modifier = RemoteModifier.visibility(stacked.not().visibleIf())
                            .widgetAction(emit(C.agenda), input(C.label) + " ".rs + input(C.time)),
                    )
                    SessionRow(c, 0, room, wrap = fits(68), modifier = RemoteModifier.weight(1f.rf))
                }
            } else {
                // Spend unused rows on longer titles. All variants share one action per session.
                val one = listCount(C.sessions).isGreaterThan(1.ri).not()
                SessionRow(c, 0, room, wrap = (fits(96) or one) and third.not())
                SessionRow(c, 1, room, wrap = fits(112) and third.not())
                SessionRow(c, 2, room, fits = third, modifier = RemoteModifier.fillMaxWidth().padding(horizontal = endInset))
            }
        }
    }
}

/** How far in from the container's edge a step chevron's tap target reaches. */
private const val CHEVRON_WIDTH = 18

/** The slot's label in a pill, its start and how many more sessions it has: opens the day's agenda. */
@Composable
private fun SlotHeading(
    style: WearWidgetStyle, c: BrandColors, stacked: RemoteBoolean, inset: RemoteDp,
) {
    val C = NowNextContract
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().padding(horizontal = inset).visibility(stacked.visibleIf()).widgetAction(
            emit(C.agenda), input(C.label) + ", ".rs + input(C.time) + ", ".rs + input(C.more),
        ),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(2.rdp),
    ) {
        WidgetPill(input(C.label), c.primary, c.onPrimary)
        Label(input(C.time), style.timeColor(c), size = 10, weight = FontWeight.SemiBold)
        // "12m", counted down by the watch from its own clock while the slot is ahead today;
        // gone once it starts (the widget is redrawn then anyway).
        val start = inputInt(C.startMinute)
        val now = RemoteTimeVariables.minuteOfDay
        Label(
            (start - now).toRemoteString() + "m".rs, c.onSurface, size = 10, weight = FontWeight.Medium,
            modifier = RemoteModifier.weight(1f.rf).visibility(start.isGreaterThan(now).visibleIf()),
        )
        // A short card leaves out the room: between the time and "+4 more" there isn't width for one.
        RemoteBox(RemoteModifier.weight(1f.rf).visibility(start.isGreaterThan(now).not().visibleIf())) {}
        Label(input(C.more), c.muted, size = 9, weight = FontWeight.Medium)
    }
}

/**
 * Session [index] of the slot, while the slot has that many: the first speaker's photo in a
 * circle (the series' surface while it loads, or with no photo), the title, and the [room].
 */
@Composable
private fun SessionRow(
    c: BrandColors, index: Int, room: RemoteBoolean, fits: RemoteBoolean? = null,
    wrap: RemoteBoolean? = null, modifier: RemoteModifier = RemoteModifier.fillMaxWidth(),
) {
    val C = NowNextContract
    val present = listCount(C.sessions).isGreaterThan(index.ri)
    val shown = (fits?.let { it and present } ?: present).visibleIf()
    RemoteRow(
        modifier = modifier.visibility(shown).padding(top = 1.rdp).widgetAction(
            emit(C.open[index]),
            listText(C.sessions, index, C.sessionTitle) + ", ".rs +
                listText(C.sessions, index, C.sessionRoom) + ", ".rs + listText(C.sessions, index, C.sessionSpeakers),
        ),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(3.rdp),
    ) {
        RemoteBox(RemoteModifier.size(16.rdp).clip(RemoteCircleShape).background(c.surface)) {
            RemoteImage(
                bitmap = inputImage(C.photos[index]),
                contentDescription = listText(C.sessions, index, C.sessionSpeakers),
                modifier = RemoteModifier.fillMaxSize(),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        val title = listText(C.sessions, index, C.sessionTitle)
        val location = listText(C.sessions, index, C.sessionRoom)
        RemoteColumn(RemoteModifier.weight(1f.rf)) {
            if (wrap != null) {
                Label(title, c.onSurface, size = 11, maxLines = 2,
                    modifier = RemoteModifier.fillMaxWidth().visibility(wrap.visibleIf()))
            }
            val single = if (wrap == null) RemoteModifier else RemoteModifier.visibility(wrap.not().visibleIf())
            Label(title, c.onSurface, size = 11, modifier = single.fillMaxWidth())
            Label(location, c.muted, size = 9, weight = FontWeight.Medium, modifier = RemoteModifier.visibility(room.visibleIf()))
        }
    }
}

/**
 * ‹ and › at the container's start and end edges, out in its padding: bright while there is a slot
 * that way, dim at the agenda's ends. Each is a tall, narrow tap target, as wide as the padding's
 * outer part a thumb lands on.
 */
@Composable
private fun StepChevrons(
    previous: RemoteBoolean, next: RemoteBoolean,
    onPrevious: RemoteAction, onNext: RemoteAction,
    color: RemoteColor, dim: RemoteColor,
) {
    RemoteRow(
        modifier = RemoteModifier.fillMaxSize(),
        horizontalArrangement = RemoteArrangement.SpaceBetween,
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        Chevron(pointsBack = true, enabled = previous, onClick = onPrevious, color = color, dim = dim)
        Chevron(pointsBack = false, enabled = next, onClick = onNext, color = color, dim = dim)
    }
}

@Composable
private fun Chevron(pointsBack: Boolean, enabled: RemoteBoolean, onClick: RemoteAction, color: RemoteColor, dim: RemoteColor) {
    val label = if (pointsBack) "Show earlier sessions" else "Show later sessions"
    val glyph = if (pointsBack) "‹".rs else "›".rs
    RemoteBox(RemoteModifier.width(CHEVRON_WIDTH.rdp).fillMaxHeight(1f), contentAlignment = RemoteAlignment.Center) {
        Label(glyph, dim, size = 20, modifier = RemoteModifier.visibility(enabled.not().visibleIf()))
        RemoteBox(
            RemoteModifier.fillMaxSize().visibility(enabled.visibleIf()).widgetAction(onClick, label.rs),
            contentAlignment = RemoteAlignment.Center,
        ) {
            Label(glyph, color, size = 20)
        }
    }
}

/** The conference's name over how long until it (or which day of it this is): opens it in the app. */
@Composable
fun CountdownWearWidget(style: WearWidgetStyle) {
    val C = CountdownContract
    val c = brandColors(style.brand)
    val summary = input(C.name) + ", ".rs + input(C.value)
    WearWidgetFrame(style, WearWidgetSize.Small, modifier = RemoteModifier.widgetAction(emit(C.open), summary)) {
        RemoteColumn(
            modifier = RemoteModifier.fillMaxSize().padding(horizontal = 2.rdp),
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
            verticalArrangement = RemoteArrangement.Center,
        ) {
            val tall = contentHeight(verticalPadding(WearWidgetSize.Small)).toPx().isGreaterThanOrEqualTo(42.rdp.toPx())
            Label(input(C.name), c.muted, size = 11, weight = FontWeight.Medium, align = RemoteTextAlign.Center,
                modifier = RemoteModifier.visibility(tall.visibleIf()))
            Label(style.timePrefix.rs + input(C.value), style.timeColor(c), size = 15, align = RemoteTextAlign.Center)
        }
    }
}

/**
 * Where the conference is. Small: "Directions" over the venue's name, the whole widget a tap to
 * the watch's maps. Large: the name and address over a Directions button in the series' primary.
 */
@Composable
fun VenueWearWidget(style: WearWidgetStyle, size: WearWidgetSize) {
    val C = VenueContract
    val c = brandColors(style.brand)
    val directions = emit(C.directions)
    val summary = "Directions to ".rs + input(C.name) + ", ".rs + input(C.address)
    WearWidgetFrame(style, size, modifier = RemoteModifier.widgetAction(directions, summary)) {
        when (size) {
            WearWidgetSize.Small -> RemoteColumn(
                modifier = RemoteModifier.fillMaxSize().padding(horizontal = 2.rdp),
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
                verticalArrangement = RemoteArrangement.Center,
            ) {
                val tall = contentHeight(verticalPadding(size)).toPx().isGreaterThanOrEqualTo(40.rdp.toPx())
                Label((style.timePrefix + "Directions").rs, style.timeColor(c), size = 11, align = RemoteTextAlign.Center,
                    modifier = RemoteModifier.visibility(tall.visibleIf()))
                Label(input(C.name), c.onSurface, size = 15, weight = FontWeight.Bold, align = RemoteTextAlign.Center)
            }
            WearWidgetSize.Large -> RemoteColumn(
                modifier = RemoteModifier.fillMaxSize(),
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
                verticalArrangement = RemoteArrangement.Center,
            ) {
                val tall = contentHeight(verticalPadding(size)).toPx().isGreaterThanOrEqualTo(84.rdp.toPx())
                Label(input(C.name), c.onSurface, size = 14, weight = FontWeight.Bold, align = RemoteTextAlign.Center)
                Label(input(C.address), c.muted, size = 11, weight = FontWeight.Normal, align = RemoteTextAlign.Center)
                RemoteBox(
                    modifier = RemoteModifier
                        .visibility(tall.visibleIf()).padding(top = 6.rdp)
                        .fillMaxWidth()
                        .height(32.rdp)
                        .clip(RemoteRoundedCornerShape(16.rdp))
                        .background(c.primary),
                    contentAlignment = RemoteAlignment.Center,
                ) {
                    Label("Directions".rs, c.onPrimary, size = 12, weight = FontWeight.Bold)
                }
            }
        }
    }
}
