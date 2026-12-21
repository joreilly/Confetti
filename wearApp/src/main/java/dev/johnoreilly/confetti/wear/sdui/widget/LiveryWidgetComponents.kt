package dev.johnoreilly.confetti.wear.sdui.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.johnoreilly.confetti.wear.widget.CountdownWidgetService
import dev.johnoreilly.confetti.wear.widget.NowNextLargeWidgetService
import dev.johnoreilly.confetti.wear.widget.NowNextSmallWidgetService
import dev.johnoreilly.confetti.wear.widget.VenueLargeWidgetService
import dev.johnoreilly.confetti.wear.widget.VenueSmallWidgetService

/**
 * Which widgets the watch's picker offers: Livery's (the next-session widget, and the conference
 * widgets drawn from the series' catalog) while Remote Config's `livery_enabled` is on, else the
 * app's own. Only next session defaults on among Livery services. This sets each service's enabled
 * state at launch so the picker offers each conference widget once. A widget already on the watch
 * from the set that's turned off is dropped by the host.
 */
object LiveryWidgetComponents {
    val livery = listOf(
        NextSessionSmallWidgetService::class.java,
        NextSessionLargeWidgetService::class.java,
        LiveryNowNextSmallWidgetService::class.java,
        LiveryNowNextLargeWidgetService::class.java,
        LiveryCountdownWidgetService::class.java,
        LiveryVenueSmallWidgetService::class.java,
        LiveryVenueLargeWidgetService::class.java,
    )

    val native = listOf(
        NowNextSmallWidgetService::class.java,
        NowNextLargeWidgetService::class.java,
        CountdownWidgetService::class.java,
        VenueSmallWidgetService::class.java,
        VenueLargeWidgetService::class.java,
    )

    /** Offers Livery's widgets if [liveryEnabled], else the app's own. Only writes what changes. */
    fun sync(context: Context, liveryEnabled: Boolean) {
        val pm = context.packageManager
        fun set(services: List<Class<*>>, enabled: Boolean) = services.forEach { service ->
            val component = ComponentName(context, service)
            val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (pm.getComponentEnabledSetting(component) != state) {
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
        set(livery, liveryEnabled)
        set(native, !liveryEnabled)
    }
}
