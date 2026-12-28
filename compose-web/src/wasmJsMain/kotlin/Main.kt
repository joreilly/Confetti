import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.PromptConferenceAssistant
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apollographql.apollo.ApolloClient
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.ui.App
import org.koin.core.context.startKoin
import org.koin.dsl.module


private fun mainModule() = module {
    factory {
        ApolloClient.Builder()
            .serverUrl("https://confetti-app.dev/graphql")
    }
    // Hidden where the browser has no model of its own (HomeComponent.isAgentEnabled).
    single<ConferenceAssistant> {
        PromptConferenceAssistant(
            model = ChromeModel(),
            description = "Hi, I'm a conference assistant. Ask me about sessions, speakers and topics at this " +
                "conference. I run on your computer with Chrome's built-in model, so I can be wrong: check the cards.",
            repository = get(),
            a2uiCapabilities = ::a2uiCapabilities,
        )
    }
    single<ConferenceComponents> { WebComponents() }
}

val koin = startKoin {
    modules(commonModule(), mainModule())
}.koin

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(content = {
        val viewModel = viewModel { AppViewModel(initialRoute = BrowserAddress.current()) }
        LaunchedEffect(viewModel) { BrowserAddress(viewModel).keepInStep() }
        LaunchedEffect(viewModel) { WebMcp(viewModel, repository = koin.get()).offerTools() }

        MaterialTheme {
            WithConferenceComponents { App(viewModel) }
        }
    })
}
