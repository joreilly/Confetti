package dev.johnoreilly.confetti.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.agent_hide_summary
import confetti.shared.generated.resources.agent_show_summary
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString
import org.jetbrains.compose.resources.stringResource

/**
 * A chat item as Confetti draws it: the schedule's session card made small, with its background,
 * outline and title weight. A tap opens the page; the arrow shows the summary in place.
 */
@Composable
internal fun ChatItemCard(item: ChatItemModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
            .clickable(onClick = item.onOpen)
            .padding(start = 12.dp),
    ) {
        if (item.isSpeaker) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, end = 10.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                AsyncImage(model = item.photoUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(32.dp))
            }
        }
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            if (item.time != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    item.detail?.let { ChatItemDetail(it) }
                }
            }
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.time == null) item.detail?.let { ChatItemDetail(it) }
            if (item.isExpanded && item.summary != null) {
                Text(
                    item.summary,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.summary != null) {
            IconButton(onClick = item.onToggle) {
                Icon(
                    if (item.isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = stringResource(
                        if (item.isExpanded) Res.string.agent_hide_summary else Res.string.agent_show_summary, item.title,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChatItemDetail(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** This session as a chat item. */
fun SessionDetails.toChatItem(conference: String, isExpanded: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) = ChatItemModel(
    conference = conference,
    id = id,
    title = title,
    time = detailsTimeString(),
    detail = room?.name?.takeIf { it.isNotBlank() },
    isSpeaker = false,
    photoUrl = null,
    summary = sessionDescription.firstParagraph(),
    isExpanded = isExpanded,
    onOpen = onOpen,
    onToggle = onToggle,
)

/** This speaker as a chat item. */
fun SpeakerDetails.toChatItem(conference: String, isExpanded: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) = ChatItemModel(
    conference = conference,
    id = id,
    title = name,
    time = null,
    detail = listOfNotNull(tagline, company).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null },
    isSpeaker = true,
    photoUrl = avatarUrl(),
    summary = bio.firstParagraph(),
    isExpanded = isExpanded,
    onOpen = onOpen,
    onToggle = onToggle,
)

/** Up to the first blank line, on one line; null when there is no text. */
internal fun String?.firstParagraph(): String? =
    this?.trim()?.split(BLANK_LINE, limit = 2)?.first()?.replace(WHITESPACE, " ")?.takeIf { it.isNotEmpty() }

private val BLANK_LINE = Regex("\\r?\\n[ \\t]*\\r?\\n")
private val WHITESPACE = Regex("\\s+")
