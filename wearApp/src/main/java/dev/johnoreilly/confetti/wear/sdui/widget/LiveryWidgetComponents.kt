package dev.johnoreilly.confetti.wear.sdui.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** Clear overrides left by the old Remote Config switch even if the app is never opened. */
class LiveryWidgetComponents : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pm = context.packageManager
        for (service in services) {
            val component = ComponentName(context, service)
            if (pm.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
                pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
            }
        }
    }

    companion object {
        val services = listOf(
            NextSessionSmallWidgetService::class.java,
            NextSessionLargeWidgetService::class.java,
            LiveryNowNextSmallWidgetService::class.java,
            LiveryNowNextLargeWidgetService::class.java,
            LiveryCountdownWidgetService::class.java,
            LiveryVenueSmallWidgetService::class.java,
            LiveryVenueLargeWidgetService::class.java,
        )
    }
}
