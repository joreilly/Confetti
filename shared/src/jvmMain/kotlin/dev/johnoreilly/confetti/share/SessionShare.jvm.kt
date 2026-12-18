package dev.johnoreilly.confetti.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/** Desktop has no share sheet: copy the message, link included, to the clipboard. */
@Composable
actual fun rememberShareAction(): (ShareContent) -> Unit = remember {
    { content ->
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(content.text), null)
    }
}
