import androidx.compose.runtime.snapshotFlow
import dev.johnoreilly.confetti.presentation.AppRoute
import dev.johnoreilly.confetti.presentation.AppViewModel
import kotlinx.coroutines.flow.filterNotNull

/**
 * Keeps the browser's address and history in step with the app: each screen has an address, back and
 * forward move between those visited, and one that is typed or pasted opens its screen.
 *
 * The route is after a `#`, as GitHub Pages serves the app at one path and answers any other with a
 * 404.
 */
class BrowserAddress(private val app: AppViewModel) {

    private var shown: AppRoute? = null

    /** The app went back by itself and the browser is following: its popstate is not a request. */
    private var isGoingBack = false

    /** Until cancelled; the app has one, for as long as it runs. */
    suspend fun keepInStep() {
        onPopState(::onAddressChanged)
        snapshotFlow { app.navigation.route }.filterNotNull().collect { route ->
            val isFirst = shown == null
            shown = route
            if (!isGoingBack) follow(route, replace = isFirst)
        }
    }

    private fun follow(route: AppRoute, replace: Boolean = false) {
        val address = route.toAddress()
        when {
            current() == route -> Unit
            replace -> replaceAddress(address)
            // Back in the app is back in the browser too, rather than one more entry.
            previousAddress() == address -> {
                isGoingBack = true
                goBack()
            }
            else -> pushAddress(address)
        }
    }

    private fun onAddressChanged() {
        val shown = shown
        if (isGoingBack) {
            isGoingBack = false
            // The app may have moved on in the meantime.
            if (shown != null) follow(shown)
            return
        }
        val route = current()
        when {
            route == null -> if (shown != null) replaceAddress(shown.toAddress())
            route != shown -> app.showRoute(route)
        }
    }

    private fun AppRoute.toAddress() = "#" + toPath()

    companion object {
        /** The route in the address, if there is one. */
        fun current(): AppRoute? = AppRoute.fromPath(currentHash().removePrefix("#"))
    }
}

private fun currentHash(): String = js("window.location.hash")

// Each entry keeps the address of the one before it, which the browser doesn't tell.
private fun previousAddress(): String? = js("(window.history.state && window.history.state.previous) || null")

private fun pushAddress(address: String): Unit =
    js("window.history.pushState({ previous: window.location.hash }, '', address)")

private fun replaceAddress(address: String): Unit =
    js("window.history.replaceState(window.history.state, '', address)")

private fun goBack(): Unit = js("window.history.back()")

private fun onPopState(listener: () -> Unit): Unit = js("window.addEventListener('popstate', () => listener())")
