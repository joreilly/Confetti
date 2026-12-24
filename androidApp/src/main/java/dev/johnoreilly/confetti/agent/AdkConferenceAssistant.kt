package dev.johnoreilly.confetti.agent

import android.content.Context
import android.os.Build
import com.google.adk.firebase.models.Firebase
import com.google.adk.kt.agents.LlmAgent
import com.google.adk.kt.agents.RunConfig
import com.google.adk.kt.agents.StreamingMode
import com.google.adk.kt.annotations.ExperimentalAppFunctionsFeature
import com.google.adk.kt.runners.InMemoryRunner
import com.google.adk.kt.tools.ToolFilter
import com.google.adk.kt.tools.appfunctions.AppFunctionsToolset
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.Role
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import dev.johnoreilly.confetti.BuildConfig
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import com.google.adk.kt.events.Event as AdkEvent

/**
 * The conference assistant on a cloud model: an agent built with Google's Agent Development Kit
 * (ADK), using Gemini through Firebase AI Logic, whose tools are the same AppFunctions as
 * [MlKitConferenceAssistant]'s. The tools run on the device; the questions, and what the tools
 * return, are sent to the model.
 *
 * Unlike the on-device model, it is large enough to lay out an answer itself: it is told every component
 * there is, A2UI's and the conference's Livery designs, and shows a UI with [ShowUiTool].
 *
 * Needs Android 16 (AppFunctions), but no on-device model. The Firebase project must have AI Logic
 * enabled and accept this build through App Check (see [firebaseApp]); otherwise asking fails with
 * Firebase's own error.
 */
class AdkConferenceAssistant(
    private val context: Context,
    private val repository: ConfettiRepository,
    /** What draws a UI the model writes for a conference; null where nothing does, and it isn't offered. */
    private val ui: (conference: String) -> AssistantUi? = { null },
) : ConferenceAssistant {

    override val description: String =
        "Hi, I'm a conference assistant. I use Gemini in the cloud, so your questions and the " +
            "conference data I look up, including your bookmarks if you ask about them, are sent to " +
            "Google. Ask me about sessions, speakers and topics at this conference."

    private val chatCount = AtomicInteger()

    override suspend fun availability(): Availability =
        if (Build.VERSION.SDK_INT >= 36) {
            Availability.Available
        } else {
            Availability.Unavailable("AppFunctions need Android 16 (API 36); this is API ${Build.VERSION.SDK_INT}.")
        }

    override fun startChat(conference: String, history: List<ConferenceAssistant.Exchange>): ConferenceAssistant.Chat =
        Chat(conference, history, sessionId = "confetti-$conference-${chatCount.incrementAndGet()}")

    private inner class Chat(
        private val conference: String,
        private val history: List<ConferenceAssistant.Exchange>,
        private val sessionId: String,
    ) : ConferenceAssistant.Chat {
        private val mutex = Mutex()
        private var runner: InMemoryRunner? = null
        private val assistantUi = ui(conference)
        private val showUi = assistantUi?.let { ShowUiTool(it) { assistantFacts(repository, conference) } }

        // Created on the first question: the instructions name the conference's dates, which
        // need a (cached) lookup.
        private suspend fun runner(): InMemoryRunner = mutex.withLock {
            runner ?: InMemoryRunner(agent(), appName = "confetti").also { runner = it }
        }

        @OptIn(ExperimentalAppFunctionsFeature::class)
        private suspend fun agent() = LlmAgent(
            name = "confetti",
            model = Firebase.create(
                MODEL,
                FirebaseAI.getInstance(firebaseApp(), GenerativeBackend.googleAI()),
            ),
            // Static, as ADK fills in what the other kind has in braces, and A2UI's catalogs are JSON.
            staticInstruction = Content.fromText(
                Role.SYSTEM,
                listOfNotNull(
                    assistantInstructions(repository, conference),
                    assistantUi?.instructions(),
                    recap(history),
                ).joinToString("\n\n"),
            ),
            tools = listOfNotNull(showUi),
            toolsets = listOf(
                AppFunctionsToolset(
                    context = context,
                    toolFilter = ToolFilter.AllowList(AGENT_FUNCTIONS.toSet()),
                    // The app's own guidance is for other apps' agents, and names functions this
                    // one isn't given.
                    injectAppMetadata = false,
                )
            ),
        )

        override fun ask(question: String): Flow<Event> = flow {
            val reply = AdkReply()
            showUi?.start()
            runner().runAsync(
                userId = "user",
                sessionId = sessionId,
                newMessage = Content.fromText(Role.USER, question),
                runConfig = RunConfig(streamingMode = StreamingMode.SSE, maxLlmCalls = 10),
            ).collect { event -> (reply.accept(event) + showUi?.take().orEmpty()).forEach { emit(it) } }
        }.flowOn(Dispatchers.Default)

        override suspend fun close() {
            mutex.withLock {
                // The conversation is only in the runner's memory, so it goes with it.
                runner?.close()
                runner = null
            }
        }
    }

    /**
     * The app's Firebase, with App Check set up: AI Logic only answers requests it vouches for, so
     * that nobody else can spend the project's quota. Done here rather than at launch, so that it
     * costs nothing to those who never use this engine.
     *
     * Debug builds log a token to register in the Firebase console (App Check > Apps > Manage debug
     * tokens), once per install. Other builds must come from Google Play.
     */
    private fun firebaseApp(): FirebaseApp = FirebaseApp.getInstance().also { app ->
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
            if (BuildConfig.DEBUG) {
                DebugAppCheckProviderFactory.getInstance()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
        )
    }

    private companion object {
        const val MODEL = "gemini-3.8-flash"
    }
}

/** Turns one reply's ADK events into the assistant's. */
internal class AdkReply {
    private var partial = ""

    fun accept(event: AdkEvent): List<Event> {
        if (event.author == Role.USER) return emptyList()
        val text = event.contentText()
        // ADK reports a failed model call as an event, not an exception.
        val error = event.errorMessage ?: event.errorCode
        if (error != null && text.isBlank()) throw IllegalStateException(error)
        if (event.partial) {
            // Partial text arrives as deltas; the complete event after them has all of it, and the
            // function calls that partials may only have part of.
            if (text.isEmpty()) return emptyList()
            partial += text
            return partial.trim().takeIf { it.isNotEmpty() }?.let { listOf(Event.Answer(it)) }.orEmpty()
        }
        partial = ""
        return buildList {
            if (text.isNotBlank()) add(Event.Answer(text.trim()))
            // show_ui looks nothing up: what it shows is the answer.
            event.functionCalls().filter { it.name != SHOW_UI }.forEach { add(Event.ToolCall(describeCall(it.name, it.args))) }
            event.functionResponses().filter { it.name != SHOW_UI }.forEach { add(it.response.toToolResult(it.name)) }
        }
    }
}
