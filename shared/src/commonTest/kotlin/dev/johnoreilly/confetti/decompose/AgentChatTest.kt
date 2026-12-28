package dev.johnoreilly.confetti.decompose

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Exchange
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent.Message
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val AgentChatTest by testSuite {
    testFixture { AgentChatTestFixture() } asContextForEach {
        test("aRestoredChatCarriesOn") {
            val first = chat(FakeAssistant())
            first.ask("AI talks?")
            first.updateInputText("And on")
            val before = first.state.value
            val saved = first.saved()
            first.onDestroy()

            val assistant = FakeAssistant()
            val second = chat(assistant, saved)
            assertEquals(before, second.state.value)

            second.ask("And on Friday?")
            assertEquals(listOf(listOf(Exchange("AI talks?", "Answer to AI talks?"))), assistant.histories)
            assertEquals(Message.Agent("Answer to And on Friday?"), second.state.value.messages.last())
            second.onDestroy()
        }

        test("aQuestionBeingAnsweredGoesBackToTheDraft") {
            val chat = chat(FakeAssistant { if (it == "Second?") CompletableDeferred<String>().await() else "One." })
            chat.ask("First?")
            chat.ask("Second?")
            assertTrue(chat.state.value.isLoading)

            val restored = chat(FakeAssistant(), chat.saved())
            val state = restored.state.value
            assertEquals(listOf(Message.System("On device"), Message.User("First?"), Message.Agent("One.")), state.messages)
            assertEquals("Second?", state.inputText)
            assertFalse(state.isLoading)
            chat.onDestroy()
            restored.onDestroy()
        }

        test("cardsAreLoadedAgain") {
            val layout = AnswerLayout(listOf(AnswerLayout.Heading("Pioneers"), AnswerLayout.Card("ada", isSpeaker = true)))
            val saved = SavedAgentChat(
                assistant = "On device",
                messages = listOf(
                    SavedMessage.User("Who?"),
                    SavedMessage.Cards(layout, areTheAnswer = true, text = "Ada"),
                    SavedMessage.User("Tell me about Ada"),
                    SavedMessage.Agent("Ada speaks."),
                    SavedMessage.Cards(layout, areTheAnswer = false, text = "Ada"),
                ),
            )
            val loaded = CompletableDeferred<Message.Cards?>()
            val chat = chat(FakeAssistant(), saved) { loaded.await() }
            // Until then the words stand in for an answer, and a save loses nothing.
            val greeting = Message.System("On device")
            val question = Message.User("Tell me about Ada")
            val answer = Message.Agent("Ada speaks.")
            assertEquals(
                listOf(greeting, Message.User("Who?"), Message.Agent("Ada"), question, answer),
                chat.state.value.messages,
            )
            assertEquals(saved, chat.save())
            chat.ask("More?")
            val more = listOf(SavedMessage.User("More?"), SavedMessage.Agent("Answer to More?"))
            assertEquals(saved.messages + more, chat.save().messages)

            loaded.complete(Message.Cards(speakers = listOf(ada)))
            val cards = Message.Cards(speakers = listOf(ada), layout = layout)
            assertEquals(
                listOf(greeting, Message.User("Who?"), cards.copy(areTheAnswer = true), question, answer, cards) +
                    listOf(Message.User("More?"), Message.Agent("Answer to More?")),
                chat.state.value.messages,
            )
            assertEquals(saved.messages + more, chat.save().messages)
            chat.onDestroy()
        }

        test("aChatIsOnlyRestoredWithTheAssistantItWasHadWith") {
            val onDevice = FakeAssistant()
            val cloud = FakeAssistant("Cloud")
            val first = chat(cloud)
            first.ask("AI talks?")
            val saved = first.saved()
            first.onDestroy()

            // Just after launch the choice isn't read yet, and the default is on the device.
            val choice = CompletableDeferred<ConferenceAssistant>()
            val again = chat(Offered(onDevice, choice), saved)
            assertEquals(saved, again.save())
            choice.complete(cloud)
            assertEquals(first.state.value.messages, again.state.value.messages)
            again.onDestroy()

            val other = chat(onDevice, saved)
            assertEquals(listOf<Message>(Message.System("On device")), other.state.value.messages)
            other.ask("Hello?")
            assertEquals(listOf(emptyList()), onDevice.histories)
            other.onDestroy()
        }

        test("aRestartedChatForgets") {
            val saved = SavedAgentChat("On device", listOf(SavedMessage.User("A?"), SavedMessage.Agent("A.")))
            val assistant = FakeAssistant()
            val chat = chat(assistant, saved)
            chat.restart()
            assertEquals(SavedAgentChat("On device"), chat.save())
            chat.ask("B?")
            assertEquals(listOf(emptyList()), assistant.histories)
            chat.onDestroy()
        }

        test("onlyWholeRecentExchangesAreSavedWhenThereIsTooMuch") {
            val old = listOf(SavedMessage.User("old"), SavedMessage.Agent("a".repeat(50)))
            val recent = listOf(SavedMessage.User("new"), SavedMessage.ToolCall("call"), SavedMessage.Agent("b".repeat(20)))
            assertEquals(recent, (old + recent).withinSavedSize(limit = 60))
            assertEquals(old + recent, (old + recent).withinSavedSize(limit = 200))
            assertEquals(emptyList(), (old + recent).withinSavedSize(limit = 10))
        }
    }
}

private class AgentChatTestFixture {
    val ada = SpeakerDetails(
        __typename = "Speaker", id = "ada", name = "Ada", photoUrl = null, photoUrlThumbnail = null, tagline = null,
        company = null, companyLogoUrl = null, city = null, bio = null, sessions = emptyList(), socials = emptyList(),
    )

    suspend fun chat(
        assistant: ConferenceAssistant,
        saved: SavedAgentChat? = null,
        cards: suspend () -> Message.Cards? = { null },
    ) = AgentChat("conf", null, assistant, saved, { if (it.speakerIds.isEmpty()) null else cards() }, UnconfinedTestDispatcher(currentCoroutineContext()[TestCoroutineScheduler]))

    fun AgentChat.ask(question: String) {
        updateInputText(question)
        sendMessage()
    }

    /** As the system keeps it: written out and read back. */
    fun AgentChat.saved(): SavedAgentChat =
        Json.decodeFromString(SavedAgentChat.serializer(), Json.encodeToString(SavedAgentChat.serializer(), save()))
}

private class FakeAssistant(
    override val description: String = "On device",
    private val answer: suspend (String) -> String = { "Answer to $it" },
) : ConferenceAssistant {
    val histories = mutableListOf<List<Exchange>>()
    override suspend fun availability() = ConferenceAssistant.Availability.Available
    override fun startChat(conference: String, history: List<Exchange>) = object : ConferenceAssistant.Chat {
        init { histories += history }
        override fun ask(question: String): Flow<Event> = flow { emit(Event.Answer(answer(question))) }
        override suspend fun close() = Unit
    }
}

/** What offers engines: the default one until [choice] is read. */
private class Offered(default: ConferenceAssistant, private val choice: CompletableDeferred<ConferenceAssistant>) :
    ConferenceAssistant by default {
    override val current = default
    override suspend fun chosen() = choice.await()
}
