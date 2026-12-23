package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event

/**
 * What to show as cards under an answer: only IDs, so whatever chooses them, the app fills the cards
 * with its own data.
 */
internal data class CardChoice(
    val sessionIds: List<String> = emptyList(),
    val speakerIds: List<String> = emptyList(),
)

/**
 * The sessions and speakers to show as cards under [answer], of those the assistant's tools found
 * while answering. Chosen here rather than by the model, which only has to answer in words: a card
 * is then always the app's own data, whatever a small on-device model says about it.
 *
 * Those the answer names, in the order they were found. A search finds more than the answer uses,
 * so the rest are left out; but an answer that names none is still about the last lookup when that
 * found exactly one thing ("Tell me more about…").
 */
internal fun chooseCards(results: List<Event.ToolResult>, answer: String): CardChoice {
    val said = answer.words()
    val sessions = results.flatMap { it.sessions }.distinctBy { it.id }.filter { said.namesWords(it.title) }
    val speakers = results.flatMap { it.speakers }.distinctBy { it.id }.filter { said.namesWords(it.name) }
    if (sessions.isNotEmpty() || speakers.isNotEmpty()) return cardChoice(sessions, speakers)
    val last = results.lastOrNull()?.takeIf { it.sessions.size + it.speakers.size == 1 } ?: return CardChoice()
    return cardChoice(last.sessions, last.speakers)
}

private fun cardChoice(sessions: List<Event.Session>, speakers: List<Event.Speaker>) =
    CardChoice(sessions.map { it.id }, speakers.map { it.id })

/**
 * Whether [answer] only lists what [choice] shows as cards, so that they can stand in for it: each
 * has a line that starts with its name, and the tools only looked things up. An answer that compares,
 * explains, confirms a change or lists something else (who gives the talks, say) has more to tell.
 */
internal fun isOnlyAList(results: List<Event.ToolResult>, answer: String, choice: CardChoice): Boolean {
    if (choice.sessionIds.size + choice.speakerIds.size < 2 || results.any { !it.isListing }) return false
    val names = results.flatMap { it.sessions }.filter { it.id in choice.sessionIds }.map { it.title } +
        results.flatMap { it.speakers }.filter { it.id in choice.speakerIds }.map { it.name }
    val lines = answer.lines().map { it.fromFirstLetter().words() }
    return names.all { name ->
        val start = name.fromFirstLetter().words()
        start.isNotBlank() && lines.any { it.startsWith(start) }
    }
}

/** Whether the answer to come could be one that [isOnlyAList], from what the tools have found so far. */
internal fun mayBeOnlyAList(results: List<Event.ToolResult>): Boolean =
    results.all { it.isListing } && results.sumOf { it.sessions.size + it.speakers.size } >= 2

/** Without a list's bullet or number, or a time. */
private fun String.fromFirstLetter(): String = dropWhile { !it.isLetter() }

/** Only the words, spaced out: the model changes a title's quotes, dashes, case and Markdown. */
private fun String.words(): String =
    lowercase().split(NOT_WORDS).filter { it.isNotEmpty() }.joinToString(" ", prefix = " ", postfix = " ")

private fun String.namesWords(name: String): Boolean = name.words().let { it.isNotBlank() && it in this }

/** Whether this text has [name]'s words in it, together and in order. */
internal fun String.names(name: String): Boolean = words().namesWords(name)

private val NOT_WORDS = Regex("[^\\p{L}\\p{N}]+")
