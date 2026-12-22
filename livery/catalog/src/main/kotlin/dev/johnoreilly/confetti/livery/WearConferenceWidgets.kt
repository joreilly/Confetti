package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import androidx.compose.ui.text.font.FontWeight
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.drawWithContent
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxHeight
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
import ee.schimke.composeai.rccreation.compose.state.RemoteDp
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteValue
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.text.RemoteTextAlign
import ee.schimke.composeai.rcwidget.RcWearContainer
import ee.schimke.composeai.rcwidget.creation.RcBreakpointAxis
import ee.schimke.composeai.rcwidget.creation.RcSizeBreakpoint

/*
 * The watch's conference widgets, as each series draws them: Now & Next (`confetti/now-next@1`),
 * the countdown (`confetti/countdown@1`) and the venue (`confetti/venue@1`). The same widgets the
 * app draws itself (wearApp's NowNextWidget, CountdownWidget and VenueWidget), in the series'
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
    // The chevrons sit out in the host's padding, over it rather than beside the text: the text is
    // inset only by whatever of a chevron's tap target is still inside the content (a squircle's
    // 8 dp padding leaves 10 dp of it; a stadium's 29 or 35 dp leaves none).
    val padding = RemoteDp.createNamedRemoteDp(RcWearContainer.HORIZONTAL_PADDING, wearDefaults(size).horizontalPaddingDp, RemoteValue.Domain.User)
    val inset = max(CHEVRON_WIDTH.rdp - padding, 0.rdp)
    WearWidgetFrame(
        style, size,
        overlay = {
            StepChevrons(
                previous = inputBool(C.hasPrevious), next = inputBool(C.hasNext),
                onPrevious = emit(C.previous), onNext = emit(C.next),
                color = style.timeColor(c), dim = c.muted,
            )
        },
    ) {
        when (size) {
            WearWidgetSize.Small -> SlotColumn(style, c, inset, rows = 1)
            // A squircle's 92 dp of content holds two rows; a stadium's 104 or more, three.
            WearWidgetSize.Large -> RcSizeBreakpoint(intArrayOf(THREE_ROWS_DP), RemoteModifier.fillMaxSize(), RcBreakpointAxis.Height) { tall ->
                SlotColumn(style, c, inset, rows = if (tall == 1) NowNextContract.MAX_SESSIONS else 2)
            }
        }
    }
}

/** The slot's heading over its first [rows] sessions, inset by [inset] from the chevrons. */
@Composable
private fun SlotColumn(style: WearWidgetStyle, c: BrandColors, inset: RemoteDp, rows: Int) {
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().padding(horizontal = inset),
        verticalArrangement = RemoteArrangement.Center,
    ) {
        SlotHeading(style, c)
        for (i in 0 until rows) SessionRow(style, c, i, avatar = if (rows == 1) 24 else 22, room = true)
    }
}

/** The content height that fits a third session row under the heading. */
private const val THREE_ROWS_DP = 100

/** How far in from the container's edge a step chevron's tap target reaches. */
private const val CHEVRON_WIDTH = 18

/** The slot's label in a pill, its start and how many more sessions it has: opens the day's agenda. */
@Composable
private fun SlotHeading(style: WearWidgetStyle, c: BrandColors) {
    val C = NowNextContract
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().widgetAction(
            emit(C.agenda), input(C.label) + ", ".rs + input(C.time) + ", ".rs + input(C.more),
        ),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(5.rdp),
    ) {
        WidgetPill(input(C.label), c.primary, c.onPrimary)
        Label(style.timePrefix.rs + input(C.time), style.timeColor(c), size = 12, weight = FontWeight.SemiBold)
        // "in 12 min", counted down by the watch from its own clock while the slot is ahead today;
        // gone once it starts (the widget is redrawn then anyway).
        val start = inputInt(C.startMinute)
        val now = RemoteTimeVariables.minuteOfDay
        Label(
            "in ".rs + (start - now).toRemoteString() + " min".rs, c.onSurface, size = 11, weight = FontWeight.Medium,
            modifier = RemoteModifier.weight(1f.rf).visibility(start.isGreaterThan(now).visibleIf()),
        )
        // While the countdown is gone, this holds "more" to the end.
        RemoteBox(RemoteModifier.weight(1f.rf).visibility(start.isGreaterThan(now).not().visibleIf())) {}
        Label(input(C.more), c.muted, size = 10, weight = FontWeight.Medium)
    }
}

/**
 * Session [index] of the slot, while the slot has that many: the first speaker's photo in a
 * circle (the series' surface while it loads, or with no photo), the title, and the [room].
 */
@Composable
private fun SessionRow(style: WearWidgetStyle, c: BrandColors, index: Int, avatar: Int, room: Boolean) {
    val C = NowNextContract
    val shown = listCount(C.sessions).isGreaterThan(index.ri).visibleIf()
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth().visibility(shown).padding(top = 2.rdp).widgetAction(
            emit(C.open[index]),
            listText(C.sessions, index, C.sessionTitle) + ", ".rs +
                listText(C.sessions, index, C.sessionRoom) + ", ".rs + listText(C.sessions, index, C.sessionSpeakers),
        ),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.spacedBy(5.rdp),
    ) {
        RemoteBox(RemoteModifier.size(avatar.rdp).clip(RemoteCircleShape).background(c.surface)) {
            RemoteImage(
                bitmap = inputImage(C.photos[index]),
                contentDescription = listText(C.sessions, index, C.sessionSpeakers),
                modifier = RemoteModifier.fillMaxSize(),
                contentScale = RemoteContentScale.Crop,
                alpha = 1f.rf,
            )
        }
        RemoteColumn(RemoteModifier.weight(1f.rf)) {
            Label(listText(C.sessions, index, C.sessionTitle), c.onSurface, size = 13, weight = FontWeight.Bold)
            if (room) Label(listText(C.sessions, index, C.sessionRoom), c.muted, size = 10, weight = FontWeight.Medium)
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
    RemoteBox(RemoteModifier.width(CHEVRON_WIDTH.rdp).fillMaxHeight(1f)) {
        ChevronStroke(pointsBack, dim.copy(alpha = 0.4f.rf), RemoteModifier.fillMaxSize())
        ChevronStroke(
            pointsBack, color,
            RemoteModifier.fillMaxSize().visibility(enabled.visibleIf()).widgetAction(onClick, label.rs),
        )
    }
}

/** A chevron's two strokes, centred in [modifier]'s box. */
@Composable
private fun ChevronStroke(pointsBack: Boolean, color: RemoteColor, modifier: RemoteModifier) {
    RemoteBox(
        modifier.drawWithContent {
            val paint = RemotePaint {
                this.color = color
                style = RemotePaintingStyle.Stroke
                strokeWidth = 2.5f.rdp.toPx()
                strokeCap = RemoteStrokeCap.Round
            }
            val cx = width / 2f
            val cy = height / 2f
            val arm = 3.5f.rdp.toPx()
            val reach = 6.rdp.toPx()
            // The point, and the two ends it reaches back from.
            val tip = if (pointsBack) cx - arm / 2f else cx + arm / 2f
            val tail = if (pointsBack) cx + arm / 2f else cx - arm / 2f
            drawLine(paint, RemoteOffset(tail, cy - reach), RemoteOffset(tip, cy))
            drawLine(paint, RemoteOffset(tip, cy), RemoteOffset(tail, cy + reach))
        },
    ) {}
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
            Label(input(C.name), c.muted, size = 11, weight = FontWeight.Medium, align = RemoteTextAlign.Center)
            Label(style.timePrefix.rs + input(C.value), style.timeColor(c), size = 18, weight = FontWeight.Bold, align = RemoteTextAlign.Center)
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
                Label((style.timePrefix + "Directions").rs, style.timeColor(c), size = 11, weight = FontWeight.SemiBold, align = RemoteTextAlign.Center)
                Label(input(C.name), c.onSurface, size = 15, weight = FontWeight.Bold, align = RemoteTextAlign.Center)
            }
            WearWidgetSize.Large -> RemoteColumn(
                modifier = RemoteModifier.fillMaxSize(),
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
                verticalArrangement = RemoteArrangement.Center,
            ) {
                Label(input(C.name), c.onSurface, size = 15, weight = FontWeight.Bold, maxLines = 2, align = RemoteTextAlign.Center)
                Label(input(C.address), c.muted, size = 11, weight = FontWeight.Normal, maxLines = 2, align = RemoteTextAlign.Center)
                RemoteBox(
                    modifier = RemoteModifier
                        .padding(top = 6.rdp)
                        .fillMaxWidth()
                        .height(32.rdp)
                        .clip(RemoteRoundedCornerShape(16.rdp))
                        .background(c.primary),
                    contentAlignment = RemoteAlignment.Center,
                ) {
                    Label("Directions".rs, c.onPrimary, size = 13, weight = FontWeight.Bold)
                }
            }
        }
    }
}
