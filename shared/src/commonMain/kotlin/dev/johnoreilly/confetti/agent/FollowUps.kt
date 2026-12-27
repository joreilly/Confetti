package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event

/**
 * Questions worth asking next, built from what the assistant's tools found while answering the
 * last of [questions]. Built here rather than asked of the model, which would mean a second
 * generation after every answer and, from a small on-device model, suggestions the tools can't
 * answer.
 *
 * Nothing the user has already asked is suggested, nor a search for a name or topic that the last
 * question was itself about.
 */
internal fun followUpPrompts(results: List<Event.ToolResult>, questions: List<String>): List<String> {
    val asked = questions.lastOrNull().orEmpty()
    // The latest lookup that found something: the model often searches and then opens one of the
    // results, or tries other keywords after a search that found nothing.
    val found = results.lastOrNull { it.sessions.isNotEmpty() || it.speakers.isNotEmpty() }
    val prompts = when {
        found == null -> ANY_CONFERENCE
        found.speakers.isNotEmpty() -> speakerFollowUps(found.speakers, asked)
        found.sessions.size == 1 -> sessionFollowUps(found.sessions.single(), asked)
        else -> sessionListFollowUps(found.sessions, asked)
    }
    return prompts
        .filterNot { prompt -> questions.any { it.trim().equals(prompt, ignoreCase = true) } }
        .distinct()
        .take(MAX_FOLLOW_UPS)
}

private fun sessionListFollowUps(sessions: List<Event.Session>, asked: String) = buildList {
    add(moreAbout(sessions.first().title))
    sessions.first().speakers.firstOrNull { !asked.mentions(it) }?.let { add(sessionsBy(it)) }
    // The topic most of them share says more about the search than the first one's own tags.
    sessions.flatMap { it.tags }.topicsNotIn(asked).mostCommon()?.let { add(sessionsAbout(it)) }
    add(moreAbout(sessions[1].title))
}

private fun sessionFollowUps(session: Event.Session, asked: String) = buildList {
    // Not when the question named it: that is most likely the question this answered.
    if (!asked.mentions(session.title)) add(moreAbout(session.title))
    session.speakers.filter { !asked.mentions(it) }.take(2).forEach { add(whoIs(it)) }
    session.tags.topicsNotIn(asked).firstOrNull()?.let { add(sessionsAbout(it)) }
    session.speakers.firstOrNull()?.let { add(sessionsBy(it)) }
}

private fun speakerFollowUps(speakers: List<Event.Speaker>, asked: String) = buildList {
    val first = speakers.first()
    if (!asked.mentions(first.name)) add(whoIs(first.name))
    // A search result carries the titles; a profile doesn't, so ask for them.
    first.sessions.firstOrNull()?.let { add(moreAbout(it)) } ?: add(sessionsBy(first.name))
    speakers.getOrNull(1)?.let { add(whoIs(it.name)) }
    add(sessionsBy(first.name))
}

private fun String.mentions(name: String): Boolean = contains(name, ignoreCase = true)

/**
 * The tags that name a topic. Conferences also tag sessions with their level, format and language,
 * and some start a tag with an emoji.
 */
private fun List<String>.topicsNotIn(asked: String): List<String> =
    map { tag -> tag.dropWhile { !it.isLetterOrDigit() } }.filter { tag ->
        val words = tag.lowercase().split(' ', '-')
        tag.isNotBlank() && tag.lowercase() !in NOT_TOPICS && words.none { it in FORMAT_WORDS } &&
            !asked.mentions(tag)
    }

private fun List<String>.mostCommon(): String? = groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

// Each names what it's about in full: the model looks it up by those words.
private fun moreAbout(title: String) = "Tell me more about \"$title\""
private fun whoIs(speaker: String) = "Who is $speaker?"
private fun sessionsBy(speaker: String) = "Which sessions is $speaker giving?"
private fun sessionsAbout(topic: String) = "Which sessions are about $topic?"

/** When nothing was found: questions any conference can answer. */
private val ANY_CONFERENCE = listOf("What's on the first day?", "Who is speaking about AI?")

private val NOT_TOPICS = setOf(
    "introductory and overview", "introductory", "introduction", "beginner", "intermediate", "advanced", "expert",
    "all levels", "english", "french", "german", "spanish", "italian", "droidcon",
)

private val FORMAT_WORDS =
    setOf("session", "talk", "talks", "keynote", "workshop", "panel", "unconference", "hours", "other")

private const val MAX_FOLLOW_UPS = 3
