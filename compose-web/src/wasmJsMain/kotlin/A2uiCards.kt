@file:OptIn(ExperimentalWasmJsInterop::class)

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import dev.johnoreilly.confetti.agent.A2ui
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.NativeComponents
import kotlinx.browser.document
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.w3c.dom.HTMLElement
import kotlin.js.Promise

/**
 * Confetti's own components, with the assistant's cards drawn as one A2UI surface an answer, in the
 * page over the app's canvas (a2ui-cards.mjs): a session with the conference catalog's design for
 * `confetti/chat-item@1`, a speaker with A2UI's basic catalog. Laid out as the assistant's model
 * wrote it, or the app. Confetti's own cards show until the surface is drawn, and stay where it
 * can't be.
 */
open class A2uiChatComponents : NativeComponents() {

    override val chatItemsOnTop = true

    @Composable
    override fun ChatItems(items: List<ChatItemModel>, layout: AnswerLayout) {
        val cards = items.map { it.cardId }
        var height by remember(cards) { mutableStateOf<Int?>(null) }
        var failed by remember(cards) { mutableStateOf(false) }
        if (failed) return super.ChatItems(items, layout)
        Box {
            // Laid out before it shows: its height is only known once it is drawn.
            A2uiSurface(
                items = items,
                layout = layout,
                modifier = Modifier.fillMaxWidth().height((height ?: 1).dp),
                onHeight = { height = it },
                onFailed = { println("Confetti: the assistant's cards are drawn natively: $it"); failed = true },
            )
            if (height == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { super.ChatItems(items, layout) }
            }
        }
    }
}

/** What this app can draw an assistant's answer with, as A2UI's `a2uiClientCapabilities`; null when nothing. */
suspend fun a2uiCapabilities(): String? = try {
    loadCards().await<A2uiCardsModule>().clientCapabilities(CATALOG).await<JsString>().toString()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    println("Confetti: no A2UI here: $e")
    null
}

private val ChatItemModel.cardId get() = A2ui.cardId(id, isSpeaker)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun A2uiSurface(
    items: List<ChatItemModel>,
    layout: AnswerLayout,
    modifier: Modifier,
    onHeight: (Int) -> Unit,
    onFailed: (String) -> Unit,
) {
    val key = items.map { it.cardId }
    val host = remember(key) { document.createElement("div") as HTMLElement }
    val current by rememberUpdatedState(items)
    val values = items.toJson()
    var surface by remember(key) { mutableStateOf<A2uiSurfaceHandle?>(null) }

    val colors = MaterialTheme.colorScheme
    // A card's surface is the schedule's: this app draws its own session cards, not Livery's.
    val roles = listOf(
        "primary" to colors.primary, "on-primary" to colors.onPrimary,
        "secondary" to colors.secondary, "tertiary" to colors.tertiary,
        "surface" to colors.surfaceContainerLow,
        "on-surface" to colors.onSurface, "on-surface-variant" to colors.onSurfaceVariant,
        "outline" to colors.outlineVariant, "background" to colors.background,
    )
    HtmlElementView(
        factory = { host },
        modifier = modifier,
        update = { element ->
            roles.forEach { (role, color) -> element.style.setProperty("--livery-$role", color.toCss()) }
            element.style.setProperty("color-scheme", if (colors.background.luminance() < 0.5f) "dark" else "light")
        },
    )

    DisposableEffect(key) {
        var disposed = false
        loadCards().then(
            onFulfilled = { cards ->
                if (!disposed) {
                    cards.showAnswer(
                        host, CATALOG, current.toJson(), layout.catalogId, layout.toA2ui(),
                        onAction = { name, card ->
                            current.find { it.cardId == card }?.let { if (name == "open") it.onOpen() else if (name == "toggle") it.onToggle() }
                        },
                        onHeight = { onHeight(it.toInt()) },
                        onFailed = onFailed,
                    ).then { if (disposed) it.remove() else surface = it; null }
                }
                null
            },
            onRejected = { onFailed("$it"); null },
        )
        onDispose { disposed = true; surface?.remove() }
    }
    LaunchedEffect(surface, values) { surface?.update(values) }
}

/** Each card's ID, and the contract's inputs (ChatItemContract); a blank one is as good as none. */
private fun List<ChatItemModel>.toJson(): String = JsonArray(
    map { item ->
        JsonObject(
            mapOf(
                "id" to JsonPrimitive(item.cardId),
                // The contract's lengths: Livery refuses a longer value.
                "title" to JsonPrimitive(item.title.take(120)),
                "time" to JsonPrimitive(item.time.orEmpty().take(32)),
                "detail" to JsonPrimitive(item.detail.orEmpty().take(80)),
                "person" to JsonPrimitive(item.isSpeaker),
                "photo" to JsonPrimitive(item.photoUrl.orEmpty()),
                "summary" to JsonPrimitive(item.summary.orEmpty().take(400)),
                "expanded" to JsonPrimitive(item.isExpanded),
            )
        )
    }
).toString()

private fun Color.toCss(): String = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

// Where the released apps read their designs, and the key they trust (livery/android/signing).
internal const val CATALOGS_URL = "https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/catalogs"
private const val CATALOG_URL = "$CATALOGS_URL/confetti/"
internal const val KEY_ID = "confetti"
internal const val PUBLIC_KEY = "q4tqwcXBW1Gy9NXBvF1Bn0Rxh+DVQozKE4TXoDnXQXc="

private external interface A2uiCardsModule : JsAny {
    fun clientCapabilities(catalog: JsAny): Promise<JsString>

    fun showAnswer(
        host: HTMLElement,
        catalog: JsAny,
        items: String,
        layoutCatalog: String?,
        layoutComponents: String,
        onAction: (name: String, card: String) -> Unit,
        onHeight: (Double) -> Unit,
        onFailed: (String) -> Unit,
    ): Promise<A2uiSurfaceHandle>
}

private external interface A2uiSurfaceHandle : JsAny {
    fun update(items: String)
    fun remove()
}

private val CATALOG = catalogConfig(A2ui.CONFETTI_CATALOG, CATALOG_URL, KEY_ID, PUBLIC_KEY)

/** Its own bundle, fetched with the first question: visitors who never ask don't download A2UI. */
private fun loadCards(): Promise<A2uiCardsModule> = js("import('./a2ui-cards.mjs')")

private fun catalogConfig(id: String, url: String, keyId: String, publicKey: String): JsAny =
    js("({ id: id, url: url, keyId: keyId, publicKey: publicKey })")
