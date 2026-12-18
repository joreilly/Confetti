package dev.johnoreilly.confetti.ui.livery

import ee.schimke.livery.client.AnalyticsEvents
import ee.schimke.livery.client.AnalyticsSink
import ee.schimke.livery.protocol.TemplateEvent

/**
 * Where Livery's events go, with where each happened: [CATALOG] (the series' catalog, `confetti`
 * for the base), [SERIAL] (that catalog's publish, so a design's version: bundled copies are 0)
 * and [CONFERENCE]. Livery's own event carries the rest: `design_id`, `template` (its hash), the
 * contract as `detail`, the experiment arms.
 */
fun interface LiveryEvents {
    fun emit(event: TemplateEvent, context: Map<String, Any>)

    companion object {
        const val CATALOG = "livery_catalog"
        const val SERIAL = "catalog_serial"
        const val CONFERENCE = "conference"

        /**
         * Livery's analytics shape ([AnalyticsEvents]: `livery_impression` with `design_id`, …)
         * plus the context, which goes first so it survives the 25-parameter limit.
         */
        fun analytics(sink: AnalyticsSink): LiveryEvents = LiveryEvents { e, context ->
            val params = AnalyticsEvents.params(e)
            sink.log(AnalyticsEvents.name(e.type), context + params.entries.take(MAX_PARAMS - context.size).associate { it.toPair() })
        }

        private const val MAX_PARAMS = 25
    }
}
