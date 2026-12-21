package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetProviderInfo
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryWidgetComponents
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionLargeWidgetService
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionSmallWidgetService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun nextSessionsAreDiscoverableBeforeFirstLaunch() {
        val services = mapOf(
            NextSessionSmallWidgetService::class.java to ContainerInfo.CONTAINER_TYPE_SMALL,
            NextSessionLargeWidgetService::class.java to ContainerInfo.CONTAINER_TYPE_LARGE,
        )
        LiveryWidgetComponents.native.forEach { assertTrue(enabled(it)) }
        LiveryWidgetComponents.livery.forEach { assertEquals(it in services, enabled(it)) }
        val pm = context.packageManager
        for (action in listOf("androidx.glance.wear.action.BIND_WIDGET_PROVIDER", "androidx.wear.tiles.action.BIND_TILE_PROVIDER")) {
            val intent = Intent(action).setPackage(context.packageName)
            val providers = pm.queryIntentServices(intent, PackageManager.GET_META_DATA).map { it.serviceInfo }
            for ((service, type) in services) {
                val info = providers.single { it.name == service.name }
                assertTrue(info.metaData.getInt("androidx.wear.tiles.PREVIEW") != 0)
                val widget = WearWidgetProviderInfo.parseFromService(context, ComponentName(context, service))
                assertEquals(type, widget.containers.single().type)
                assertTrue(widget.containers.single().previewImage != 0)
            }
        }
    }

    @Test fun liveryOnOffersLiverysAndBackAgain() {
        LiveryWidgetComponents.sync(context, liveryEnabled = true)
        assertOffered(livery = true)
        LiveryWidgetComponents.sync(context, liveryEnabled = false)
        assertOffered(livery = false)
    }
}
