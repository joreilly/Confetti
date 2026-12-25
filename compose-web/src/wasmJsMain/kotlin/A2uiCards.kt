@file:OptIn(ExperimentalWasmJsInterop::class)

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.NativeComponents
import kotlinx.browser.document
import kotlinx.coroutines.await
import org.w3c.dom.HTMLElement
import kotlin.js.Promise

/**
 * Confetti's own components, with the assistant's sessions drawn as A2UI: the conference catalog's
 * design for `confetti/chat-item@1`, in the page over the app's canvas (a2ui-cards.mjs). Confetti's
 * own card shows until the design is drawn, and stays where it can't be (offline, no WebAssembly
 * features it needs, a catalog without the design).
 */
open class A2uiChatComponents : NativeComponents() {

    override val chatItemsOnTop = true

    @Composable
    override fun ChatItem(item: ChatItemModel) {
        // Livery 0.42.0 draws JPEG photos blank on the web, and most speakers' photos are JPEGs.
        if (item.isSpeaker) return super.ChatItem(item)
        var height by remember(item.id) { mutableStateOf<Int?>(null) }
        var failed by remember(item.id) { mutableStateOf(false) }
        if (failed) return super.ChatItem(item)
        Box {
            // Laid out before it shows: its height is only known once it is drawn.
            A2uiCard(
                item = item,
                modifier = Modifier.fillMaxWidth().height((height ?: 1).dp),
                onHeight = { height = it },
                onFailed = { println("Confetti: an assistant card is drawn natively: $it"); failed = true },
            )
            if (height == null) super.ChatItem(item)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun A2uiCard(item: ChatItemModel, modifier: Modifier, onHeight: (Int) -> Unit, onFailed: (String) -> Unit) {
    val host = remember(item.id) { document.createElement("div") as HTMLElement }
    val current by rememberUpdatedState(item)
    val values = item.toValues()
    var card by remember(item.id) { mutableStateOf<A2uiCardHandle?>(null) }

    val colors = MaterialTheme.colorScheme
    // A card's surface is the schedule's: this app draws its own session cards, not Livery's.
    val roles = listOf(
        "primary" to colors.primary, "on-primary" to colors.onPrimary,
        "secondary" to colors.secondary, "tertiary" to colors.tertiary,
        "surface" to colors.surfaceContainerLow,
        "on-surface" to colors.onSurface, "on-surface-variant" to colors.onSurfaceVariant,
    )
    HtmlElementView(
        factory = { host },
        modifier = modifier,
        update = { element -> roles.forEach { (role, color) -> element.style.setProperty("--livery-$role", color.toCss()) } },
    )

    DisposableEffect(item.id) {
        var disposed = false
        loadCards().then(
            onFulfilled = { cards ->
                if (!disposed) {
                    cards.showCard(
                        host, catalogConfig(CATALOG_URL, KEY_ID, PUBLIC_KEY), current.toValues(),
                        onAction = { name -> if (name == "open") current.onOpen() else if (name == "toggle") current.onToggle() },
                        onHeight = { onHeight(it.toInt()) },
                        onFailed = onFailed,
                    ).then { if (disposed) it.remove() else card = it; null }
                }
                null
            },
            onRejected = { onFailed("$it"); null },
        )
        onDispose { disposed = true; card?.remove() }
    }
    LaunchedEffect(card, item.title, item.time, item.detail, item.summary, item.isExpanded) { card?.update(values) }
}

/** The contract's inputs (ChatItemContract); a blank one is as good as none. */
private fun ChatItemModel.toValues(): JsAny =
    chatItemValues(title, time.orEmpty(), detail.orEmpty(), isSpeaker, summary.orEmpty(), isExpanded)

private fun Color.toCss(): String = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

// Where the released apps read their designs, and the key they trust (livery/android/signing).
internal const val CATALOGS_URL = "https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/catalogs"
private const val CATALOG_URL = "$CATALOGS_URL/confetti/"
internal const val KEY_ID = "confetti"
internal const val PUBLIC_KEY = "q4tqwcXBW1Gy9NXBvF1Bn0Rxh+DVQozKE4TXoDnXQXc="

private external interface A2uiCardsModule : JsAny {
    fun showCard(
        host: HTMLElement,
        catalog: JsAny,
        values: JsAny,
        onAction: (String) -> Unit,
        onHeight: (Double) -> Unit,
        onFailed: (String) -> Unit,
    ): Promise<A2uiCardHandle>
}

private external interface A2uiCardHandle : JsAny {
    fun update(values: JsAny)
    fun remove()
}

/** Its own bundle, fetched with the first card: visitors who never ask don't download A2UI. */
private fun loadCards(): Promise<A2uiCardsModule> = js("import('./a2ui-cards.mjs')")

private fun catalogConfig(url: String, keyId: String, publicKey: String): JsAny =
    js("({ url: url, keyId: keyId, publicKey: publicKey })")

private fun chatItemValues(
    title: String,
    time: String,
    detail: String,
    person: Boolean,
    summary: String,
    expanded: Boolean,
): JsAny = js(
    // The contract's lengths: Livery refuses a longer value.
    """({ title: title.slice(0, 120), time: time.slice(0, 32), detail: detail.slice(0, 80), person: person,
          summary: summary.slice(0, 400), expanded: expanded })"""
)
