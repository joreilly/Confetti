package dev.johnoreilly.confetti.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Uses the Web Share API where the browser has it, otherwise copies the message to the clipboard. */
@Composable
actual fun rememberShareAction(): (ShareContent) -> Unit = remember {
    { content -> share(content.title, content.text.removeSuffix(content.url).trimEnd(), content.url) }
}

private fun share(title: String, text: String, url: String) {
    js(
        """
        {
            if (navigator.share) {
                navigator.share({ title: title, text: text, url: url }).catch(function () {});
            } else if (navigator.clipboard) {
                navigator.clipboard.writeText(text + "\n\n" + url);
            }
        }
        """
    )
}
