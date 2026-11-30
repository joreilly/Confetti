package dev.johnoreilly.confetti.backend.import

import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import dev.johnoreilly.confetti.backend.datastore.DConfig
import dev.johnoreilly.confetti.backend.datastore.DRoom
import dev.johnoreilly.confetti.backend.datastore.DSession
import dev.johnoreilly.confetti.backend.datastore.DSpeaker
import dev.johnoreilly.confetti.backend.datastore.DVenue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.Normalizer

private const val BASE_URL = "https://devfest.gdglyon.com"
private const val SCHEDULE_URL = "$BASE_URL/schedule"

private val conferenceDay = LocalDate(2026, 12, 4)

/**
 * DevFest Lyon publishes its schedule on https://devfest.gdglyon.com/schedule.
 * The schedule grid is server-rendered in the page HTML (rooms, time slots, talk cards, service slots),
 * while the full talk descriptions shown in the popup on click are embedded as a JavaScript data
 * literal in one of the page's client chunks. We scrape both:
 * - the desktop grid (div.hidden.lg\:block) for the schedule structure
 * - the JS data chunk (the one containing `endTime:"` / `description:"`) for descriptions and
 *   speaker photos (media files are named after the speaker slug)
 */
object DevFestLyon2026 {

    suspend fun import(): Int {
        val data = fetchData()
        return Sessionize.writeData(
            sessionizeData = data,
            config = DConfig(
                id = ConferenceId.DevFestLyon2026.id,
                name = "DevFest Lyon 2026",
                timeZone = "Europe/Paris",
                days = listOf(conferenceDay),
                themeColor = "0xFF34A853"
            ),
            venue = DVenue(
                id = "main",
                name = "Palais de la Bourse",
                address = "Place de la Bourse, 69002 Lyon",
                description = mapOf(
                    "en" to "DevFest Lyon 2026 takes place on December 4, 2026 at the Palais de la Bourse in Lyon. Organized by GDG Lyon.",
                    "fr" to "Le DevFest Lyon 2026 a lieu le 4 décembre 2026 au Palais de la Bourse à Lyon. Organisé par le GDG Lyon.",
                ),
                latitude = 45.7606,
                longitude = 4.8360,
                imageUrl = "$BASE_URL/devfest-lyon.webp",
                floorPlanUrl = null
            )
        )
    }

    internal suspend fun fetchData(): Sessionize.SessionizeData {
        val html = getUrl(SCHEDULE_URL)
        val descriptions = fetchTalkDescriptions(html)
        val photos = fetchSpeakerPhotos(html)
        return parseSchedule(html, descriptions, photos)
    }

    /**
     * Finds the client chunk embedding the schedule data (talk descriptions) and extracts
     * a map of talk title -> description.
     */
    private suspend fun fetchTalkDescriptions(scheduleHtml: String): Map<String, String> {
        val chunk = fetchScheduleDataChunk(scheduleHtml) ?: return emptyMap()
        val descriptions = mutableMapOf<String, String>()
        var index = 0
        while (true) {
            val start = chunk.indexOf("{time:", index)
            if (start < 0) break
            index = start + 1
            try {
                val value = JsLiteralParser(chunk, start).parseValue()
                if (value is Map<*, *> && value["title"] is String && value["description"] is String) {
                    descriptions[normalizeTitle(value["title"] as String)] =
                        value["description"] as String
                }
            } catch (_: Exception) {
                // not a talk object literal, skip
            }
        }
        return descriptions
    }

    /**
     * Speaker avatar files are named after the speaker slug, e.g. /_next/static/media/camille-roux.<hash>.webp
     */
    private suspend fun fetchSpeakerPhotos(scheduleHtml: String): Map<String, String> {
        val chunk = fetchScheduleDataChunk(scheduleHtml) ?: return emptyMap()
        val photos = mutableMapOf<String, String>()
        val regex = Regex("/_next/static/media/([a-zA-Z0-9-]+)\\.[a-zA-Z0-9._-]+\\.(?:webp|jpe?g|png)")
        for (match in regex.findAll(chunk)) {
            val slug = match.groupValues[1]
            photos.putIfAbsent(slug, BASE_URL + match.value)
        }
        return photos
    }

    private suspend fun fetchScheduleDataChunk(scheduleHtml: String): String? {
        val scriptSrcs = Regex("src=\"(/_next/static/chunks/[^\"]+\\.js)\"")
            .findAll(scheduleHtml)
            .map { it.groupValues[1] }
            .distinct()
        for (src in scriptSrcs) {
            val chunk = getUrl(BASE_URL + src)
            if (chunk.contains("endTime:\"") && chunk.contains("description:\"")) {
                return chunk
            }
        }
        return null
    }

    internal fun parseSchedule(
        html: String,
        descriptions: Map<String, String> = emptyMap(),
        photos: Map<String, String> = emptyMap()
    ): Sessionize.SessionizeData {
        val doc = Jsoup.parse(html)

        val desktop = doc.selectFirst("div.hidden.lg\\:block")
            ?: error("Cannot find the desktop schedule in $SCHEDULE_URL")

        val rooms = desktop.select("div.grid.mb-4 h2").map { it.text().trim() }
        require(rooms.size == 3) { "Expected 3 rooms, got $rooms" }

        val speakerSessions = mutableMapOf<String, MutableList<String>>()
        val sessions = mutableListOf<DSession>()

        // time range of the quickies announced in the lunch slot subtitle, e.g. "(13h30 - 13h50)"
        var quickiesTimeRange: Pair<LocalTime, LocalTime>? = null

        val rowsContainer = desktop.selectFirst("div.space-y-4")
            ?: error("Cannot find the schedule rows in $SCHEDULE_URL")

        val rows: List<Element> = rowsContainer.children().toList()
        forRow@ for (row in rows) {
            val children: List<Element> = row.children().toList()
            val first: Element = children.first()

            val times = first.select("span").map { it.text().trim() }
            require(times.size == 2) { "Cannot parse time slot in row: ${row.outerHtml().take(200)}" }
            val startText = times[0]
            val endText = times[1]
            val cells: List<Element> = children.drop(1)

            val start = conferenceDay.atTime(startText.toLocalTime())
            val end = conferenceDay.atTime(endText.toLocalTime())

            if (cells.size == 1) {
                // full-width slot spanning all rooms
                val cell = cells[0]
                val title = cell.selectFirst("h3")?.text()?.trim().orEmpty()
                val subtitle = cell.select("p").text()
                val timeRange = Regex("(\\d{1,2}h\\d{2})\\s*-\\s*(\\d{1,2}h\\d{2})").find(subtitle)
                if (timeRange != null) {
                    quickiesTimeRange = timeRange.groupValues[1].toLocalTime() to timeRange.groupValues[2].toLocalTime()
                }
                sessions.add(
                    DSession(
                        id = sessionId(title, startText),
                        type = serviceType(title),
                        title = title,
                        description = subtitle.ifBlank { null },
                        shortDescription = null,
                        language = "fr-FR",
                        start = start,
                        end = end,
                        complexity = null,
                        feedbackId = null,
                        tags = emptyList(),
                        rooms = rooms,
                        speakers = emptyList(),
                        links = emptyList()
                    )
                )
                // the lunch slot embeds the quickies as a nested row of talk cards
                val quickiesRow = cell.selectFirst("div.grid.grid-cols-1") ?: continue@forRow
                val range = quickiesTimeRange ?: continue@forRow
                val quickiesStart = conferenceDay.atTime(range.first)
                val quickiesEnd = conferenceDay.atTime(range.second)
                val quickiesStartText = range.first.toScheduleString()
                quickiesRow.children().forEachIndexed { index, quickieCell ->
                    addTalk(
                        cell = quickieCell,
                        room = rooms[index],
                        start = quickiesStart,
                        end = quickiesEnd,
                        startText = quickiesStartText,
                        descriptions = descriptions,
                        sessions = sessions,
                        speakerSessions = speakerSessions
                    )
                }
            } else {
                require(cells.size == rooms.size) {
                    "Expected ${rooms.size} cells, got ${cells.size} in row $startText"
                }
                cells.forEachIndexed { index, cell ->
                    addTalk(
                        cell = cell,
                        room = rooms[index],
                        start = start,
                        end = end,
                        startText = startText,
                        descriptions = descriptions,
                        sessions = sessions,
                        speakerSessions = speakerSessions
                    )
                }
            }
        }

        val speakers = speakerSessions.map { (name, sessionIds) ->
            DSpeaker(
                id = slugify(name),
                name = name,
                bio = null,
                tagline = null,
                company = null,
                companyLogoUrl = null,
                city = null,
                links = emptyList(),
                photoUrl = photos[slugify(name)],
                sessions = sessionIds
            )
        }

        return Sessionize.SessionizeData(
            rooms = rooms.map { DRoom(id = it, name = it) },
            sessions = sessions.sortedBy { it.start },
            speakers = speakers
        )
    }

    private fun addTalk(
        cell: Element,
        room: String,
        start: LocalDateTime,
        end: LocalDateTime,
        startText: String,
        descriptions: Map<String, String>,
        sessions: MutableList<DSession>,
        speakerSessions: MutableMap<String, MutableList<String>>
    ) {
        val title = cell.selectFirst("h3")?.text()?.trim() ?: return
        val category = cell.selectFirst("div.inline-flex.rounded-full")?.text()?.trim()
            ?: cell.selectFirst("span.bg-navy")?.text()?.trim()
        val speakers = cell.select("div.space-y-3.mt-4 span.text-gray-900")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val id = sessionId(title, startText)
        speakers.forEach { speakerSessions.getOrPut(it) { mutableListOf() }.add(id) }
        sessions.add(
            DSession(
                id = id,
                type = "talk",
                title = title,
                description = descriptions[normalizeTitle(title)],
                shortDescription = null,
                language = null,
                start = start,
                end = end,
                complexity = null,
                feedbackId = null,
                tags = listOfNotNull(category),
                rooms = listOf(room),
                speakers = speakers.map { slugify(it) },
                links = emptyList()
            )
        )
    }

    private fun serviceType(title: String): String {
        val lower = title.lowercase()
        return when {
            "porte" in lower || lower == "ouverture" -> "opening"
            "pause" in lower -> "break"
            "déjeuner" in lower || "lunch" in lower -> "lunch"
            "clôture" in lower || "closing" in lower -> "keynote"
            "meet" in lower || "greet" in lower || "party" in lower || "soirée" in lower -> "party"
            else -> "service"
        }
    }

    private fun sessionId(title: String, startText: String): String {
        return "${slugify(title)}-$startText".take(64)
    }

    private fun slugify(text: String): String {
        return Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
    }

    /**
     * Titles contain typographic spaces (narrow no-break space U+202F, no-break space U+00A0)
     * that may differ between the HTML and the JS data; normalize them for matching.
     */
    private fun normalizeTitle(title: String): String {
        return title.replace('\u202f', ' ').replace('\u00a0', ' ').trim()
    }

    private fun String.toLocalTime(): LocalTime {
        val match = Regex("(\\d{1,2})h(\\d{2})").matchEntire(trim())
            ?: error("Cannot parse time: $this")
        return LocalTime(match.groupValues[1].toInt(), match.groupValues[2].toInt())
    }

    private fun LocalTime.toScheduleString(): String {
        return "${hour}h${minute.toString().padStart(2, '0')}"
    }
}

/**
 * Minimal parser for the JavaScript object/array literals embedded in the site's client chunks.
 * Handles strings (with \", \', \\, \n, \t, \r, \uXXXX escapes), numbers, booleans, null, arrays,
 * objects with unquoted or quoted keys, and treats any other expression (member access, calls)
 * as a raw string token.
 */
private class JsLiteralParser(private val s: String, private var i: Int) {
    fun parseValue(): Any? {
        skipWs()
        return when (s[i]) {
            '"' -> parseString('"')
            '\'' -> parseString('\'')
            '[' -> parseArray()
            '{' -> parseObject()
            else -> parseScalar()
        }
    }

    private fun skipWs() {
        while (i < s.length && s[i] in " \t\n\r") i++
    }

    private fun parseString(quote: Char): String {
        i++ // opening quote
        val out = StringBuilder()
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' -> {
                    when (val n = s[i + 1]) {
                        'n' -> out.append('\n')
                        't' -> out.append('\t')
                        'r' -> out.append('\r')
                        'u' -> {
                            out.append(s.substring(i + 2, i + 6).toInt(16).toChar())
                            i += 4
                        }
                        else -> out.append(n)
                    }
                    i += 2
                }
                c == quote -> {
                    i++
                    return out.toString()
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        error("Unterminated string")
    }

    private fun parseArray(): List<Any?> {
        i++ // [
        val result = mutableListOf<Any?>()
        skipWs()
        if (s[i] == ']') {
            i++
            return result
        }
        while (true) {
            result.add(parseValue())
            skipWs()
            when (s[i]) {
                ',' -> { i++; skipWs() }
                ']' -> {
                    i++
                    return result
                }
                else -> error("Bad array at $i: ${s.substring(i, i + 40)}")
            }
        }
    }

    private fun parseObject(): Map<String, Any?> {
        i++ // {
        val result = mutableMapOf<String, Any?>()
        skipWs()
        if (s[i] == '}') {
            i++
            return result
        }
        while (true) {
            skipWs()
            val key = when (s[i]) {
                '"' -> parseString('"')
                '\'' -> parseString('\'')
                else -> {
                    val m = Regex("[A-Za-z_\$][\\w\$]*").matchAt(s, i) ?: error("Bad object key at $i")
                    i = m.range.last + 1
                    m.value
                }
            }
            skipWs()
            require(s[i] == ':') { "Expected ':' at $i: ${s.substring(i, i + 40)}" }
            i++
            result[key] = parseValue()
            skipWs()
            when (s[i]) {
                ',' -> { i++; skipWs() }
                '}' -> {
                    i++
                    return result
                }
                else -> error("Bad object at $i: ${s.substring(i, i + 40)}")
            }
        }
    }

    private fun parseScalar(): Any? {
        val rest = s.substring(i)
        Regex("-?\\d+(?:\\.\\d+)?").matchAt(rest, 0)?.let {
            val tok = it.value
            i += tok.length
            return if ('.' in tok) tok.toDouble() else tok.toInt()
        }
        when {
            rest.startsWith("true") -> { i += 4; return true }
            rest.startsWith("false") -> { i += 5; return false }
            rest.startsWith("null") -> { i += 4; return null }
        }
        // raw expression: member access / call chain, e.g. a.src, R["Name"], e.i(58683).default
        val m = Regex("[A-Za-z_\$][\\w\$]*(?:\\.[A-Za-z_\$][\\w\$]*|\\[(?:[^\\[\\]\"']|\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^'\\\\]|\\\\.)*')*\\]|\\([^()]*\\))*")
            .matchAt(rest, 0) ?: error("Cannot parse value at $i: ${rest.take(40)}")
        i += m.value.length
        return m.value
    }
}
