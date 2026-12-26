package dev.johnoreilly.confetti.agent

import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event

/** A conference as [PromptConferenceAssistant] searches it. */
class ConferenceProgramme(
    val name: String,
    /** The conference's days in order, as ISO-8601 dates. */
    val days: List<String>,
    /** In time order. */
    val talks: List<Talk>,
    val people: List<Person>,
) {
    class Talk(
        val id: String,
        val title: String,
        val description: String?,
        /** The day it is on, one of [days]. */
        val day: String,
        /** Its day and time, already formatted. */
        val time: String,
        val room: String?,
        val speakers: List<String>,
        val tags: List<String>,
    )

    class Person(
        val id: String,
        val name: String,
        val role: String?,
        val bio: String?,
        val talks: List<String>,
    )
}

/** What to look for. [day] is one of the programme's days, or null for all of them. */
internal data class Lookup(val keywords: String, val day: String? = null, val people: Boolean = false)

/** What a [Lookup] found: [total] counts everything that matched, the lists only the best few. */
internal class Found(
    val talks: List<ConferenceProgramme.Talk> = emptyList(),
    val people: List<ConferenceProgramme.Person> = emptyList(),
    val total: Int = talks.size + people.size,
) {
    /** The rest of the app's view of it, which decides the cards and the follow-up questions. */
    fun toResult() = Event.ToolResult(
        sessions = talks.map { Event.Session(it.id, it.title, it.speakers, it.tags, it.time) },
        speakers = people.map { Event.Speaker(it.id, it.name, it.talks) },
    )
}

/**
 * What [question] names outright, by a session's whole title or a speaker's whole name: there is
 * nothing to search for, so a small model isn't asked to. Null when it names none.
 */
internal fun ConferenceProgramme.named(question: String): Found? {
    talks.filter { it.title.wordCount() > 1 && question.names(it.title) }
        .maxByOrNull { it.title.length }
        ?.let { return Found(talks = listOf(it)) }
    val people = people.filter { it.name.wordCount() > 1 && question.names(it.name) }
    if (people.isEmpty()) return null
    val names = people.map { it.name }.toSet()
    return Found(
        talks = talks.filter { talk -> talk.speakers.any { it in names } }.take(MAX_FOUND),
        people = people.take(MAX_FOUND),
    )
}

/** The best [limit] of what [lookup] matches, after the first [offset]. */
internal fun ConferenceProgramme.search(lookup: Lookup, limit: Int = MAX_FOUND, offset: Int = 0): Found {
    // A name only finds that person, below, and not everyone who shares a session with them.
    val byName = !lookup.people || lookup.day != null
    val ranked = talks.filter { lookup.day == null || it.day == lookup.day }.rankByQuery(lookup.keywords) {
        listOf(
            it.title weighted 3,
            it.tags.joinToString(" ") weighted 3,
            it.speakers.takeIf { byName }?.joinToString(" ") weighted 3,
            it.description weighted 1,
        )
    }
    if (!lookup.people) return Found(ranked.drop(offset).take(limit), total = ranked.size)
    // Who speaks about something is best told by the talks on it; a company or job only by the people.
    val speaking = ranked.flatMap { it.speakers }.distinct().mapNotNull { name -> people.find { it.name == name } }
    val matching = people.rankByQuery(lookup.keywords) {
        listOf(it.name weighted 3, it.role weighted 2, it.bio weighted 1)
    }
    val found = if (lookup.day == null) (speaking.take(limit / 2) + matching + speaking).distinct() else speaking
    return Found(people = found.drop(offset).take(limit), total = found.size)
}

private fun String.wordCount() = trim().split(' ').size

/** As many as a small model's context takes, with what it needs to tell them apart. */
private const val MAX_FOUND = 6
