package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import coil3.compose.AsyncImage
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.animation.core.*
import dev.johnoreilly.confetti.ui.component.FullScreenPhotoDialog
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.model.rememberMarkdownState
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.agent_download
import confetti.shared.generated.resources.agent_download_about
import confetti.shared.generated.resources.agent_download_failed
import confetti.shared.generated.resources.agent_download_preparing
import confetti.shared.generated.resources.agent_download_stalled
import confetti.shared.generated.resources.agent_download_starting
import confetti.shared.generated.resources.agent_downloading
import confetti.shared.generated.resources.agent_follow_ups
import confetti.shared.generated.resources.agent_placeholder
import confetti.shared.generated.resources.agent_restart
import confetti.shared.generated.resources.agent_send
import confetti.shared.generated.resources.agent_suggestion_day
import confetti.shared.generated.resources.agent_suggestion_speaker
import confetti.shared.generated.resources.agent_suggestion_topic
import confetti.shared.generated.resources.agent_suggestions
import confetti.shared.generated.resources.agent_tool_calls
import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.toChatItem
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes

@Composable
context(components: ConferenceComponents)
fun ConferenceAgentView(
    component: ConferenceAgentComponent,
    onCloseClick: () -> Unit,
    bottomContentPadding: Dp = 0.dp
) {
    val state by component.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val renderMessages = remember(state.messages) { groupMessages(state.messages) }
    var showPhotoDialogUrl by remember { mutableStateOf<String?>(null) }
    val hazeState = remember { HazeState() }
    val systemBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val totalBottomPadding = systemBottomPadding + bottomContentPadding
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    var inputBarHeightDp by remember { mutableStateOf(88.dp + totalBottomPadding) }
    val followEnd = rememberFollowEndState(listState)

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Kept here rather than in the list, which forgets what scrolls away: a form half filled in, a card opened.
    val surfaceScope = rememberCoroutineScope()
    val surfaces = remember(component) { mutableMapOf<AgentUi, AssistantUi.Surface?>() }
    val ask = { question: String ->
        followEnd.follow()
        // Put the keyboard away once a question is asked: left open, it covers most of the
        // answer.
        keyboard?.hide()
        focusManager.clearFocus()
        component.updateInputText(question)
        component.sendMessage()
    }
    val onSend = {
        if (state.inputText.isNotBlank()) ask(state.inputText)
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCloseClick) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Assistant",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            IconButton(onClick = { component.restartChat() }, enabled = !state.isLoading) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(Res.string.agent_restart),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
        ) {
            val underInputBar = !components.chatItemsOnTop
            LazyColumn(
                modifier = Modifier.fillMaxSize()
                    .padding(bottom = if (underInputBar) 0.dp else inputBarHeightDp)
                    .nestedScroll(followEnd.nestedScroll).hazeSource(hazeState),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = (if (underInputBar) inputBarHeightDp else 0.dp) + 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(renderMessages) { renderMessage ->
                    when (renderMessage) {
                        is RenderMessage.Single -> MessageBubble(
                            message = renderMessage.message,
                            userPhotoUrl = state.userPhotoUrl,
                            onPhotoClick = { url -> showPhotoDialogUrl = url }
                        )
                        is RenderMessage.ToolCallGroup -> ToolCallGroupBubble(renderMessage)
                        is RenderMessage.Cards -> AnswerCards(renderMessage.cards, component)
                        is RenderMessage.Ui -> surfaces.getOrPut(renderMessage.ui) {
                            components.assistantUi(component.conference)?.surface(renderMessage.ui, surfaceScope)
                        }?.Content(
                            onAsk = { if (state.isInputEnabled && !state.isLoading) ask(it) },
                            onOpenSession = component::onSessionClicked,
                            onOpenSpeaker = component::onSpeakerClicked,
                            modifier = Modifier.padding(start = AVATAR_SIZE + AVATAR_GAP).widthIn(max = 660.dp),
                        )
                    }
                }

                state.modelDownload?.let { download ->
                    item { ModelDownload(download, onDownload = component::downloadModel) }
                }

                if (state.isLoading) {
                    item {
                        TypingBubble()
                    }
                }

                // Until the first question: a few to try, one per kind of tool.
                if (state.isInputEnabled && !state.isLoading &&
                    state.messages.none { it is ConferenceAgentComponent.Message.User }
                ) {
                    item {
                        Suggestions(
                            suggestions = listOf(
                                stringResource(Res.string.agent_suggestion_topic),
                                stringResource(Res.string.agent_suggestion_day),
                                stringResource(Res.string.agent_suggestion_speaker),
                            ),
                            title = stringResource(Res.string.agent_suggestions),
                            onPick = ask,
                        )
                    }
                }

                if (state.isInputEnabled && !state.isLoading && state.followUps.isNotEmpty()) {
                    item {
                        Suggestions(
                            suggestions = state.followUps,
                            title = stringResource(Res.string.agent_follow_ups),
                            onPick = ask,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { size ->
                        with(density) {
                            inputBarHeightDp = size.height.toDp()
                        }
                    }
                    .hazeBlur(
                        input = HazeInput.Sources(hazeState),
                        style = rememberHazeBlurStyle(
                            background = MaterialTheme.colorScheme.surface,
                            tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            radius = 25.dp,
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .padding(bottom = totalBottomPadding),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    TextField(
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            // On a keyboard, Enter sends and Shift+Enter starts a new line.
                            .onPreviewKeyEvent { event ->
                                val sends = event.key == Key.Enter && !event.isShiftPressed
                                if (sends && event.type == KeyEventType.KeyDown) onSend()
                                sends
                            },
                        value = state.inputText,
                        onValueChange = component::updateInputText,
                        placeholder = { Text(stringResource(Res.string.agent_placeholder)) },
                        enabled = state.isInputEnabled && !state.isChatEnded,
                        minLines = 1,
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Send,
                        ),
                        keyboardActions = KeyboardActions(onSend = { onSend() }),
                        shape = MaterialTheme.shapes.large,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        )
                    )

                    Spacer(Modifier.width(8.dp))

                    FilledIconButton(
                        onClick = onSend,
                        enabled = state.isInputEnabled &&
                            !state.isChatEnded &&
                            state.inputText.isNotBlank(),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Send,
                            contentDescription = stringResource(Res.string.agent_send),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

        if (showPhotoDialogUrl != null) {
            FullScreenPhotoDialog(
                photoUrl = showPhotoDialogUrl,
                contentDescription = "User Profile Photo",
                onDismissRequest = { showPhotoDialogUrl = null }
            )
        }
    }
}

private val STALLED_AFTER = 2.minutes

/** Asks before the assistant's model is downloaded, then shows how far it is. */
@Composable
private fun ModelDownload(download: ConferenceAgentComponent.ModelDownload, onDownload: () -> Unit) {
    val progress = download.progress
    // Chrome can stay at the start, or say it is done, without the model ever arriving: seen where it
    // had too little room for temporary files. It reports no error, so all there is to go by is time.
    var stalled by remember(progress) { mutableStateOf(false) }
    LaunchedEffect(progress) {
        if (progress != null) {
            delay(STALLED_AFTER)
            stalled = true
        }
    }
    Column(
        modifier = Modifier.widthIn(max = 660.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            when {
                download.failed -> stringResource(Res.string.agent_download_failed)
                progress == null -> stringResource(Res.string.agent_download_about)
                // Chrome may report nothing between the start and the end, and still has the model to
                // unpack and load after it: a bar that doesn't move would look stuck.
                progress <= 0f -> stringResource(Res.string.agent_download_starting)
                progress >= 1f -> stringResource(Res.string.agent_download_preparing)
                else -> stringResource(Res.string.agent_downloading, (progress * 100).toInt())
            }
        )
        when {
            progress == null -> Button(onClick = onDownload) { Text(stringResource(Res.string.agent_download)) }
            progress > 0f && progress < 1f ->
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            else -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (stalled) Text(stringResource(Res.string.agent_download_stalled))
    }
}

@Composable
private fun MessageAvatar(
    imageVector: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconColor: Color
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(containerColor, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun MessageBubble(
    message: ConferenceAgentComponent.Message,
    userPhotoUrl: String?,
    onPhotoClick: (String) -> Unit
) {
    val isSystem = message is ConferenceAgentComponent.Message.System
    val isUser = message is ConferenceAgentComponent.Message.User
    val isAgent = message is ConferenceAgentComponent.Message.Agent
    val isError = message is ConferenceAgentComponent.Message.Error

    // The roles a conference's theme pack sets (its primary, and its card colour, which is
    // surfaceContainerHigh), so the bubbles wear its colours like the cards under them.
    val background = when (message) {
        is ConferenceAgentComponent.Message.User -> MaterialTheme.colorScheme.primary
        is ConferenceAgentComponent.Message.Agent -> MaterialTheme.colorScheme.surfaceContainerHigh
        is ConferenceAgentComponent.Message.System -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        is ConferenceAgentComponent.Message.ToolCall, is ConferenceAgentComponent.Message.Cards,
        is ConferenceAgentComponent.Message.Ui -> Color.Transparent
        is ConferenceAgentComponent.Message.Error -> MaterialTheme.colorScheme.errorContainer
    }

    if (isSystem) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .background(background, MaterialTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = message.text,
                    fontStyle = FontStyle.Italic,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            if (!isUser && (isAgent || isError)) {
                MessageAvatar(
                    imageVector = Icons.Filled.Assistant,
                    contentDescription = "Agent",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 660.dp)
                    .background(background, MaterialTheme.shapes.medium)
                    .then(if (isAgent) Modifier.answerOutline() else Modifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                when (message) {
                    // The answer streams in and each change is re-parsed: retainState keeps the
                    // last render on screen meanwhile, where the default blanks it to a loading
                    // state, which made the answer flash.
                    is ConferenceAgentComponent.Message.Agent ->
                        Markdown(rememberMarkdownState(message.text, retainState = true))
                    is ConferenceAgentComponent.Message.Error ->
                        Text(message.text, color = MaterialTheme.colorScheme.onErrorContainer)
                    is ConferenceAgentComponent.Message.User ->
                        Text(message.text, color = MaterialTheme.colorScheme.onPrimary)
                    is ConferenceAgentComponent.Message.ToolCall ->
                        Text(
                            text = "🔧 ${message.text}",
                            color = MaterialTheme.colorScheme.outline,
                            fontStyle = FontStyle.Italic,
                        )
                    // Cards have no bubble (AnswerCards).
                    is ConferenceAgentComponent.Message.System, is ConferenceAgentComponent.Message.Cards,
                    is ConferenceAgentComponent.Message.Ui -> {}
                }
            }

            if (isUser) {
                Spacer(Modifier.width(8.dp))
                if (userPhotoUrl != null) {
                    AsyncImage(
                        model = userPhotoUrl,
                        contentDescription = "User Profile",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { onPhotoClick(userPhotoUrl) }
                    )
                } else {
                    MessageAvatar(
                        imageVector = Icons.Filled.Person,
                        contentDescription = "User",
                        containerColor = MaterialTheme.colorScheme.primary,
                        iconColor = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

/**
 * The sessions and speakers an answer is about, as small cards in the conference's look under it,
 * lined up with the answer's bubble, or in its place, beside the assistant's avatar. Each expands in
 * place and opens its page.
 */
@Composable
context(components: ConferenceComponents)
private fun AnswerCards(cards: ConferenceAgentComponent.Message.Cards, component: ConferenceAgentComponent) {
    // One open at a time, so the answer stays in view.
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(key: String) { expanded = key.takeIf { it != expanded } }
    Row {
        if (cards.areTheAnswer) {
            MessageAvatar(
                imageVector = Icons.Filled.Assistant,
                contentDescription = "Agent",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.width(AVATAR_GAP))
        } else {
            Spacer(Modifier.width(AVATAR_SIZE + AVATAR_GAP))
        }
        Column(
            modifier = Modifier.weight(1f, fill = false).widthIn(max = 660.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            components.ChatItems(
                cards.sessions.map { session ->
                    val key = "session ${session.id}"
                    session.toChatItem(
                        component.conference, expanded == key, { component.onSessionClicked(session.id) }, { toggle(key) },
                    )
                } + cards.speakers.map { speaker ->
                    val key = "speaker ${speaker.id}"
                    speaker.toChatItem(
                        component.conference, expanded == key, { component.onSpeakerClicked(speaker.id) }, { toggle(key) },
                    )
                },
                cards.layout,
            )
        }
    }
}

/** A hairline around an answer: some conferences' card colour is almost the page's. */
@Composable
private fun Modifier.answerOutline(): Modifier =
    border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), MaterialTheme.shapes.medium)

private val AVATAR_SIZE = 32.dp
private val AVATAR_GAP = 8.dp

@Composable
private fun ToolCallGroupBubble(group: RenderMessage.ToolCallGroup) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
                shape = MaterialTheme.shapes.small
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = MaterialTheme.shapes.small
            )
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "🔧 " + pluralStringResource(Res.plurals.agent_tool_calls, group.toolCalls.size, group.toolCalls.size),
                color = MaterialTheme.colorScheme.outline,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.outline
            )
        }

        if (expanded) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                group.toolCalls.forEach { toolCall ->
                    Text(
                        text = toolCall.text,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Suggestions(suggestions: List<String>, title: String, onPick: (String) -> Unit) {
    Column(
        modifier = Modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            // A title style, so it takes the conference's heading face.
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        suggestions.forEach { suggestion ->
            SuggestionChip(onClick = { onPick(suggestion) }, label = {
                // Room around a long suggestion, such as a session title, that takes two lines.
                Text(suggestion, modifier = Modifier.padding(vertical = 6.dp))
            })
        }
    }
}

private sealed interface RenderMessage {
    data class Cards(val cards: ConferenceAgentComponent.Message.Cards) : RenderMessage
    data class Ui(val ui: AgentUi) : RenderMessage
    data class Single(val message: ConferenceAgentComponent.Message) : RenderMessage
    data class ToolCallGroup(val toolCalls: List<ConferenceAgentComponent.Message.ToolCall>) : RenderMessage
}

private fun groupMessages(messages: List<ConferenceAgentComponent.Message>): List<RenderMessage> {
    val result = mutableListOf<RenderMessage>()
    val currentToolCalls = mutableListOf<ConferenceAgentComponent.Message.ToolCall>()

    for (message in messages) {
        if (message is ConferenceAgentComponent.Message.ToolCall) {
            currentToolCalls.add(message)
        } else {
            if (currentToolCalls.isNotEmpty()) {
                result.add(RenderMessage.ToolCallGroup(currentToolCalls.toList()))
                currentToolCalls.clear()
            }
            result.add(
                when (message) {
                    is ConferenceAgentComponent.Message.Cards -> RenderMessage.Cards(message)
                    is ConferenceAgentComponent.Message.Ui -> RenderMessage.Ui(message.ui)
                    else -> RenderMessage.Single(message)
                }
            )
        }
    }
    if (currentToolCalls.isNotEmpty()) {
        result.add(RenderMessage.ToolCallGroup(currentToolCalls.toList()))
    }
    return result
}

@Composable
private fun TypingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        MessageAvatar(
            imageVector = Icons.Filled.Assistant,
            contentDescription = "Agent",
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            iconColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium)
                .answerOutline()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            TypingIndicator()
        }
    }
}

@Composable
private fun TypingIndicator() {
    val transition = rememberInfiniteTransition()
    val alphas = (0..2).map { index ->
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 600
                    0.2f at 0 using LinearEasing
                    1.0f at 200 using LinearEasing
                    0.2f at 400 using LinearEasing
                },
                repeatMode = RepeatMode.Restart,
                initialStartOffset = StartOffset(index * 150)
            )
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        alphas.forEach { alphaState ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alphaState.value),
                        shape = RoundedCornerShape(3.dp)
                    )
            )
        }
    }
}
