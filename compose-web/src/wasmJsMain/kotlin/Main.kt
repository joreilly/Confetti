import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.PromptConferenceAssistant
import dev.johnoreilly.confetti.di.AppGraph
import dev.johnoreilly.confetti.di.AppUiScope
import dev.johnoreilly.confetti.di.WasmJsBindings
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apollographql.apollo.ApolloClient
import dev.johnoreilly.confetti.ui.App
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraph

/** The web app's dependency graph. */
@DependencyGraph(
    AppScope::class,
    additionalScopes = [AppUiScope::class],
    bindingContainers = [WasmJsBindings::class],
)
interface WebGraph : AppGraph {
    @Provides
    fun apolloClientBuilder(): ApolloClient.Builder =
        ApolloClient.Builder().serverUrl("https://confetti-app.dev/graphql")

    // Hidden where the browser has no model of its own (HomeComponent.isAgentEnabled).
    @Provides
    @SingleIn(AppScope::class)
    fun conferenceAssistant(repository: ConfettiRepository): ConferenceAssistant? = PromptConferenceAssistant(
        model = ChromeModel(),
        description = "Hi, I'm a conference assistant. Ask me about sessions, speakers and topics at this " +
            "conference. I run on your computer with Chrome's built-in model, so I can be wrong: check the cards.",
        repository = repository,
        a2uiCapabilities = ::a2uiCapabilities,
    )

    @Provides
    @SingleIn(AppScope::class)
    fun conferenceComponents(): ConferenceComponents = WebComponents()
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val graph = createGraph<WebGraph>()
    ComposeViewport(content = {
        val viewModel = viewModel { graph.appViewModel.create(initialRoute = BrowserAddress.current()) }
        LaunchedEffect(viewModel) { BrowserAddress(viewModel).keepInStep() }
        LaunchedEffect(viewModel) { WebMcp(viewModel, graph.repository).offerTools() }

        MaterialTheme {
            WithConferenceComponents(graph) { App(viewModel, graph.metroViewModelFactory) }
        }
    })
}
