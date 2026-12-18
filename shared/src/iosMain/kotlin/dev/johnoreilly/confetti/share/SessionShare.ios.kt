package dev.johnoreilly.confetti.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

@Composable
actual fun rememberShareAction(): (ShareContent) -> Unit = remember {
    { content ->
        val items = buildList<Any> {
            // The URL as its own item lets Messages, Mail and social apps build a rich link preview.
            add(content.text.removeSuffix(content.url).trimEnd())
            NSURL.URLWithString(content.url)?.let { add(it) }
        }
        val controller = UIActivityViewController(activityItems = items, applicationActivities = null)
        topViewController()?.let { top ->
            // On iPad the sheet is a popover and needs an anchor.
            controller.popoverPresentationController?.sourceView = top.view
            top.presentViewController(controller, animated = true, completion = null)
        }
    }
}

private fun topViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) {
        top = top.presentedViewController
    }
    return top
}
