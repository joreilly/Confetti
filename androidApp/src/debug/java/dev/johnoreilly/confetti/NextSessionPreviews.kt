package dev.johnoreilly.confetti

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.widgetPlan
import dev.johnoreilly.confetti.livery.widgetPreviewSession
import dev.johnoreilly.confetti.livery.widgetPreviewStyling
import dev.johnoreilly.confetti.sdui.launcherCapabilities
import ee.schimke.composeai.rcwidget.launcher.RcAdaptiveRemoteDocumentPlayer
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.InstantiateResult
import ee.schimke.livery.instantiate.TemplateInstantiator
import kotlinx.coroutines.runBlocking

@Preview(name = "Next session", widthDp = 250, heightDp = 120)
@Composable
fun NextSessionLauncherPreview() = LauncherPreview("preview")

@Preview(name = "Next session · droidcon", widthDp = 250, heightDp = 120)
@Composable
fun DroidconLauncherPreview() = LauncherPreview("droidconlondon2025")

@Preview(name = "Next session · KotlinConf", widthDp = 250, heightDp = 120)
@Composable
fun KotlinConfLauncherPreview() = LauncherPreview("kotlinconf2026")

@Composable
private fun LauncherPreview(conference: String) {
    val context = LocalContext.current
    val next = remember(conference) { widgetPreviewSession(conference) }
    val document = remember(context, next) {
        // Resolve synchronously for the first preview frame. Session templates use no images.
        runBlocking {
            val result = next.widgetPlan(
                widgetPreviewStyling(context), launcherCapabilities, 250, 120, ConferenceSeries.PHONE,
            )
            val plan = (result as PlanResult.Ready).plan
            val widget = TemplateInstantiator { _, _, _ -> null }.instantiate(
                plan.template.bytes, plan.bindings, 250, 120, maxBytes = 50_000, numericActions = true,
            )
            (widget as InstantiateResult.Ok).bytes.toByteArray()
        }
    }
    RcAdaptiveRemoteDocumentPlayer(document, Modifier.fillMaxSize(), contentDescription = next.launcherDescription())
}
