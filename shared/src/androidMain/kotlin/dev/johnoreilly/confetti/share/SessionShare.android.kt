package dev.johnoreilly.confetti.share

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberShareAction(): (ShareContent) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { content ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, content.title)
                putExtra(Intent.EXTRA_TITLE, content.title)
                putExtra(Intent.EXTRA_TEXT, content.text)
            }
            val chooser = Intent.createChooser(send, null)
            if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }
}
