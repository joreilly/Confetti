package dev.johnoreilly.confetti.wear.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * The Now/Next widget's back and forward taps: each moves that widget instance one time slot from
 * where it was, and redraws it. The offset is relative to the slot running now, so it follows the
 * agenda as the day moves on, and it lapses after [STALE] without a tap: a glance at the wrist an
 * hour later shows "Now" again, not wherever the user last left it.
 */
class SlotStepReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        val instance = intent.getIntExtra(EXTRA_INSTANCE, -1)
        val step = intent.getIntExtra(EXTRA_STEP, 0)
        if (instance < 0) return
        val offsets = SlotOffsets(context)
        when {
            step == 0 -> offsets.reset(instance)
            else -> offsets.set(instance, offsets.get(instance) + step)
        }
        // Null when called directly rather than for a broadcast (a test).
        val pending: PendingResult? = goAsync()
        scope.launch {
            try {
                // The app's updater: in the sduiDebug build, its Livery Now/Next widgets step too.
                runCatching { get<SurfaceUpdater>() }.getOrNull()?.updateNowNext(context)
                    ?: NowNextWidget.updateAll(context)
            } catch (e: Exception) {
                Log.w("SlotStepReceiver", "Couldn't redraw the Now/Next widgets", e)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private const val ACTION = "dev.johnoreilly.confetti.wear.widget.STEP_SLOT"
        private const val EXTRA_INSTANCE = "instance"
        private const val EXTRA_STEP = "step"
        val STALE = 15.minutes

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** A tap that moves widget [instance] by [step] slots (0 returns it to now). */
        fun intent(context: Context, instance: Int, step: Int): PendingIntent = PendingIntent.getBroadcast(
            context,
            // One request code per (instance, step), so the extras of each survive.
            instance * 4 + (step + 1),
            Intent(ACTION).setClass(context, SlotStepReceiver::class.java)
                .putExtra(EXTRA_INSTANCE, instance)
                .putExtra(EXTRA_STEP, step),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Each Now/Next widget instance's offset from the current slot, and when it was last moved. */
class SlotOffsets(context: Context, private val clock: Clock = Clock.System) {
    private val prefs = context.getSharedPreferences("now_next_widget", Context.MODE_PRIVATE)

    fun get(instance: Int): Int {
        val movedAt = prefs.getLong("moved_$instance", 0L)
        if (clock.now().toEpochMilliseconds() - movedAt > SlotStepReceiver.STALE.inWholeMilliseconds) return 0
        return prefs.getInt("offset_$instance", 0)
    }

    fun set(instance: Int, offset: Int) = prefs.edit {
        putInt("offset_$instance", offset)
        putLong("moved_$instance", clock.now().toEpochMilliseconds())
    }

    fun reset(instance: Int) = prefs.edit {
        remove("offset_$instance")
        remove("moved_$instance")
    }
}
