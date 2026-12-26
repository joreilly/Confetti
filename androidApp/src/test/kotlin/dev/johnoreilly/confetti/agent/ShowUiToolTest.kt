package dev.johnoreilly.confetti.agent

import com.google.adk.kt.agents.LlmAgent
import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.models.LlmResponse
import com.google.adk.kt.models.Model
import com.google.adk.kt.runners.InMemoryRunner
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionCall
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** The UI a cloud model writes, through ADK's own agent with a scripted model. */
val ShowUiToolTest by testSuite {
    testFixture { ShowUiToolTestFixture() } asContextForEach {
        test("a UI ends the answer, with no second call to the model") {
            val model = Scripted(listOf("[]"))
            assertEquals(listOf(Event.Answer("Here is a plan."), Event.Ui(AgentUi("[]", "{}"))), ask(model))
            assertEquals(1, model.requests.size)
        }

        test("a UI that can't be shown goes back to the model with why") {
            val model = Scripted(listOf("bad", "[]"))
            assertEquals(listOf(Event.Answer("Here is a plan."), Event.Ui(AgentUi("[]", "{}"))), ask(model))
            assertTrue("no root" in model.requests[1].toString())
        }

        test("after two it can't show, the model answers in words") {
            val model = Scripted(listOf("bad", "bad"))
            assertEquals(listOf(Event.Answer("In words.")), ask(model))
            assertTrue("Answer in words" in model.requests[2].toString())
        }

        test("the chat goes on after a UI") {
            val model = Scripted(listOf("[]"))
            assertEquals(Event.Answer("In words."), ask(model, questions = 2).last())
            assertEquals(2, model.requests.size)
        }
    }
}

private class ShowUiToolTestFixture {
    /** Takes anything but "bad". */
    val ui = object : AssistantUi {
        override suspend fun instructions() = ""
        override suspend fun check(components: String, facts: AssistantUi.Facts) =
            if (components == "bad") AssistantUi.Checked.Refused(listOf("no root")) else AssistantUi.Checked.Ok(AgentUi(components, "{}"))
        override fun surface(ui: AgentUi, scope: CoroutineScope): AssistantUi.Surface = error("not drawn here")
    }

    fun ask(model: Scripted, questions: Int = 1): List<Event> = runBlocking {
        val tool = ShowUiTool(ui) { AssistantUi.Facts(emptyList(), emptyList()) }
        val braces = """{"path": "/form/{topic}"}"""
        val agent = LlmAgent(
            name = "confetti", model = model, tools = listOf(tool),
            staticInstruction = Content.fromText(Role.SYSTEM, braces),
        )
        val runner = InMemoryRunner(agent, appName = "confetti")
        val events = (1..questions).flatMap {
            val reply = AdkReply()
            tool.start()
            runner.runAsync(userId = "user", sessionId = "chat", newMessage = Content.fromText(Role.USER, "Plan my day")).toList()
                .flatMap { event -> reply.accept(event) + tool.take() }
        }
        assertTrue("the instructions reach the model as they are", braces in model.requests.first().config.systemInstruction.toString())
        events
    }
}

/** Calls show_ui with each of [calls] in turn, then answers in words. */
private class Scripted(private val calls: List<String>) : Model {
    override val name = "scripted"
    val requests = mutableListOf<LlmRequest>()

    override fun generateContent(request: LlmRequest, stream: Boolean): Flow<LlmResponse> {
        requests += request
        val part = calls.getOrNull(requests.size - 1)
            ?.let { Part(functionCall = FunctionCall(name = SHOW_UI, args = mapOf("message" to "Here is a plan.", "components" to it))) }
            ?: Part(text = "In words.")
        return flowOf(LlmResponse(content = Content(Role.MODEL, listOf(part))))
    }
}
