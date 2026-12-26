package dev.johnoreilly.confetti.ui.sessions

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import dev.johnoreilly.confetti.presentation.ConferencePage
import dev.johnoreilly.confetti.presentation.SessionsUiState
import dev.johnoreilly.confetti.ui.LocalOpenDetail
import kotlinx.coroutines.launch

/**
 * The day the schedule shows, a page per day, starting on that of the session open beside it or on
 * today's during the conference. A screen that switches between the list and the grid (a phone
 * turned on its side) remembers it once, above both, so the chosen day stays.
 */
@Composable
fun rememberSchedulePagerState(uiState: SessionsUiState): PagerState {
    val success = uiState as? SessionsUiState.Success
    val openSession = (LocalOpenDetail.current as? ConferencePage.Session)?.id
    // The first day to show is only known with the schedule, so what loading remembered is dropped.
    return key(success != null) {
        rememberPagerState(
            initialPage = success?.initialPage(openSession)?.coerceAtLeast(0) ?: 0,
        ) {
            success?.confDates?.size ?: 0
        }
    }
}

/** The day of [openSession], or else today's; -1 for neither. */
internal fun SessionsUiState.Success.initialPage(openSession: String?): Int =
    sessionsByStartTimeList
        .indexOfFirst { day -> day.values.any { slot -> slot.any { it.id == openSession } } }
        .takeIf { it >= 0 }
        ?: confDates.indexOf(now.date)

@Composable
fun SessionListTabRow(pagerState: PagerState, uiState: SessionsUiState.Success) {
    PrimaryTabRow(
        selectedTabIndex = pagerState.currentPage,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(pagerState.currentPage, matchContentSize = true),
            )
        },
        divider = {},
    ) {
        uiState.formattedConfDates.forEachIndexed { index, formattedDate ->
            val coroutineScope = rememberCoroutineScope()
            val selected = pagerState.currentPage == index

            Tab(
                selected = selected,
                onClick = {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
                text = {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            )
        }
    }
}