package dev.johnoreilly.confetti.agent

import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionCall
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import com.google.adk.kt.events.Event as AdkEvent

/** ADK's events as the chat shows them. */
class AdkReplyTest {

    private val reply = AdkReply()

    private fun event(vararg parts: Part, partial: Boolean = false, author: String = "confetti") =
        AdkEvent(author = author, content = Content(Role.MODEL, parts.toList()), partial = partial)

    @Test
    fun `streamed text grows, and the complete text replaces it`() {
        assertEquals(listOf(Event.Answer("Try")), reply.accept(event(Part(text = "Try "), partial = true)))
        assertEquals(listOf(Event.Answer("Try Compose")), reply.accept(event(Part(text = "Compose"), partial = true)))
        assertEquals(listOf(Event.Answer("Try Compose.")), reply.accept(event(Part(text = "Try Compose."))))
        // The next step's text starts again.
        assertEquals(listOf(Event.Answer("Or")), reply.accept(event(Part(text = "Or"), partial = true)))
    }

    @Test
    fun `a tool call is shown once, when it is complete`() {
        val call = Part(functionCall = FunctionCall("searchSessions", mapOf("query" to "AI", "day" to null)))
        assertEquals(emptyList<Event>(), reply.accept(event(call, partial = true)))
        assertEquals(listOf(Event.ToolCall("searchSessions(query=AI)")), reply.accept(event(call)))
    }

    @Test
    fun `a tool's result gives what it found`() {
        val found = mapOf("result" to listOf(mapOf("id" to "1", "title" to "Compose Testing")))
        assertEquals(
            listOf(Event.ToolResult(sessions = listOf(Event.Session("1", "Compose Testing", emptyList(), emptyList())), isListing = true)),
            reply.accept(event(Part(functionResponse = FunctionResponse("searchSessions", found)))),
        )
        assertEquals(
            listOf(Event.ToolResult(isListing = true)),
            reply.accept(event(Part(functionResponse = FunctionResponse("searchSessions", mapOf("error" to "offline"))))),
        )
    }

    @Test
    fun `the user's own message is not an answer`() {
        assertEquals(emptyList<Event>(), reply.accept(event(Part(text = "Hi"), author = Role.USER)))
    }

    @Test
    fun `a failed model call fails the question`() {
        val e = assertThrows(IllegalStateException::class.java) {
            reply.accept(AdkEvent(author = "confetti", errorCode = "PERMISSION_DENIED", errorMessage = "AI Logic is off"))
        }
        assertEquals("AI Logic is off", e.message)
    }
}
