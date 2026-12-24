package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import dev.johnoreilly.confetti.presentation.ConferenceAgentComponent.Message
import kotlin.test.Test
import kotlin.test.assertEquals

class ConferenceAgentMessagesTest {

    @Test
    fun streamedAnswerGrowsInPlaceAfterToolCalls() {
        val messages = listOf(Message.System("Hi"), Message.User("AI talks?"))
            .withEvent(Event.ToolCall("searchSessions(query=AI)"))
            .withEvent(Event.Answer("There are"))
            .withEvent(Event.Answer("There are two."))

        assertEquals(
            listOf(
                Message.System("Hi"),
                Message.User("AI talks?"),
                Message.ToolCall("searchSessions(query=AI)"),
                Message.Agent("There are two."),
            ),
            messages,
        )
    }

    @Test
    fun answerToANewQuestionIsANewMessage() {
        val messages = listOf(Message.User("First?"), Message.Agent("One."), Message.User("Second?"))
            .withEvent(Event.Answer("Two."))

        assertEquals(
            listOf(Message.User("First?"), Message.Agent("One."), Message.User("Second?"), Message.Agent("Two.")),
            messages,
        )
    }

    @Test
    fun cardsReplaceOnlyTheLatestAnswer() {
        val earlier = listOf(Message.User("First?"), Message.Agent("One."), Message.User("Second?"))
        val call = Message.ToolCall("searchSessions(query=AI)")

        assertEquals(
            earlier + call + Message.Cards(areTheAnswer = true),
            (earlier + Message.Agent("Let me look.") + call).withCardsAsAnswer(Message.Cards()),
        )
    }
}
