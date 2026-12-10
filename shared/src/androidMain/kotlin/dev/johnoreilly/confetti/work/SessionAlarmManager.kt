package dev.johnoreilly.confetti.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri

/**
 * Manage Android alarms for sessions.
 * Schedule inexact alarms 15 minutes before talk.
 * Inexact alarms save battery. Meet Android 12+ policies.
 */
class SessionAlarmManager(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun scheduleAlarm(
        conferenceId: String,
        sessionId: String,
        sessionTitle: String,
        roomName: String,
        startsAtTime: String,
        triggerTimeMillis: Long
    ) {
        val intent = Intent(context, SessionAlarmReceiver::class.java).apply {
            data = alarmUri(conferenceId, sessionId)
            putExtra(SessionAlarmReceiver.EXTRA_CONFERENCE_ID, conferenceId)
            putExtra(SessionAlarmReceiver.EXTRA_SESSION_ID, sessionId)
            putExtra(SessionAlarmReceiver.EXTRA_SESSION_TITLE, sessionTitle)
            putExtra(SessionAlarmReceiver.EXTRA_ROOM_NAME, roomName)
            putExtra(SessionAlarmReceiver.EXTRA_STARTS_AT_TIME, startsAtTime)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            // Schedule 15 minutes early. Inexact alarm drift can be
            // +/- 5 minutes. Alert still triggers before session starts.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTimeMillis,
                pendingIntent
            )
            recordAlarm(conferenceId, sessionId)
            Log.d("SessionAlarmManager", "Scheduled alarm for $sessionId at $triggerTimeMillis")
        } catch (e: SecurityException) {
            Log.e("SessionAlarmManager", "Failed to schedule alarm due to security exception", e)
        }
    }

    fun cancelAlarm(conferenceId: String, sessionId: String) {
        val intent = Intent(context, SessionAlarmReceiver::class.java).apply {
            data = alarmUri(conferenceId, sessionId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Log.d("SessionAlarmManager", "Cancelled alarm for $sessionId")
        }
        removeRecordedAlarm(conferenceId, sessionId)
    }

    fun cancelAllAlarms() {
        val scheduled = prefs.getStringSet(KEY_SCHEDULED_ALARMS, emptySet()).orEmpty().toSet()
        for (entry in scheduled) {
            val parts = entry.split(ENTRY_SEPARATOR, limit = 2)
            if (parts.size == 2) {
                cancelAlarm(parts[0], parts[1])
            }
        }
        prefs.edit { remove(KEY_SCHEDULED_ALARMS) }
    }

    private fun recordAlarm(conferenceId: String, sessionId: String) {
        val current = prefs.getStringSet(KEY_SCHEDULED_ALARMS, emptySet()).orEmpty().toMutableSet()
        current.add("$conferenceId$ENTRY_SEPARATOR$sessionId")
        prefs.edit { putStringSet(KEY_SCHEDULED_ALARMS, current) }
    }

    private fun removeRecordedAlarm(conferenceId: String, sessionId: String) {
        val current = prefs.getStringSet(KEY_SCHEDULED_ALARMS, emptySet()).orEmpty().toMutableSet()
        if (current.remove("$conferenceId$ENTRY_SEPARATOR$sessionId")) {
            prefs.edit { putStringSet(KEY_SCHEDULED_ALARMS, current) }
        }
    }

    private fun alarmUri(conferenceId: String, sessionId: String): Uri =
        "confetti://alarm/${Uri.encode(conferenceId)}/${Uri.encode(sessionId)}".toUri()

    companion object {
        private const val PREFS_NAME = "session_alarms"
        private const val KEY_SCHEDULED_ALARMS = "scheduled_alarms"
        private const val ENTRY_SEPARATOR = "|"
    }
}
