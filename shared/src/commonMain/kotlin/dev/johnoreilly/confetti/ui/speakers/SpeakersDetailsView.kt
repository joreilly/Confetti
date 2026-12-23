package dev.johnoreilly.confetti.ui.speakers

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import dev.johnoreilly.confetti.ui.SignInDialog
import dev.johnoreilly.confetti.ui.bookmarks.Bookmark
import dev.johnoreilly.confetti.ui.component.FullScreenPhotoDialog
import coil3.compose.SubcomposeAsyncImage
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.sessions
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.ui.icons.ConfettiIcons
import dev.johnoreilly.confetti.ui.icons.Person
import dev.johnoreilly.confetti.preview.MobilePreviews
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.preview.johnOreillySpeaker
import dev.johnoreilly.confetti.preview.martinBonninSpeaker
import dev.johnoreilly.confetti.ui.sessions.SocialIcon
import org.jetbrains.compose.resources.stringResource

import androidx.compose.ui.input.nestedscroll.nestedScroll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SpeakerDetailsView(
    conference: String,
    speaker: SpeakerDetails,
    isBookmarked: (sessionId: String) -> Boolean = { false },
    addBookmark: (sessionId: String) -> Unit = {},
    removeBookmark: (sessionId: String) -> Unit = {},
    onNavigateToSignIn: () -> Unit = {},
    isLoggedIn: Boolean = false,
    navigateToSession: (id: String) -> Unit,
    popBack: () -> Unit,
    onSocialLinkClicked: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    var showFullScreenPhoto by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { popBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentPaddings = remember { PaddingValues(horizontal = 16.dp, vertical = 8.dp) }
        Column(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                .fillMaxSize()
                .verticalScroll(state = scrollState)
                .padding(bottom = 16.dp + navigationBarsPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.padding(contentPaddings),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                components.SpeakerHeader(
                    SpeakerHeaderModel(
                        conference = conference,
                        speaker = speaker,
                        onPhotoClick = { showFullScreenPhoto = true },
                        onSocialLinkClicked = onSocialLinkClicked,
                    )
                )

                speaker.bio?.let { bio ->
                    Spacer(modifier = Modifier.size(24.dp))
                    SelectionContainer {
                        Text(
                            text = bio,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.size(16.dp))

            SpeakerTalks(
                conference = conference,
                modifier = Modifier.padding(vertical = 8.dp),
                sessions = speaker.sessions,
                isBookmarked = isBookmarked,
                addBookmark = addBookmark,
                removeBookmark = removeBookmark,
                onNavigateToSignIn = onNavigateToSignIn,
                isLoggedIn = isLoggedIn,
                navigateToSession = navigateToSession,
            )

            // A promotion on speaker pages: a sponsor, a meetup, a survey.
            if (components.hasPromo(SPEAKER_FOOTER, conference)) {
                components.Promo(SPEAKER_FOOTER, conference, Modifier.fillMaxWidth().padding(16.dp))
            }
        }
    }

    if (showFullScreenPhoto) {
        FullScreenPhotoDialog(
            photoUrl = speaker.avatarUrl(),
            contentDescription = speaker.name,
            onDismissRequest = { showFullScreenPhoto = false }
        )
    }
}

/**
 * The top of a speaker's page as Confetti draws it: photo, name, tagline and links. What
 * [ConferenceComponents.SpeakerHeader] draws where a conference has no design of its own.
 */
@Composable
fun SpeakerDetailsHeader(
    speaker: SpeakerDetails,
    onPhotoClick: () -> Unit,
    onSocialLinkClicked: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SubcomposeAsyncImage(
            model = speaker.avatarUrl(),
            contentDescription = null, // On the modifier, so it is there while loading or failed too.
            loading = {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
            },
            error = {
                Icon(
                    imageVector = ConfettiIcons.Person,
                    contentDescription = null,
                    modifier = Modifier
                        .size(200.dp)
                        .clip(CircleShape),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(200.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = "View full screen", onClick = onPhotoClick)
                .semantics { contentDescription = "Photo of ${speaker.name}" }
        )

        Spacer(modifier = Modifier.size(16.dp))

        SelectionContainer {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speaker.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                speaker.tagline?.let { tagline ->
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = tagline,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (speaker.socials.isNotEmpty()) {
            Spacer(modifier = Modifier.size(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                speaker.socials.forEach { socialsItem ->
                    SocialIcon(
                        modifier = Modifier.size(24.dp),
                        socialItem = socialsItem,
                        onClick = { onSocialLinkClicked(socialsItem.url) }
                    )
                }
            }
        }
    }
}

@Composable
context(components: ConferenceComponents)
fun SpeakerTalks(
    conference: String,
    sessions: List<SpeakerDetails.Session>,
    isBookmarked: (sessionId: String) -> Boolean,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit,
    isLoggedIn: Boolean,
    navigateToSession: (id: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {

        components.SectionHeader(conference, stringResource(Res.string.sessions), Icons.Filled.Event)

        Spacer(modifier = Modifier.size(8.dp))

        Column(modifier) {
            sessions.forEachIndexed { index, session ->
                val bookmarked = isBookmarked(session.id)
                ListItem(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { navigateToSession(session.id) },
                    headlineContent = {
                        Text(
                            text = session.title,
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    trailingContent = {
                        Bookmark(
                            isBookmarked = bookmarked,
                            onBookmarkChange = { shouldAdd ->
                                if (!isLoggedIn) {
                                    showDialog = true
                                    return@Bookmark
                                }
                                if (shouldAdd) {
                                    addBookmark(session.id)
                                } else {
                                    removeBookmark(session.id)
                                }
                            }
                        )
                    }
                )
                if (index < sessions.lastIndex) {
                    HorizontalDivider()
                }
            }
        }
    }

    if (showDialog) {
        SignInDialog(
            onDismissRequest = { showDialog = false },
            onSignInClicked = onNavigateToSignIn
        )
    }
}

@MobilePreviews
@Composable
internal fun SpeakerDetailsViewLoadedPreview() {
    MaterialTheme {
        ComponentsPreview {
            SpeakerDetailsView(
                conference = "kotlinconf2023",
                speaker = johnOreillySpeaker,
                isBookmarked = { false },
                addBookmark = {},
                removeBookmark = {},
                isLoggedIn = true,
                navigateToSession = {},
                popBack = {},
                onSocialLinkClicked = {},
            )
        }
    }
}

@Preview(name = "Different speaker", widthDp = 411, heightDp = 914, showBackground = true)
@Composable
internal fun SpeakerDetailsViewAlternateSpeakerPreview() {
    MaterialTheme {
        ComponentsPreview {
            SpeakerDetailsView(
                conference = "kotlinconf2023",
                speaker = martinBonninSpeaker,
                isBookmarked = { false },
                addBookmark = {},
                removeBookmark = {},
                isLoggedIn = true,
                navigateToSession = {},
                popBack = {},
                onSocialLinkClicked = {},
            )
        }
    }
}

/** The promotion placement on a speaker's page. */
private const val SPEAKER_FOOTER = "speaker.footer"
