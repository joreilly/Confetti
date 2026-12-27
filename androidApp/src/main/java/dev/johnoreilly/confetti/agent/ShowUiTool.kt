package dev.johnoreilly.confetti.agent

import com.apollographql.cache.normalized.FetchPolicy
import com.google.adk.kt.tools.BaseTool
import com.google.adk.kt.tools.ToolContext
import com.google.adk.kt.types.FunctionDeclaration
import com.google.adk.kt.types.Schema
import com.google.adk.kt.types.Type
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event

/**
 * How the cloud model shows a UI it wrote ([AssistantUi]): one call, with the words above it. A UI the
 * app can't show goes back to the model with what is wrong; one it can ends the reply, so there is no
 * second call to the model.
 */
internal class ShowUiTool(
    private val ui: AssistantUi,
    private val facts: suspend () -> AssistantUi.Facts,
) : BaseTool(
    name = SHOW_UI,
    description = "Answers with a UI you write as A2UI components, shown in the chat. Follow the instructions " +
        "under \"Showing a UI\". It ends your answer.",
) {
    private var shown: List<Event> = emptyList()
    private var refusals = 0

    override fun declaration() = FunctionDeclaration(
        name = name,
        description = description,
        parameters = Schema(
            type = Type.OBJECT,
            properties = mapOf(
                MESSAGE to Schema(type = Type.STRING, description = "One or two sentences to show above the UI."),
                COMPONENTS to Schema(type = Type.STRING, description = "The A2UI components: a JSON array, as text."),
            ),
            required = listOf(MESSAGE, COMPONENTS),
        ),
    )

    override suspend fun run(context: ToolContext, args: Map<String, Any?>): Any {
        val message = args[MESSAGE]?.toString()?.trim().orEmpty()
        val components = args[COMPONENTS]?.toString().orEmpty()
        return when (val checked = ui.check(components, facts())) {
            is AssistantUi.Checked.Ok -> {
                shown = listOfNotNull(message.takeIf { it.isNotEmpty() }?.let(Event::Answer), Event.Ui(checked.ui))
                context.actions.skipSummarization = true
                mapOf("result" to "shown")
            }
            is AssistantUi.Checked.Refused -> {
                refusals++
                mapOf(
                    "error" to checked.problems,
                    "next" to if (refusals < MAX_REFUSALS) "Correct these and call $SHOW_UI again."
                    else "Don't call $SHOW_UI again. Answer in words.",
                )
            }
        }
    }

    /** Before each question: what it showed for the last one is done with. */
    fun start() {
        shown = emptyList()
        refusals = 0
    }

    /** What to show, once. */
    fun take(): List<Event> = shown.also { shown = emptyList() }

    private companion object {
        const val MESSAGE = "message"
        const val COMPONENTS = "components"
        const val MAX_REFUSALS = 2
    }
}

internal const val SHOW_UI = "show_ui"

/** All the assistant's UI may show of [conference], with the queries its tools use, so from the cache they filled. */
internal suspend fun assistantFacts(repository: ConfettiRepository, conference: String): AssistantUi.Facts {
    val details = repository.conferences(FetchPolicy.CacheFirst).data?.conferences?.firstOrNull { it.id == conference }
    val data = repository.conferenceData(conference, FetchPolicy.CacheFirst).data
    return AssistantUi.Facts(
        sessions = repository.sessions(conference, null, null, FetchPolicy.CacheFirst)
            .data?.sessions?.nodes.orEmpty().map { it.sessionDetails },
        speakers = data?.speakers?.nodes.orEmpty().map { it.speakerDetails },
        venue = repository.conferenceVenue(conference, FetchPolicy.CacheFirst).data?.venues?.firstOrNull(),
        conferenceName = details?.name,
        conferenceDates = details?.days?.let { days -> listOfNotNull(days.firstOrNull(), days.lastOrNull()).distinct().joinToString(" – ") },
    )
}
