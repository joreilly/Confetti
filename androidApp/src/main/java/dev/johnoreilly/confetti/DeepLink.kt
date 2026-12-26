package dev.johnoreilly.confetti

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StrictMode
import androidx.core.app.TaskStackBuilder

data class DeepLinkInfo(
    val conferenceId: String,
    val sessionId: String? = null,
)

/**
 * From a deep link like `https://confetti-app.dev/conference/devfeststockholm2023`
 * or `https://confetti-app.dev/conference/devfeststockholm2023/session/123`
 * extracts conference and optional session IDs.
 */
fun Uri.extractDeepLinkInfoOrNull(): DeepLinkInfo? {
    if (host != "confetti-app.dev") return null
    val path = path ?: return null
    if (path.firstOrNull() != '/') return null
    val parts = path.substring(1).split('/')
    if (parts.getOrNull(0) != "conference") return null
    val conferenceId = parts.getOrNull(1) ?: return null
    if (!conferenceId.all { it.isLetterOrDigit() }) return null

    val sessionId = if (parts.getOrNull(2) == "session") {
        parts.getOrNull(3)
    } else {
        null
    }

    return DeepLinkInfo(conferenceId = conferenceId, sessionId = sessionId)
}

/**
 * From `https://confetti-app.dev/livery/pr/<n>`, the link the Livery templates workflow puts on a
 * pull request, its number: the app offers to preview that pull request's Livery catalogs for an
 * hour. Null for any other link.
 */
fun Uri.liveryPreviewPullRequestOrNull(): Int? {
    if (host != "confetti-app.dev") return null
    val parts = path?.trim('/')?.split('/') ?: return null
    if (parts.size != 3 || parts[0] != "livery" || parts[1] != "pr") return null
    return parts[2].toIntOrNull()?.takeIf { it > 0 }
}

/**
 * Starts this activity again in a task of its own when a link opened it in one whose state isn't
 * known; true if so, and there is nothing more for `onCreate` to do.
 * https://developer.android.com/guide/navigation/design/deep-link#handle
 */
internal fun Activity.restartForDeepLink(): Boolean {
    val isInNewTask = intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0
    val isTaskCleared = intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0
    if (intent.data == null || !isInNewTask || isTaskCleared) return false

    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    // Launching the intent we were given is what StrictMode reports as unsafe; it only comes back here.
    val policy = StrictMode.getVmPolicy()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder(policy).permitUnsafeIntentLaunch().build())
    }
    try {
        TaskStackBuilder.create(this).addNextIntentWithParentStack(intent).startActivities()
    } finally {
        StrictMode.setVmPolicy(policy)
    }
    finish()
    @Suppress("DEPRECATION")
    overridePendingTransition(0, 0)
    return true
}
