package dev.johnoreilly.confetti.tv

import android.content.Context
import androidx.core.content.edit

/** What this TV shows, chosen once with the remote and kept across restarts. */
data class KioskConfig(
    val conferenceId: String,
    val conferenceName: String,
    /** A single room's display, or null for the hallway display covering every room. */
    val room: String?,
)

class KioskSettings(context: Context) {
    private val prefs = context.getSharedPreferences("tv_kiosk", Context.MODE_PRIVATE)

    fun load(): KioskConfig? {
        val id = prefs.getString(KEY_CONFERENCE, null) ?: return null
        val name = prefs.getString(KEY_NAME, null) ?: id
        return KioskConfig(id, name, prefs.getString(KEY_ROOM, null))
    }

    fun save(config: KioskConfig) {
        prefs.edit {
            putString(KEY_CONFERENCE, config.conferenceId)
            putString(KEY_NAME, config.conferenceName)
            putString(KEY_ROOM, config.room)
        }
    }

    fun clear() {
        prefs.edit { clear() }
    }

    private companion object {
        const val KEY_CONFERENCE = "conference"
        const val KEY_NAME = "conferenceName"
        const val KEY_ROOM = "room"
    }
}
