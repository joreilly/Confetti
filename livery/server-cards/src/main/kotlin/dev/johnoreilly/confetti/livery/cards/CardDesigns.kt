package dev.johnoreilly.confetti.livery.cards

import ee.schimke.livery.client.ActionRouter
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.EventSink
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.projection.ProjectionResult
import ee.schimke.livery.projection.Projector
import ee.schimke.livery.protocol.PlayerCapabilities
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the app's Livery catalog makes of a [ServerCard]: a projection says how its kind becomes a
 * contract's data, and a design draws that. Both came with the catalog, whose signature [repository]
 * checks, so nothing here names a kind.
 */
class CardDesigns(
    private val repository: TemplateRepository,
    private val player: PlayerCapabilities,
    private val clock: Clock,
    cards: PlaceCards,
    events: EventSink = EventSink { },
    /** How long after asking for a newer catalog, for a kind this one doesn't have, to ask again. */
    private val askAgain: Duration = 5.minutes,
) {
    private val projector = Projector()
    private val planner = SlotPlanner(repository, events, clock)
    private val asked = ConcurrentHashMap<String, Long>()

    val host = LiveryHost(
        repository,
        ActionRouter(
            // The one thing a card can do. It says only what its contract declares, and about itself.
            mapOf(ANSWER to { plan, action, args ->
                plan.decisionId?.let { id -> cards.answer(id, action, args.filterKeys(plan.contract.actions.getValue(action).args::containsKey)) }
            }),
            urlAllowlist = { false },
            events = events,
            clock = clock,
        ),
        events,
        clock,
    )

    /** How to draw [card]. A kind the catalog doesn't have can be newer than the catalog, so that is asked for once. */
    suspend fun plan(card: ServerCard, theme: Bindings = Bindings.EMPTY): PlanResult {
        project(card)?.let { return it.planned(card, theme) }
        val now = clock.nowEpochMs()
        val last = asked[card.kind]
        if (last == null || now - last >= askAgain.inWholeMilliseconds) {
            asked[card.kind] = now
            repository.refresh(force = true)
            project(card)?.let { return it.planned(card, theme) }
        }
        return PlanResult.Fallback("nothing draws ${card.kind}")
    }

    private suspend fun project(card: ServerCard): ProjectionResult.Ok? {
        val context = JsonObject(card.problem?.let { mapOf("problem" to JsonPrimitive(it)) }.orEmpty())
        return repository.current()?.let { projector.project(it, card.kind, card.value, context) } as? ProjectionResult.Ok
    }

    private suspend fun ProjectionResult.Ok.planned(card: ServerCard, theme: Bindings) =
        planner.forAppData(TemplateQuery(projected.contract.ref, player, facts = projected.facts), projected.data, theme, decisionId = card.id)

    companion object {
        /** The kind of a contract's action that goes to the server, as every one of a server's card does. */
        const val ANSWER = "app:answer-card"
    }
}
