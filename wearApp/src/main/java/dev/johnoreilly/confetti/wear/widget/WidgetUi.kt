package dev.johnoreilly.confetti.wear.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.ui.graphics.Color
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.core.net.toUri
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams

val WearWidgetParams.isSmall: Boolean get() = containerType == ContainerInfo.CONTAINER_TYPE_SMALL

/** A tap that opens Confetti at [path] (a `confetti://confetti/…` deep link). */
fun Context.openApp(path: String, requestCode: Int): PendingIntent = PendingIntent.getActivity(
    this,
    requestCode,
    Intent(Intent.ACTION_VIEW, "confetti://confetti/$path".toUri()).setPackage(packageName),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** One or two lines of text, centred, tapping through to [onClick]: what a widget says when it has nothing else to show. */
fun messageWidget(message: String, onClick: (Context) -> PendingIntent): WearWidgetData =
    WearWidgetDocument(WearWidgetBrush.color(RemoteColor(Color(0xFF202124)))) {
        RemoteBox(
            RemoteModifier.fillMaxSize().clickable(rememberPendingIntentAction { onClick(it) }),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteText(
                message.rs,
                color = RemoteColor(Color.White),
                fontSize = 12.rsp,
                textAlign = RemoteTextAlign.Center,
                maxLines = 2,
                overflow = RemoteTextOverflow.Ellipsis,
            )
        }
    }
