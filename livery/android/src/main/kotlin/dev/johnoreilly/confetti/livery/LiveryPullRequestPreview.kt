package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.johnoreilly.confetti.presentation.SessionsUiState
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import dev.johnoreilly.confetti.ui.components.SpeakerCardModel
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Where a pull request's catalog for a series is served: the Livery catalog-review workflow
 * publishes it (`channel: true`) to `<preview-branch>/pr-<n>-<series>/channel/`. `{pr}` and
 * `{series}` are filled in.
 */
fun pullRequestCatalogUrl(template: String, pullRequest: Int, series: String): String =
    template.replace("{pr}", pullRequest.toString()).replace("{series}", series)

/**
 * The published catalogs' components ([published]), or, while
 * [ConfettiLiveryDevOptions.previewPullRequest] is set, that pull request's ([forPullRequest], built
 * the first time each is previewed and kept for the process) for the conferences whose series it
 * has a catalog for. The review publishes a series' catalog only when the pull request changes it,
 * so every other conference keeps the published designs rather than the bundled ones.
 *
 * Reads the dev option, and whether the pull request's catalog has been served, on every call:
 * both are snapshot state, so open screens redraw when either changes.
 */
class PreviewSwitchingComponents(
    private val published: ConferenceComponents,
    private val forPullRequest: (Int) -> LiveryComponents,
    /** Where a new preview fetches its catalogs. */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ConferenceComponents {
    private val previews = mutableMapOf<Int, LiveryComponents>()

    private fun preview(): LiveryComponents? {
        val pr = ConfettiLiveryDevOptions.previewPullRequest ?: return null
        return synchronized(previews) {
            previews.getOrPut(pr) {
                // Nothing of a preview draws until its catalogs are fetched: fetch them now.
                forPullRequest(pr).also { scope.launch { runCatching { it.refreshDesigns() } } }
            }
        }
    }

    private fun pick(conference: String): ConferenceComponents =
        preview()?.takeIf { it.serves(conference) } ?: published

    override suspend fun refreshDesigns(): String? {
        val preview = preview() ?: return published.refreshDesigns()
        val pr = ConfettiLiveryDevOptions.previewPullRequest
        return "Pull request #$pr (a series it doesn't change draws the published designs)\n" +
            preview.refreshDesigns()
    }

    override suspend fun availableSeasonalVariants(): List<String> =
        ((preview()?.availableSeasonalVariants().orEmpty()) + published.availableSeasonalVariants()).distinct().sorted()

    override suspend fun prepare(conference: String) = pick(conference).prepare(conference)

    override fun assistantUi(conference: String) = pick(conference).assistantUi(conference)

    override fun notPreparedInTime(conference: String) = pick(conference).notPreparedInTime(conference)

    @Composable
    override fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit) =
        pick(conference).ConferenceTheme(conference, themeColor, content)

    override fun hasConferenceHeader(conference: String) = pick(conference).hasConferenceHeader(conference)

    @Composable
    override fun ConferenceHeader(state: SessionsUiState.Success) = pick(state.conference).ConferenceHeader(state)

    @Composable
    override fun SessionCard(card: SessionCardModel) = pick(card.conference).SessionCard(card)

    @Composable
    override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = pick(card.conference).ScheduleCard(card, modifier)

    @Composable
    override fun SpeakerCard(card: SpeakerCardModel) = pick(card.conference).SpeakerCard(card)

    override fun speakerGridMinCellWidth(conference: String) = pick(conference).speakerGridMinCellWidth(conference)

    @Composable
    override fun SectionHeader(conference: String, text: String, icon: ImageVector) =
        pick(conference).SectionHeader(conference, text, icon)

    override fun hasPromo(placement: String, conference: String) = pick(conference).hasPromo(placement, conference)

    @Composable
    override fun TopBarTitle(conference: String, title: String) = pick(conference).TopBarTitle(conference, title)

    @Composable
    override fun Promo(placement: String, conference: String, modifier: Modifier) =
        pick(conference).Promo(placement, conference, modifier)

    @Composable
    override fun SpeakerHeader(header: SpeakerHeaderModel) = pick(header.conference).SpeakerHeader(header)

    @Composable
    override fun SessionHeader(header: SessionHeaderModel) = pick(header.conference).SessionHeader(header)

    @Composable
    override fun ChatItem(item: ChatItemModel) = pick(item.conference).ChatItem(item)
}
