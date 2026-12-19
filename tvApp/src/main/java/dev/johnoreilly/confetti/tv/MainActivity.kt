package dev.johnoreilly.confetti.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.tv.ui.ConfettiTvApp
import dev.johnoreilly.confetti.tv.ui.LocalTvComponents
import dev.johnoreilly.confetti.tv.ui.TvComponents
import kotlinx.datetime.LocalDateTime
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A display is left running all day: never let the TV dim or sleep while it's showing.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val simulatedNow = intent.getStringExtra("now")
            ?.takeIf { BuildConfig.DEBUG }
            ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

        val repository = TvRepository(get<ConfettiRepository>())
        val settings = KioskSettings(this)
        val clock = TvClock(simulatedNow)
        val components = get<TvComponents>()

        setContent {
            CompositionLocalProvider(LocalTvComponents provides components) {
                ConfettiTvApp(repository = repository, settings = settings, clock = clock)
            }
        }
    }
}
