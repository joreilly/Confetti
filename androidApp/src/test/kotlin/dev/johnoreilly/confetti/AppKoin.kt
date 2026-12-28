package dev.johnoreilly.confetti

import org.koin.core.Koin
import org.koin.core.context.GlobalContext

/**
 * The Koin that the app under test started. Look types up through this in tests: the Koin compiler
 * plugin checks a direct `GlobalContext.get().get()` against the modules that the tests themselves
 * start (NextSessionProviderTest's), which don't have the app's definitions.
 */
fun appKoin(): Koin = GlobalContext.get()
