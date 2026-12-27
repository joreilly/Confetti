package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Exchange

/**
 * What was said before, to add to an agent's instructions, or null when nothing was. In the
 * instructions because ML Kit's agent sessions can't be given a history. Only the end of it, cut
 * short: Gemini Nano's context is small, and the agent can look anything up again.
 */
fun recap(history: List<Exchange>): String? {
    if (history.isEmpty()) return null
    return history.takeLast(RECAP_EXCHANGES).joinToString(
        separator = "\n",
        prefix = "Earlier in this conversation, for what follow-up questions refer to:\n",
    ) { "User: ${it.question.cut(RECAP_QUESTION)}\nYou: ${it.answer.cut(RECAP_ANSWER)}" }
}

private fun String.cut(length: Int): String =
    trim().replace(Regex("\\s+"), " ").let { if (it.length <= length) it else it.take(length).trimEnd() + "…" }

private const val RECAP_EXCHANGES = 3
private const val RECAP_QUESTION = 200
private const val RECAP_ANSWER = 500
