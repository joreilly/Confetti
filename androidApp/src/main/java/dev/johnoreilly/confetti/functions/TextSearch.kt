package dev.johnoreilly.confetti.functions

/**
 * Keyword ranking for the search AppFunctions. Small on-device models (Gemini Nano, through the
 * ML Kit agent) can't take a whole conference's sessions in one tool response, so the functions
 * rank by the words of the query and return only the best few.
 *
 * Each query word that appears at the start of a word in a field scores that field's weight; an
 * item that matches no word scores nothing and is dropped. Ties keep the input order (sessions come
 * in time order), so the earliest of equally good matches comes first.
 */
internal fun <T> List<T>.rankByQuery(query: String, fields: (T) -> List<WeightedText>): List<T> {
    val terms = queryTerms(query)
    if (terms.isEmpty()) return this
    val patterns = terms.map { Regex("\\b${Regex.escape(it)}", RegexOption.IGNORE_CASE) }
    return mapIndexedNotNull { index, item ->
        val score = fields(item).sumOf { (text, weight) ->
            if (text.isNullOrEmpty()) 0 else patterns.count { it.containsMatchIn(text) } * weight
        }
        if (score > 0) Triple(item, score, index) else null
    }
        .sortedWith(compareByDescending<Triple<T, Int, Int>> { it.second }.thenBy { it.third })
        .map { it.first }
}

internal data class WeightedText(val text: String?, val weight: Int)

internal infix fun String?.weighted(weight: Int) = WeightedText(this, weight)

/** The query's words, lower-cased, without filler words that would match almost everything. */
internal fun queryTerms(query: String): List<String> =
    query.lowercase()
        .split(Regex("[^\\p{L}\\p{N}+#]+"))
        .filter { it.isNotEmpty() && it !in STOP_WORDS }
        .distinct()

private val STOP_WORDS = setOf(
    "a", "an", "and", "any", "about", "are", "at", "by", "for", "from", "in", "is", "of", "on",
    "or", "the", "to", "with", "what", "which", "who", "talk", "talks", "session", "sessions",
    "speaker", "speakers", "me", "i", "show", "find", "there",
)
