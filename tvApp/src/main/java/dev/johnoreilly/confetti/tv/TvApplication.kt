package dev.johnoreilly.confetti.tv

import android.app.Application
import dev.johnoreilly.confetti.di.initKoin
import dev.johnoreilly.confetti.tv.livery.tvSduiModule
import org.koin.android.ext.koin.androidContext

class TvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The shared module's common + Android modules, plus what draws the TV's session cards: the
        // TV app only reads conference data (no sign-in, bookmarks, notifications or Wear sync).
        initKoin {
            androidContext(this@TvApplication)
            modules(tvSduiModule)
        }
    }
}
