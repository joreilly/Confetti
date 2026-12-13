package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryWidgetComponents
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picker offers Livery's widgets or the app's own, never both, as the switch says. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LiveryWidgetComponentsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun enabled(service: Class<*>): Boolean {
        val pm = context.packageManager
        val component = ComponentName(context, service)
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> pm.getServiceInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS).enabled
        }
    }

    private fun assertOffered(livery: Boolean) {
        LiveryWidgetComponents.livery.forEach { assertEquals(it.simpleName, livery, enabled(it)) }
        LiveryWidgetComponents.native.forEach { assertEquals(it.simpleName, !livery, enabled(it)) }
    }

    /** As installed (the manifest): the app's own widgets, Livery's disabled. */
    @Test fun theManifestOffersTheAppsOwn() = assertOffered(livery = false)

    @Test fun liveryOnOffersLiverysAndBackAgain() {
        LiveryWidgetComponents.sync(context, liveryEnabled = true)
        assertOffered(livery = true)
        LiveryWidgetComponents.sync(context, liveryEnabled = false)
        assertOffered(livery = false)
    }
}
