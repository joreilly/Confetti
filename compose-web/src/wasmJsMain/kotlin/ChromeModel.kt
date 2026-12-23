@file:OptIn(ExperimentalWasmJsInterop::class)

import dev.johnoreilly.confetti.agent.PromptModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlin.js.Promise

/**
 * Chrome's built-in model (Gemini Nano) through the Prompt API, the page's global `LanguageModel`:
 * https://github.com/webmachinelearning/prompt-api. It runs on the visitor's computer, so it needs
 * no key and no question leaves the browser. Desktop Chrome has it on computers that can run it;
 * everywhere else [status] is Unavailable.
 */
class ChromeModel : PromptModel {

    override suspend fun status(): PromptModel.Status {
        if (!isChrome() || !hasLanguageModel()) return PromptModel.Status.Unavailable
        // A browser may have the API and still refuse it, by policy or in a frame.
        val availability = runCatching { modelAvailability().await<JsString>().toString() }.getOrDefault("unavailable")
        return when (availability) {
            "available" -> PromptModel.Status.Available
            // Creating a session joins a download that already runs, so both ask for a tap.
            "downloadable", "downloading" -> PromptModel.Status.Downloadable
            else -> PromptModel.Status.Unavailable
        }
    }

    override fun download(): Flow<Float> = callbackFlow {
        val abort = AbortController()
        createSession(null, abort.signal) { trySend(it.toFloat()) }.then(
            onFulfilled = { it.destroy(); close(); null },
            onRejected = { close(IllegalStateException("$it")); null },
        )
        awaitClose { abort.abort() }
    }

    override suspend fun open(instructions: String): PromptModel.Session {
        val abort = AbortController()
        // Left while the session is made: aborted, or it would keep its share of the model's memory.
        return try {
            Session(createSession(instructions, abort.signal) {}.await())
        } catch (e: CancellationException) {
            abort.abort()
            throw e
        }
    }

    private class Session(private val session: LanguageModelSession) : PromptModel.Session {
        override suspend fun prompt(text: String, jsonSchema: String): String =
            promptJson(session, text, jsonSchema).await<JsString>().toString()

        override fun stream(text: String): Flow<String> = flow {
            val reader = session.promptStreaming(text).getReader()
            var answer = ""
            try {
                while (true) {
                    val chunk = reader.read().await<StreamChunk>()
                    if (chunk.done) break
                    answer += chunk.value.toString()
                    emit(answer)
                }
            } finally {
                // Stops the model when nobody waits for the answer; does nothing once it is complete.
                reader.cancel()
            }
        }

        override fun close() = session.destroy()
    }
}

private external class AbortController : JsAny {
    val signal: JsAny
    fun abort()
}

private external interface LanguageModelSession : JsAny {
    fun promptStreaming(text: String): TextStream
    fun destroy()
}

private external interface TextStream : JsAny {
    fun getReader(): TextReader
}

private external interface TextReader : JsAny {
    fun read(): Promise<StreamChunk>
    fun cancel(): Promise<JsAny?>
}

private external interface StreamChunk : JsAny {
    val done: Boolean
    val value: JsAny?
}

// Not every browser with the API has a model behind it: Chromium's own builds only echo the question.
private fun isChrome(): Boolean =
    js("!!navigator.userAgentData?.brands.some((b) => b.brand === 'Google Chrome')")

private fun hasLanguageModel(): Boolean = js("typeof LanguageModel !== 'undefined'")

// What is asked of availability() has to be what create() is given.
private fun modelAvailability(): Promise<JsString> = js(
    """LanguageModel.availability({
        expectedInputs: [{ type: 'text', languages: ['en'] }],
        expectedOutputs: [{ type: 'text', languages: ['en'] }],
    })"""
)

private fun createSession(
    instructions: String?,
    signal: JsAny,
    onProgress: (Double) -> Unit,
): Promise<LanguageModelSession> = js(
    """LanguageModel.create({
        expectedInputs: [{ type: 'text', languages: ['en'] }],
        expectedOutputs: [{ type: 'text', languages: ['en'] }],
        ...(instructions ? { initialPrompts: [{ role: 'system', content: instructions }] } : {}),
        signal: signal,
        monitor: (m) => m.addEventListener('downloadprogress', (e) => onProgress(e.loaded)),
    })"""
)

private fun promptJson(session: LanguageModelSession, text: String, jsonSchema: String): Promise<JsString> =
    js("session.prompt(text, { responseConstraint: JSON.parse(jsonSchema) })")
