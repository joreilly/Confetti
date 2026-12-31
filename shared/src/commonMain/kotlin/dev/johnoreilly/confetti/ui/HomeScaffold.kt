package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnoreilly.confetti.utils.isCompact
import dev.johnoreilly.confetti.utils.isExpanded
import dev.johnoreilly.confetti.utils.isShort
import dev.johnoreilly.confetti.utils.thenNotNull
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScaffold(
    title: String?,
    windowSizeClass: WindowSizeClass,
    topBarNavigationIcon: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
    /** The title, drawn by the screen's components (a conference's design); [title] as text without it. */
    titleContent: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val titleFontSize = if (windowSizeClass.isExpanded && !windowSizeClass.isShort) {
        32.sp
    } else {
        MaterialTheme.typography.titleLarge.fontSize
    }

    val scrollBehavior = if (windowSizeClass.isCompact || windowSizeClass.isShort) {
        TopAppBarDefaults.enterAlwaysScrollBehavior()
    } else {
        TopAppBarDefaults.pinnedScrollBehavior()
    }

    val hazeState = LocalHazeState.current

    Scaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .thenNotNull(hazeState) { state ->
                hazeSource(state)
            },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    if (titleContent != null) {
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            ProvideTextStyle(LocalTextStyle.current.copy(fontSize = titleFontSize), titleContent)
                        }
                    } else {
                        Text(
                            modifier = Modifier
                                .padding(horizontal = 8.dp),
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            text = title ?: "",
                            fontSize = titleFontSize,
                        )
                    }
                },
                navigationIcon = topBarNavigationIcon,
                actions = topBarActions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        CompositionLocalProvider(
            LocalTopBarCollapsedFraction provides scrollBehavior.state.collapsedFraction
        ) {
            Box(modifier = Modifier.padding(innerPadding).sideInsetsPadding().fillMaxSize(),
                content = content,
            )
        }
    }
}
