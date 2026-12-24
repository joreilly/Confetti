package dev.johnoreilly.confetti.agent

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.mlkit.genai.agent.Agent
import com.google.mlkit.genai.agent.AgentCompactionConfig
import com.google.mlkit.genai.agent.AgentEvent
import com.google.mlkit.genai.agent.AgentRunner
import com.google.mlkit.genai.agent.AgentSession
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Content
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/**
 * The conference assistant on Android: an on-device agent (ML Kit GenAI agent API, Gemini Nano
 * through AICore) whose tools are Confetti's own AppFunctions, from
 * [dev.johnoreilly.confetti.functions.BaseConfettiAppFunctionService]: the same functions the
 * system offers to assistants.
 *
 * Needs Android 16 (AppFunctions) and a device that supports Gemini Nano; anywhere else
 * [availability] is [Availability.Unavailable] and the app hides the assistant.
 */
class MlKitConferenceAssistant(
    private val context: Context,
    private val repository: ConfettiRepository,
) : ConferenceAssistant {

    override val description: String =
        "Hi, I'm a conference assistant. I run on this device with Gemini Nano, using Confetti's " +
            "own session and speaker data. Ask me about sessions, speakers and topics at this conference."

    // App-wide, so a download started from one screen isn't cancelled by leaving it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val availability = scope.async(start = CoroutineStart.LAZY) { checkAvailability() }
    private val chatCount = AtomicInteger()

    override suspend fun availability(): Availability = availability.await()

    private suspend fun checkAvailability(): Availability {
        if (Build.VERSION.SDK_INT < 36) {
            return unavailable("AppFunctions need Android 16 (API 36); this is API ${Build.VERSION.SDK_INT}.")
        }
        // Everything ML Kit, getClient() included, stays inside the try: a failure here must hide
        // the assistant, never crash the app.
        var model: GenerativeModel? = null
        return try {
            model = Generation.getClient()
            when (val status = model.checkStatus()) {
                FeatureStatus.AVAILABLE -> Availability.Available
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> download(model)
                else -> unavailable("Gemini Nano isn't available on this device (status $status).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            unavailable("Couldn't check for Gemini Nano: ${e.message}")
        } finally {
            model?.close()
        }
    }

    private suspend fun download(model: GenerativeModel): Availability {
        var result: Availability = unavailable("Gemini Nano's download ended without completing.")
        model.download().collect { status ->
            when (status) {
                DownloadStatus.DownloadCompleted -> result = Availability.Available
                is DownloadStatus.DownloadFailed ->
                    result = unavailable("Gemini Nano's download failed: ${status.e.message}")
                else -> Unit
            }
        }
        return result
    }

    private fun unavailable(reason: String): Availability.Unavailable {
        Log.i(TAG, "Conference assistant unavailable: $reason")
        return Availability.Unavailable(reason)
    }

    override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat =
        Chat(conference, history, sessionId = "confetti-$conference-${chatCount.incrementAndGet()}")

    private inner class Chat(
        private val conference: String,
        private val history: List<ConferenceAssistant.Exchange>,
        private val sessionId: String,
    ) : ConferenceAssistant.Chat {
        private val mutex = Mutex()
        private var runner: AgentRunner? = null
        private var session: AgentSession? = null

        // Created on the first question: the instructions name the conference's dates, which
        // need a (cached) lookup.
        private suspend fun session(): AgentSession = mutex.withLock {
            session ?: AgentRunner(context, agent()).let { newRunner ->
                runner = newRunner
                newRunner.getOrCreateSession(sessionId).also { session = it }
            }
        }

        private suspend fun agent(): Agent = Agent.builder()
            .setName("Confetti")
            .setInstructions(
                listOfNotNull(assistantInstructions(repository, conference), recap(history)).joinToString("\n\n")
            )
            // Only these AppFunctions, not every one the app has: listSessions and listSpeakers
            // return the whole conference, more than Gemini Nano's context holds.
            .addAppFunctionIds(AGENT_FUNCTION_IDS)
            .setMaxTurns(8)
            // Every request carries the whole conversation, tool results included, so a few searches
            // would fill Gemini Nano's context and every later question would fail. Drop the oldest
            // events instead. Not summarized: that takes another model call and could garble IDs and
            // times, which the agent can look up again.
            .setCompactionConfig(
                AgentCompactionConfig.withTokenThreshold(
                    COMPACTION_TOKEN_THRESHOLD,
                    AgentCompactionConfig.DEFAULT_EVENT_RETENTION_SIZE,
                    AgentCompactionConfig.Strategy.SLIDING_WINDOW,
                )
            )
            .build()

        override fun ask(question: String): Flow<Event> = flow {
            var answer = ""
            session().runAsync(Content.builder().text(question).build()).collect { event ->
                when (event) {
                    is AgentEvent.FunctionCall -> emit(Event.ToolCall(event.describe()))
                    // Partial text may arrive as deltas or as the text so far: a partial that
                    // extends what we have replaces it, any other is appended; a complete
                    // message replaces the partials before it.
                    is AgentEvent.TextMessage -> {
                        answer = when {
                            !event.isPartial -> event.text
                            event.text.startsWith(answer) -> event.text
                            else -> answer + event.text
                        }
                        emit(Event.Answer(answer.trim()))
                    }
                    is AgentEvent.FunctionResponse -> emit(event.response.toToolResult(event.name.functionName()))
                    else -> Unit
                }
            }
        }.flowOn(Dispatchers.Default)

        override suspend fun close() {
            mutex.withLock {
                val current = session
                session = null
                try {
                    current?.delete()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't delete agent session $sessionId", e)
                }
                current?.close()
                runner?.close()
                runner = null
            }
        }
    }

    private companion object {
        const val TAG = "ConfettiAssistant"

        // Instructions and tools count towards it. Below Gemini Nano's limit of about 4,000 tokens.
        const val COMPACTION_TOKEN_THRESHOLD = 3_000
    }
}

private fun AgentEvent.FunctionCall.describe(): String = describeCall(name.functionName(), args)

// AppFunction IDs look like "package.Class#function"; the function name is enough to show.
private fun String.functionName() = substringAfterLast('#').substringAfterLast('.')
