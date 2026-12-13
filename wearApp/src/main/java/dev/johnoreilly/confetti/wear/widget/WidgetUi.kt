package dev.johnoreilly.confetti.wear.widget

import androidx.compose.remote.creation.compose.capture.toRemoteImageVector
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.offset
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.modifier.fillMaxHeight
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.contentDescription
import androidx.compose.remote.creation.compose.modifier.semantics
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.remote.creation.compose.vector.painterRemoteVector
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.core.net.toUri
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import com.materialkolor.dynamicColorScheme
import dev.johnoreilly.confetti.wear.ui.toColor

/** The widgets' colours: the conference's theme colour as a dark Material scheme, as the app draws. */
data class WidgetColors(
    val container: Color,
    val surface: Color,
    val primary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
) {
    val containerBrush: WearWidgetBrush get() = WearWidgetBrush.color(RemoteColor(container))

    companion object {
        /** Confetti green, for when there's no conference to take a colour from. */
        val Default = of(null)

        fun of(themeColor: String?): WidgetColors {
            val scheme = dynamicColorScheme(seedColor = themeColor.toColor(), isDark = true, isAmoled = false)
            return WidgetColors(
                container = scheme.surfaceContainerLow,
                surface = scheme.surfaceContainerHigh,
                primary = scheme.primary,
                onSurface = scheme.onSurface,
                onSurfaceVariant = scheme.onSurfaceVariant,
            )
        }
    }
}

val WearWidgetParams.isSmall: Boolean get() = containerType == ContainerInfo.CONTAINER_TYPE_SMALL

/** A tap that opens Confetti at [path] (a `confetti://confetti/…` deep link). */
fun Context.openApp(path: String, requestCode: Int): PendingIntent = PendingIntent.getActivity(
    this,
    requestCode,
    Intent(Intent.ACTION_VIEW, "confetti://confetti/$path".toUri()).setPackage(packageName),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** One or two lines of text, centred, tapping through to [onClick]: what a widget says when it has nothing else to show. */
fun messageWidget(colors: WidgetColors, message: String, onClick: (Context) -> PendingIntent): WearWidgetData =
    WearWidgetDocument(colors.containerBrush) {
        RemoteBox(
            RemoteModifier.fillMaxSize().clickable(rememberPendingIntentAction { onClick(it) }),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteText(
                message.rs,
                color = RemoteColor(colors.onSurface),
                fontSize = 14.rsp,
                textAlign = RemoteTextAlign.Center,
                maxLines = 2,
                overflow = RemoteTextOverflow.Ellipsis,
            )
        }
    }

/**
 * A background-free chevron, laid out [width] wide but drawn [edgeShift] further out, into the
 * padding the host keeps inside the widget, so it hugs the round edge and leaves the text more room.
 * The offset moves the touch target with it.
 */
@RemoteComposable
@Composable
fun StepButton(
    icon: ImageVector,
    enabled: Boolean,
    colors: WidgetColors,
    description: String,
    edgeShift: Float,
    width: Float = STEP_BUTTON_WIDTH,
    onClick: (Context) -> PendingIntent,
) {
    val modifier = RemoteModifier.width(width.rdp).fillMaxHeight()
        .offset(x = edgeShift.rdp)
        .semantics { contentDescription = description.rs }
    RemoteBox(
        if (enabled) modifier.clickable(rememberPendingIntentAction { onClick(it) }) else modifier,
        contentAlignment = RemoteAlignment.Center,
    ) {
        val tint = if (enabled) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.38f)
        RemoteBox(RemoteModifier.size(STEP_ICON_SIZE.rdp).background(painterRemoteVector(icon.toRemoteImageVector(), RemoteColor(tint))))
    }
}

/**
 * How far out a [StepButton] goes: past the host's padding, so the chevron's centre sits
 * [STEP_ICON_EDGE_GAP] in from the widget's own edge rather than inside the content's safe bounds.
 */
fun WearWidgetParams.stepButtonShift(): Float = horizontalPaddingDp + STEP_BUTTON_WIDTH / 2 - STEP_ICON_EDGE_GAP

private const val STEP_ICON_EDGE_GAP = 9f
const val STEP_BUTTON_WIDTH = 20f
private const val STEP_ICON_SIZE = 28f

/** A label over a value, centred in the widget: the countdown and venue widgets' small layout. */
@RemoteComposable
@Composable
fun LabelledValue(
    label: String,
    value: String,
    colors: WidgetColors,
    onClick: (Context) -> PendingIntent,
    valueSize: Int = 18,
) {
    RemoteColumn(
        RemoteModifier.fillMaxSize().clickable(rememberPendingIntentAction { onClick(it) }),
        verticalArrangement = RemoteArrangement.Center,
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteText(
            label.rs, color = RemoteColor(colors.primary), fontSize = 12.rsp,
            maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
        )
        RemoteText(
            value.rs, color = RemoteColor(colors.onSurface), fontSize = valueSize.rsp,
            fontWeight = RemoteFontWeight.Bold, textAlign = RemoteTextAlign.Center,
            maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
        )
    }
}
