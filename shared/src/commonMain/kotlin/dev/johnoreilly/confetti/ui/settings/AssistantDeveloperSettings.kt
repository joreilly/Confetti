package dev.johnoreilly.confetti.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.agent.AssistantEngine
import dev.johnoreilly.confetti.ui.component.ConnectedChoice

/** Which engine answers the conference assistant's questions. */
@Composable
internal fun AssistantEngineSetting(engine: AssistantEngine, onChange: (AssistantEngine) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Assistant engine", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "On device uses Gemini Nano (ML Kit). Cloud uses Gemini (ADK), and sends questions to Google. " +
                "Applies when the assistant is next opened",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val options = listOf("On device" to AssistantEngine.ON_DEVICE, "Cloud" to AssistantEngine.CLOUD)
        ConnectedChoice(options, selected = engine, onSelect = onChange)
    }
}
