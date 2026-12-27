package dev.johnoreilly.confetti.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.LiveryPreview
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What the Livery developer settings do: each a call on the settings component. */
class LiveryDeveloperActions(
    val onChangeEnabledOverride: (Boolean?) -> Unit = {},
    val onChangeForcedSeason: (String?) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onStartPreview: (pullRequest: Int) -> Unit = {},
    val onEndPreview: () -> Unit = {},
)

/**
 * Developer settings for Livery, the server-driven conference designs: whether it draws at all
 * (Remote Config's `livery_enabled`, or overridden), forcing a seasonal variant/theme on,
 * fetching the designs now, and drawing a pull request's templates for an hour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveryDeveloperSettings(
    enabledOverride: Boolean?,
    forcedSeason: String? = null,
    seasonalVariants: List<String> = emptyList(),
    preview: LiveryPreview?,
    refreshStatus: String?,
    actions: LiveryDeveloperActions,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Livery designs", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Draw the server-driven conference designs or not. Default follows Remote Config's livery_enabled",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val options = listOf<Pair<String, Boolean?>>("Default" to null, "On" to true, "Off" to false)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (label, value) ->
                SegmentedButton(
                    selected = enabledOverride == value,
                    onClick = { actions.onChangeEnabledOverride(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label) }
            }
        }
    }

    val discovered = (seasonalVariants + listOfNotNull(forcedSeason)).distinct()
    if (discovered.isNotEmpty()) {
        SettingsDivider()

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Seasonal variant", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Force a seasonal Livery theme and card variant on regardless of date. Default follows the catalog's schedule",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val seasons = listOf<Pair<String, String?>>("Default" to null) +
                discovered.map { name -> name.replaceFirstChar { it.uppercase() } to name }
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                seasons.forEach { (label, value) ->
                    androidx.compose.material3.FilterChip(
                        selected = forcedSeason == value,
                        onClick = { actions.onChangeForcedSeason(value) },
                        label = { Text(label) },
                    )
                }
            }
        }
    }

    SettingsDivider()

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Refresh Livery designs", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                text = refreshStatus ?: "Fetch every conference's designs now, not when they're next due",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = actions.onRefresh) { Text("Refresh") }
    }

    SettingsDivider()

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Pull request templates", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(2.dp))
        if (preview != null) {
            Text(
                text = "Drawing pull request #${preview.pullRequest}'s templates until ${preview.untilEpochMs.localTime()}, then the published ones again",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.onStartPreview(preview.pullRequest) }) { Text("Another hour") }
                Button(onClick = actions.onEndPreview) { Text("End now") }
            }
        } else {
            Text(
                text = "Draw a pull request's Livery templates for an hour, before it merges. Its review comment links here too.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            var number by remember { mutableStateOf("") }
            val pullRequest = number.toIntOrNull()?.takeIf { it > 0 }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { value -> number = value.filter { it.isDigit() }.take(7) },
                    label = { Text("Pull request") },
                    prefix = { Text("#") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { pullRequest?.let(actions.onStartPreview) }),
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = pullRequest != null, onClick = { pullRequest?.let(actions.onStartPreview) }) { Text("Preview") }
            }
        }
    }
}

private fun Long.localTime(): String {
    val time = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.currentSystemDefault()).time
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}

@Composable
private fun SettingsDivider() = HorizontalDivider(
    modifier = Modifier.padding(horizontal = 16.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
)
