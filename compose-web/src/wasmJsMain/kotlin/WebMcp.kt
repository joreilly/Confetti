@file:OptIn(ExperimentalWasmJsInterop::class)

import androidx.compose.runtime.snapshotFlow
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceTools
import dev.johnoreilly.confetti.presentation.AppRoute
import dev.johnoreilly.confetti.presentation.AppViewModel
import dev.johnoreilly.confetti.presentation.ConferencePage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

/**
 * Offers [ConferenceTools] to the visitor's own agent through WebMCP, the page's
 * `document.modelContext`: https://github.com/webmachinelearning/webmcp. The app is drawn on a
 * canvas, so without them an agent has little but screenshots to go by.
 *
 * Few browsers have it yet, and Chrome only with a flag or an origin trial; elsewhere this does nothing.
 */
class WebMcp(
    private val app: AppViewModel,
    private val repository: ConfettiRepository,
) {
    /** Until cancelled; the app has one, for as long as it runs. */
    suspend fun offerTools(): Unit = coroutineScope {
        if (!hasModelContext()) return@coroutineScope
        val tools = ConferenceTools(
            repository = repository,
            shownConference = { (app.navigation.route as? AppRoute.Conference)?.conference },
            openSession = ::openSession,
        )
        tools.all.forEach { tool ->
            registerTool(
                name = tool.name,
                title = tool.title,
                description = tool.description,
                inputSchema = tool.inputSchema.toString(),
                isReadOnly = tool.isReadOnly,
            ) { input, resolve ->
                launch {
                    val result = try {
                        tool.call(Json.parseToJsonElement(input).jsonObject)
                    } catch (e: Exception) {
                        // Not a rejection: Chrome gives the agent only "Tool execution failed" for those.
                        buildJsonObject { put("error", e.message ?: "The tool failed.") }
                    }
                    resolve(result.toString())
                }
            }
        }
        awaitCancellation()
    }

    private suspend fun openSession(conference: String, sessionId: String) {
        val session = AppRoute.Conference(conference, ConferencePage.Session(sessionId))
        app.showRoute(session)
        // Another conference is looked up before it is shown.
        withTimeout(10.seconds) { snapshotFlow { app.navigation.route }.first { it == session } }
    }
}

private fun hasModelContext(): Boolean = js("typeof document.modelContext?.registerTool === 'function'")

// What the tools return was written by speakers and organisers, which untrustedContentHint tells the agent.
private fun registerTool(
    name: String,
    title: String,
    description: String,
    inputSchema: String,
    isReadOnly: Boolean,
    execute: (input: String, resolve: (String) -> Unit) -> Unit,
): Unit = js(
    """{
        Promise.resolve(document.modelContext.registerTool({
            name: name,
            title: title,
            description: description,
            inputSchema: JSON.parse(inputSchema),
            annotations: { readOnlyHint: isReadOnly, untrustedContentHint: true },
            execute: (input) => new Promise((resolve) => execute(
                JSON.stringify(input ?? {}),
                (result) => resolve(JSON.parse(result)),
            )),
        })).catch((e) => console.warn('WebMCP tool ' + name + ' was not registered', e));
    }"""
)
