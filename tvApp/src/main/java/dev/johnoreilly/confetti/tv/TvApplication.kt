package dev.johnoreilly.confetti.tv

import android.app.Application
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.tv.livery.tvSduiModule
import dev.johnoreilly.confetti.work.ConferenceSetting
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/**
 * What the shared Android code (daily refresh, session reminders) asks for. The TV app runs none of
 * it, but has it on its classpath, so the Koin compiler plugin checks that it could.
 */
val tvModule = module {
    single<Authentication> { Authentication.Disabled }
    singleOf(::ConferenceSetting)
}

class TvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The shared module's common + Android modules, plus what draws the TV's session cards: the
        // TV app only reads conference data (no sign-in, bookmarks, notifications or Wear sync).
        startKoin {
            androidContext(this@TvApplication)
            modules(commonModule(), tvModule, tvSduiModule)
        }
    }
}
