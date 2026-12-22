package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetProviderInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import dev.johnoreilly.confetti.wear.sdui.widget.canvasFrame
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryWidgetComponents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LiveryWidgetComponentsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun allSevenWidgetsAreDiscoverableBeforeFirstLaunch() {
        val services = LiveryWidgetComponents.services
        assertEquals(7, services.size)
        val pm = context.packageManager
        for (action in listOf("androidx.glance.wear.action.BIND_WIDGET_PROVIDER", "androidx.wear.tiles.action.BIND_TILE_PROVIDER")) {
            val intent = Intent(action).setPackage(context.packageName)
            val providers = pm.queryIntentServices(intent, PackageManager.GET_META_DATA).map { it.serviceInfo }
            assertEquals(services.map { it.name }.sorted(), providers.map { it.name }.sorted())
            for (service in services) {
                val info = providers.single { it.name == service.name }
                assertTrue(info.exported)
                assertEquals("com.google.android.wearable.permission.BIND_TILE_PROVIDER", info.permission)
                assertTrue(info.metaData.getInt("androidx.wear.tiles.PREVIEW") != 0)
                val widget = WearWidgetProviderInfo.parseFromService(context, ComponentName(context, service))
                val type = if ("Large" in service.simpleName) ContainerInfo.CONTAINER_TYPE_LARGE else ContainerInfo.CONTAINER_TYPE_SMALL
                assertEquals(type, widget.containers.single().type)
                assertTrue(widget.containers.single().previewImage != 0)
            }
        }
    }

    @Test fun onlyTileCompatAddsTheOuterInsetsToTheCanvas() {
        fun frame(type: Int) = WearWidgetParams(WidgetInstanceId("test", 7), type, 165.6f, 114.2f, 8f, 8f, 26f)
        val tile = frame(ContainerInfo.CONTAINER_TYPE_TILE_COMPAT).canvasFrame()
        assertEquals(181.6f, tile.widthDp, 0.001f)
        assertEquals(130.2f, tile.heightDp, 0.001f)
        for (type in listOf(ContainerInfo.CONTAINER_TYPE_SMALL, ContainerInfo.CONTAINER_TYPE_LARGE)) {
            val widget = frame(type)
            assertEquals(widget, widget.canvasFrame())
        }
    }

    @Test fun upgradingClearsTheOldRemoteConfigOverrides() {
        val pm = context.packageManager
        val components = LiveryWidgetComponents.services.map { ComponentName(context, it) }
        for (component in components) {
            pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        LiveryWidgetComponents().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        for (component in components) {
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, pm.getComponentEnabledSetting(component))
        }
        allSevenWidgetsAreDiscoverableBeforeFirstLaunch()
    }
}
