package dev.johnoreilly.confetti.tv

import android.app.Application
import dev.zacsweers.metro.createGraphFactory

class TvApplication : Application(), TvGraph.Owner {
    override val graph: TvGraph by lazy { createGraphFactory<TvGraph.Factory>().create(this) }
}
