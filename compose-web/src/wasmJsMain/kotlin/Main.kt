import androidx.compose.material3.MaterialTheme
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.PromptConferenceAssistant
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.apollographql.apollo.ApolloClient
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import dev.johnoreilly.confetti.decompose.DefaultAppComponent
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.ui.App
import kotlinx.coroutines.MainScope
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
    val lifecycle = LifecycleRegistry(Lifecycle.State.STARTED)

    val appComponent =
        DefaultAppComponent(
            componentContext = DefaultComponentContext(lifecycle),
            onSignOut = {},
            onSignIn = {},
            initialRoute = BrowserAddress.current(),
        )
    BrowserAddress(appComponent).start()
    WebMcp(appComponent, repository = koin.get(), scope = MainScope()).start()

    ComposeViewport(content = {
            MaterialTheme {
                WithConferenceComponents { App(appComponent) }
            }
        })
}

