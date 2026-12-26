package dev.johnoreilly.confetti.tv

import android.app.Application
import dev.johnoreilly.confetti.di.GraphOwner
import dev.zacsweers.metro.createGraphFactory

class TvApplication : Application(), GraphOwner {
    override val graph: TvGraph by lazy { createGraphFactory<TvGraph.Factory>().create(this) }
}
