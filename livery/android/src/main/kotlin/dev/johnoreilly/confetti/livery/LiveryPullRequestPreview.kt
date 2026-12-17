package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import dev.johnoreilly.confetti.ui.components.SpeakerCardModel
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel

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
 * the first time each is previewed and kept for the process). Reads the dev option on every call,
 * which is snapshot state, so open screens redraw from the other catalogs when it changes.
 */
class PreviewSwitchingComponents(
    private val published: ConferenceComponents,
    private val forPullRequest: (Int) -> ConferenceComponents,
) : ConferenceComponents {
    private val previews = mutableMapOf<Int, ConferenceComponents>()

    private fun current(): ConferenceComponents {
        val pr = ConfettiLiveryDevOptions.previewPullRequest ?: return published
        return synchronized(previews) { previews.getOrPut(pr) { forPullRequest(pr) } }
    }

    override suspend fun prepare(conference: String) = current().prepare(conference)

    override fun notPreparedInTime(conference: String) = current().notPreparedInTime(conference)

    override suspend fun refreshDesigns(): String? {
        val pr = ConfettiLiveryDevOptions.previewPullRequest
        val result = current().refreshDesigns()
        return if (pr == null) result else "Pull request #$pr\n${result.orEmpty()}".trimEnd()
    }

    @Composable
    override fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit) =
        current().ConferenceTheme(conference, themeColor, content)

    override fun hasConferenceHeader(conference: String) = current().hasConferenceHeader(conference)

    @Composable
    override fun ConferenceHeader(state: SessionsUiState.Success) = current().ConferenceHeader(state)

    @Composable
    override fun SessionCard(card: SessionCardModel) = current().SessionCard(card)

    @Composable
    override fun SpeakerCard(card: SpeakerCardModel) = current().SpeakerCard(card)

    override fun speakerGridMinCellWidth(conference: String) = current().speakerGridMinCellWidth(conference)

    @Composable
    override fun SectionHeader(conference: String, text: String, icon: ImageVector) =
        current().SectionHeader(conference, text, icon)

    override fun hasPromo(placement: String, conference: String) = current().hasPromo(placement, conference)

    @Composable
    override fun TopBarTitle(conference: String, title: String) = current().TopBarTitle(conference, title)

    @Composable
    override fun Promo(placement: String, conference: String, modifier: Modifier) =
        current().Promo(placement, conference, modifier)

    @Composable
    override fun SpeakerHeader(header: SpeakerHeaderModel) = current().SpeakerHeader(header)

    @Composable
    override fun SessionHeader(header: SessionHeaderModel) = current().SessionHeader(header)
}
