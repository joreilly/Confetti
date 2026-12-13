package dev.johnoreilly.confetti.tv

import android.os.SystemClock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/**
 * "Now" in a conference's own time zone, never the TV's: venue TVs often have the wrong zone set,
 * and session times are the conference's local wall-clock times.
 *
 * Debug builds can start the clock at a chosen conference-local time, for checking a display
 * outside conference hours: `adb shell am start -n dev.johnoreilly.confetti/dev.johnoreilly.confetti.tv.MainActivity --es now 2026-12-10T10:15`
 */
class TvClock(private val simulatedStart: LocalDateTime? = null) {
    private val startedAt = SystemClock.elapsedRealtime()

    fun now(timeZone: TimeZone): LocalDateTime {
        val start = simulatedStart ?: return Clock.System.now().toLocalDateTime(timeZone)
        val elapsed = (SystemClock.elapsedRealtime() - startedAt).milliseconds
        return (start.toInstant(timeZone) + elapsed).toLocalDateTime(timeZone)
    }
}
