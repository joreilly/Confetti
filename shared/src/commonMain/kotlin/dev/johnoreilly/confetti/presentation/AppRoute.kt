package dev.johnoreilly.confetti.presentation

import kotlinx.serialization.Serializable

/**
 * A place in the app that has an address: what the web app shows after the `#` in the URL.
 *
 * The paths of a conference and a session are those of the links the apps already open
 * (`https://confetti-app.dev/conference/{conference}/session/{session}`).
 */
sealed interface AppRoute {

    data object Conferences : AppRoute

    data class Conference(val conference: String, val page: ConferencePage = ConferencePage.Home()) : AppRoute

    fun toPath(): String = when (this) {
        Conferences -> "/conferences"
        is Conference -> "/conference/${encodeSegment(conference)}" + when (page) {
            is ConferencePage.Home -> when (page.tab) {
                HomeTab.Sessions -> ""
                HomeTab.Speakers -> "/speakers"
                HomeTab.Bookmarks -> "/bookmarks"
                HomeTab.Account -> "/account"
            }
            is ConferencePage.Session -> "/session/${encodeSegment(page.id)}"
            is ConferencePage.Speaker -> "/speaker/${encodeSegment(page.id)}"
            ConferencePage.Settings -> "/settings"
            ConferencePage.Assistant -> "/assistant"
            ConferencePage.Venue -> "/venue"
            ConferencePage.Search -> "/search"
        }
    }

    companion object {
        /** The route [toPath] wrote as [path], or null when it isn't one. */
        fun fromPath(path: String): AppRoute? {
            val segments = path.trim('/').split('/').map { decodeSegment(it) ?: return null }
            if (segments == listOf("conferences")) return Conferences
            if (segments.size !in 2..4 || segments[0] != "conference" || segments.any { it.isEmpty() }) return null
            val id = segments.getOrNull(3)
            val page = when (segments.getOrNull(2)) {
                "session" -> ConferencePage.Session(id ?: return null)
                "speaker" -> ConferencePage.Speaker(id ?: return null)
                else -> {
                    if (id != null) return null
                    when (segments.getOrNull(2)) {
                        null -> ConferencePage.Home()
                        "speakers" -> ConferencePage.Home(HomeTab.Speakers)
                        "bookmarks" -> ConferencePage.Home(HomeTab.Bookmarks)
                        "account" -> ConferencePage.Home(HomeTab.Account)
                        "settings" -> ConferencePage.Settings
                        "assistant" -> ConferencePage.Assistant
                        "venue" -> ConferencePage.Venue
                        "search" -> ConferencePage.Search
                        else -> return null
                    }
                }
            }
            return Conference(segments[1], page)
        }
    }
}

/** A screen of one conference. */
@Serializable
sealed interface ConferencePage {
    @Serializable
    data class Home(val tab: HomeTab = HomeTab.Sessions) : ConferencePage

    @Serializable
    data class Session(val id: String) : ConferencePage

    @Serializable
    data class Speaker(val id: String) : ConferencePage

    @Serializable
    data object Settings : ConferencePage

    @Serializable
    data object Assistant : ConferencePage

    @Serializable
    data object Venue : ConferencePage

    @Serializable
    data object Search : ConferencePage
}

/** Percent-encodes all but the characters every URL part allows as they are. */
private fun encodeSegment(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val char = (byte.toInt() and 0xFF).toChar()
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-._~") {
            append(char)
        } else {
            append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }
}

private fun decodeSegment(value: String): String? {
    val bytes = ArrayList<Byte>()
    var index = 0
    while (index < value.length) {
        if (value[index] == '%') {
            if (index + 3 > value.length) return null
            bytes += (value.substring(index + 1, index + 3).toIntOrNull(16) ?: return null).toByte()
            index += 3
        } else {
            val next = value.indexOf('%', index).let { if (it == -1) value.length else it }
            bytes += value.substring(index, next).encodeToByteArray().asList()
            index = next
        }
    }
    return bytes.toByteArray().decodeToString()
}
