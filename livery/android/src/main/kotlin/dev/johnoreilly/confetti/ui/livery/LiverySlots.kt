package dev.johnoreilly.confetti.ui.livery

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import dev.johnoreilly.confetti.livery.Action
import dev.johnoreilly.confetti.livery.BreakContract
import dev.johnoreilly.confetti.livery.ConferenceContract
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ConfettiContract
import dev.johnoreilly.confetti.livery.ContractData
import dev.johnoreilly.confetti.livery.PromoContract
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.SectionContract
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.livery.SessionHeaderContract
import dev.johnoreilly.confetti.livery.SlotTracker
import dev.johnoreilly.confetti.livery.SpeakerContract
import dev.johnoreilly.confetti.livery.SpeakerHeaderContract
import dev.johnoreilly.confetti.livery.TitleContract
import dev.johnoreilly.confetti.ui.LocalDynamicColorInUse
import ee.schimke.livery.compose.material3.toLiveryTheme
import ee.schimke.livery.client.ActionRouter
import ee.schimke.livery.client.BindResult
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.ContractBinder
import ee.schimke.livery.client.DecisionContext
import ee.schimke.livery.client.EventSink
import ee.schimke.livery.client.Experiments
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.LoadedTemplate
import ee.schimke.livery.client.LocalBucketing
import ee.schimke.livery.client.LocalRulesDecider
import ee.schimke.livery.client.MemoryFrequencyStore
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.compose.LiveryResources
import ee.schimke.livery.compose.LiverySlot
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.TemplateEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * What a platform hands the shared UI to draw conference-styled slots. Absent (the default), every
 * slot draws Confetti's own UI. Built only for a conference in the [SduiExperiment.LIVERY] arm
 * (see `LiveryComponents`), so the native arm never constructs one.
 *
 * Each conference series is its own Livery catalog ([catalogs]): published to its own URL and
 * bundled into the app as its own copy, so one conference's designs, theme packs, promotions and
 * experiments ship (or break) without touching another's.
 */
class LiveryStyling(
    /** Series (`droidcon`, `kotlinconf`) → its catalog: downloaded when it can be, else bundled. */
    catalogs: Map<String, TemplateRepository>,
    val clock: Clock,
    /** `android`, `ios`, `desktop` or `web`: what placement rules and experiments target. */
    val platform: String,
    val locale: String,
    val appVersion: Long,
    /** A stable, app-scoped id for sticky rollouts and arms; never an account id. */
    val bucketingId: String,
    /** Every slot's events: Livery's analytics shape, a log, a test probe. */
    val events: EventSink = EventSink {},
    val images: (TemplateRepository) -> ImageResolver? = { null },
    val capabilities: PlayerCapabilities = InApp,
    /** Hosts an `open-url` action may open. */
    val urlAllowlist: Set<String> = setOf("droidcon.com", "kotlinconf.com", "jetbrains.com", "confetti-app.dev"),
    /** Whether slots ask each catalog's server for a newer catalog (at most every [refreshEveryMs]). */
    val refresh: Boolean = true,
    val refreshEveryMs: Long = 5 * 60_000L,
) {
    val catalogs: Map<String, SeriesCatalog> = catalogs.mapValues { (series, repo) -> SeriesCatalog(series, repo) }

    /** The conference's catalog: its series', else the base one (Confetti's own look). */
    fun catalog(conference: String): SeriesCatalog? = catalogs[ConferenceSeries.catalogFor(conference, catalogs.keys)]

    fun context(conference: String, segments: Set<String> = emptySet()) = DecisionContext(
        nowEpochMs = clock.nowEpochMs(), platform = platform, locale = locale, appVersion = appVersion,
        bucketingId = bucketingId, segments = segments + ConferenceSeries.segment(conference),
    )

    /** Whether an `open-url` may go to [url]: https only, by the host it really reaches (Livery's own parser). */
    fun allowsUrl(url: String): Boolean = urlAllowed(url, urlAllowlist)

    /** One series' catalog and everything planned from it. */
    inner class SeriesCatalog(val series: String, val repository: TemplateRepository) {
        /**
         * The catalog's experiments, assigned on the device (the same arm on every platform for the
         * same [bucketingId]). Every slot event goes through [Experiments.sink], which adds the
         * arm's exposure the first time it draws.
         */
        val experiments = Experiments(
            manifest = { repository.current() },
            context = { context(conference = series) },
            assigner = LocalBucketing,
            events = events,
        )
        val planner = SlotPlanner(repository, experiments.sink, clock, experiments)
        val decider = LocalRulesDecider({ repository.current() }, MemoryFrequencyStore(), LocalBucketing)
        val imageResolver: ImageResolver? = images(repository)

        /**
         * The series' prepared documents, fonts, images and slot answers, shared by every slot of
         * it: a session list is many cards of a few templates, so only a template's first card (or
         * none, after [warm]) does any work before it draws. Each slot has a host of its own (its
         * actions are its own), all over these resources.
         */
        val resources = LiveryResources(repository, imageResolver)

        /**
         * Prepares, off the main thread, every template this series' slots can draw (the agenda's
         * sessions, breaks and headers, the session and speaker pages' headers, and every design
         * made for one talk, track or format) and loads their fonts, so each card draws complete
         * on its first frame and no scroll decodes a template. Also records which template each
         * one chooses, for [planNow]: a card scrolled in, or a page opened for the first time,
         * draws its own design on its first frame, a keynote's included. Run on every catalog
         * revision; [awaitWarm] waits for it.
         */
        suspend fun warm() = coroutineScope {
            val revision = repository.revision.value
            val tags = try {
                designTags(repository.current())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val themes = async {
                try {
                    mapOf(true to theme(true)(), false to theme(false)())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            // Readies a chosen template: off the main thread, as its first card would.
            fun ready(template: LoadedTemplate) = launch {
                try {
                    withContext(Dispatchers.Default) { resources.prepared(template) }
                    resources.typefaces(template)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Prepared by its first card instead.
                }
            }
            val perContract = WarmContracts.map { contract ->
                async {
                    try {
                        // An experiment's design arm is chosen by the first real plan, not here:
                        // nothing known for the contract, which planNow leaves to that plan.
                        val arm = experiments.designFor(contract.ref)
                        if (arm?.designId != null) return@async Seeds(null, emptyMap())
                        val arms = arm?.let { mapOf(it.experiment to it.arm) }.orEmpty()
                        val plain = repository.resolve(query(contract))?.also { ready(it) }
                        // Every tag a design of the contract carries is a design made for some
                        // talk, track or format: chosen and readied now, or known to have none.
                        val specific = tags?.get(contract.ref).orEmpty()
                            .filter { (name, _) -> name != ConferenceSeries.TAG }
                            .associate { (name, value) ->
                                val tagged = repository.resolve(query(contract, mapOf(name to value)))?.also { ready(it) }
                                (contract.ref to mapOf(name to value)) to tagged?.let { Choice(it, arms) }
                            }
                        Seeds(plain?.let { ChoiceKey(contract.ref, emptyList(), seriesDefault = true) to Choice(it, arms) }, specific)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // A template that can't be read now is planned and prepared by its first card instead.
                        null
                    }
                }
            }
            val seeds = perContract.awaitAll()
            val packs = themes.await()
            if (tags != null && packs != null) {
                val plain = seeds.mapNotNull { it?.plain }.toMap()
                // Only complete when every contract was read: a missing one is "not known", never "has none".
                val specific = if (seeds.all { it != null }) seeds.flatMap { it!!.specific.entries }.associate { it.toPair() } else null
                updateChoices { current ->
                    when {
                        current.revision > revision -> current
                        current.revision == revision -> Choices(revision, tags, packs, current.chosen + plain, specific ?: current.specific)
                        else -> Choices(revision, tags, packs, plain, specific)
                    }
                }
            }
        }

        /**
         * Waits until the catalog's current revision is warm ([warm]), warming it if no screen has
         * yet: what a splash screen holds for, so the first screen draws complete.
         */
        suspend fun awaitWarm() {
            if (choices.revision == repository.revision.value && choices.specific != null) return
            warm()
        }

        /**
         * What [planNow] plans from, for one catalog revision: which template each kind of slot
         * chose ([warm]'s, and every plan since), the tags the catalog's designs carry, and its
         * theme packs. A new revision starts again from [warm].
         */
        @Volatile private var choices = Choices(revision = -1, tags = emptyMap(), themes = emptyMap(), chosen = emptyMap())
        private val choicesLock = Any()

        private fun updateChoices(update: (Choices) -> Choices) = synchronized(choicesLock) { choices = update(choices) }

        /**
         * The plan [ConferenceSlot] would make, from memory, when a slot like it was planned at this
         * catalog revision: a card scrolling into the agenda (or a session page's header) is the
         * same template as the cards before it, so it binds its own data to that template and
         * draws in the frame it appears, instead of Confetti's row for a frame while it plans.
         *
         * A slot whose own design hasn't been chosen yet (a keynote's, the first time it shows)
         * draws the nearest less specific one that has, down to the series' usual design: the
         * conference's look for the frames its own takes, never Confetti's row, and then its own.
         * Null plans the usual way. It never suspends or reads the disk; the usual plan still
         * runs behind it and replaces it if it chose differently.
         */
        fun planNow(
            contract: ConfettiContract,
            specific: List<Map<String, String>>,
            seriesDefault: Boolean,
            data: JsonObject,
            dark: Boolean,
            app: Bindings?,
        ): PlanResult.Ready? {
            val current = choices
            if (current.revision != repository.revision.value) return null
            val kind = current.key(contract, specific, seriesDefault)
            val choice = current.chosen[kind]
                // Every design made for a talk, track or format is known once warm: the first of
                // this slot's that has one, else the series' own, as the usual plan chooses.
                ?: current.composed(kind)
                // Not warm yet: the nearest less specific choice, down to the series' own design.
                ?: kind.specific.indices.drop(1).plus(kind.specific.size)
                    .firstNotNullOfOrNull { drop -> current.chosen[kind.copy(specific = kind.specific.drop(drop))] }
                ?: return null
            val extra = app ?: if (dark in current.themes) current.themes[dark] ?: Bindings.EMPTY else return null
            val template = choice.template
            val schema = template.contract ?: return null
            val bound = ContractBinder.bind(schema, data) as? BindResult.Ok ?: return null
            return PlanResult.Ready(RenderPlan(template, schema, bound.bindings + extra, experiments = choice.experiments))
        }

        /** Records the template a slot's plan, made at [revision], chose: what [planNow] gives the next slot like it. */
        fun planned(contract: ConfettiContract, specific: List<Map<String, String>>, seriesDefault: Boolean, revision: Long, result: PlanResult) {
            val plan = (result as? PlanResult.Ready)?.plan ?: return
            if (plan.decision != null || plan.feedItem != null) return
            updateChoices { current ->
                if (current.revision != revision) {
                    current
                } else {
                    Choices(revision, current.tags, current.themes, current.chosen + (current.key(contract, specific, seriesDefault) to Choice(plan.template, plan.experiments)), current.specific)
                }
            }
        }

        private val refreshLock = Mutex()
        private var lastRefreshEpochMs = Long.MIN_VALUE / 2

        /**
         * Asks the server for a newer catalog, at most every [refreshEveryMs]. The bundled copy has
         * serial 0, so anything downloaded wins; slots replan on the repository's revision, so a
         * server design replaces a bundled one while the screen is open.
         */
        suspend fun refreshIfDue() {
            if (!refresh) return
            refreshLock.withLock {
                val now = clock.nowEpochMs()
                if (now - lastRefreshEpochMs < refreshEveryMs) return
                lastRefreshEpochMs = now
            }
            try {
                repository.refresh()
            } catch (e: CancellationException) {
                // The slot that started it left composition mid-download (scrolled away): nothing
                // was refreshed, so let the next slot try now rather than in refreshEveryMs.
                lastRefreshEpochMs = Long.MIN_VALUE / 2
                throw e
            } catch (_: Exception) {
                // Offline or a bad catalog: the bundled or cached one keeps drawing until next time.
            }
        }

        /** The contracts this catalog has a live design for; null until [watchDesigns] reads it. */
        private var designed by mutableStateOf<Set<String>?>(null)

        /** Whether the catalog has a design for [contract]: a screen makes room for a slot only then. */
        fun hasDesign(contract: ConfettiContract): Boolean = designed?.contains(contract.ref) == true

        /** The placements this catalog has rules for; null until [watchDesigns] reads it. */
        private var placed by mutableStateOf<Set<String>?>(null)

        /** Whether the catalog has a rule for [placement] (its rules may still decide on none). */
        fun hasPlacement(placement: String): Boolean = placed?.contains(placement) == true

        /** Keeps [hasDesign] and [hasPlacement] current: reads the catalog now and on every new revision. */
        suspend fun watchDesigns() {
            repository.revision.collect {
                val manifest = repository.current()
                designed = manifest?.designs.orEmpty().filterNot { it.revoked }.mapTo(mutableSetOf()) { it.contract }
                placed = manifest?.placements.orEmpty().mapTo(mutableSetOf()) { it.placement }
                warm()
            }
        }

        fun theme(dark: Boolean): suspend () -> Bindings? = { repository.theme(ConferenceSeries.themePack(series, dark)) ?: repository.theme(series) }

        /** The last brand font read, so a screen opened later starts in it. */
        private var brandFont: FontFamily? = null

        /**
         * The series' own typeface, as its designs draw it: the font its session design ships, from
         * the catalog's verified font files. Null for a catalog that ships none (the base one: the
         * platform's), and until read.
         */
        @Composable
        fun rememberBrandFont(): FontFamily? = produceState(brandFont, this) {
            repository.revision.collect {
                value = try {
                    readBrandFont()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    value
                }
                brandFont = value
            }
        }.value

        private suspend fun readBrandFont(): FontFamily? {
            val template = repository.resolve(query(SessionContract)) ?: return null
            val family = template.assets.firstNotNullOfOrNull { it.font?.family } ?: return null
            return resources.typefaces(template).typeface(family, null)
        }

        /** The last theme pack read per mode, so a screen opened later starts in the conference's colours. */
        private val packs = mutableMapOf<Boolean, Bindings?>()

        /**
         * The series' theme pack for [dark], kept current with the catalog: a refreshed catalog's
         * new colours recolour the screen while it is open. Null until read, and where the catalog
         * has none.
         */
        @Composable
        fun rememberThemePack(dark: Boolean): Bindings? = produceState(packs[dark], this, dark) {
            repository.revision.collect {
                value = try {
                    theme(dark)()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A pack that can't be read now keeps the colours already drawn.
                    value
                }
                packs[dark] = value
            }
        }.value

        /** The series' design for [contract]; with [tags], only one tagged for them too (a keynote's). */
        fun query(contract: ConfettiContract, tags: Map<String, String> = emptyMap()) =
            TemplateQuery(contract.ref, capabilities, tags = mapOf(ConferenceSeries.TAG to series) + tags, minor = contract.minor)

        /**
         * A query per tag set in [specific], most specific first, then the series' own unless
         * [seriesDefault] is false (a watch: the phone's design is no fallback there).
         */
        fun queries(contract: ConfettiContract, specific: List<Map<String, String>>, seriesDefault: Boolean = true) =
            specific.map { query(contract, it) } + if (seriesDefault) listOf(query(contract)) else emptyList()

        /**
         * Events through [Experiments.sink] (an `Impression` reports a catalog experiment's
         * exposure once), each tagged `exp_sdui=livery`: the arm Firebase assigned this conference.
         */
        val slotEvents: EventSink = EventSink { e ->
            experiments.sink.emit(e.copy(experiments = e.experiments + (SduiExperiment.ID to SduiExperiment.LIVERY)))
        }
    }

    companion object {
        val InApp = PlayerCapabilities(Surfaces.IN_APP, maxRcApiLevel = 7, profiles = setOf("androidx"))

        /** Livery's feature for a document with an AGSL shader (ShaderData), as its publisher marks it. */
        const val SHADERS = "shaders"

        /**
         * [InApp], saying it runs AGSL shaders when [shaders]: a template that needs them is only
         * served to a player that says so, and every other player gets its design's fallback.
         */
        fun inApp(shaders: Boolean): PlayerCapabilities = if (shaders) InApp.copy(features = InApp.features + SHADERS) else InApp
    }
}

/** [url] is https and the host it really reaches is one of [hosts] or under one of them. */
internal fun urlAllowed(url: String, hosts: Set<String>): Boolean {
    val host = ImageResolver.remoteHost(url) ?: return false
    return hosts.any { host == it || host.endsWith(".$it") }
}

/** What a slot does with each contract action, by the action itself (not a string). */
typealias ActionHandlers = Map<Action, suspend (args: Map<String, String>) -> Unit>

/**
 * One contract-typed slot for one conference: the conference's design when Livery has one that
 * plays here, otherwise [fallback] (Confetti's own composable), handed a [SlotTracker] that reports
 * its taps as `design_id=native`. [data] is the contract's own data class, so it can't carry a
 * field the designs don't know.
 */
@Composable
fun ConferenceSlot(
    styling: LiveryStyling,
    conference: String,
    data: ContractData,
    modifier: Modifier = Modifier.fillMaxWidth(),
    /** What the slot shows (a session id): a lazy list can reuse a slot for another item. */
    identity: Any? = null,
    /**
     * Tag sets for a design made for this item, most specific first (this talk, its track, its
     * format): the first with a design draws, else the series' own.
     */
    specific: List<Map<String, String>> = emptyList(),
    /**
     * Whether the series' own design draws when none in [specific] does. False for a watch: its
     * designs are tagged `device=wear`, and a phone's card is no fallback there, Confetti's is.
     */
    seriesDefault: Boolean = true,
    actions: ActionHandlers = emptyMap(),
    /**
     * Confetti's own composable, drawn where there's no template. Null when Confetti draws nothing
     * there (the header): then nothing is shown and no impression is counted, as in the native arm.
     */
    fallback: (@Composable (SlotTracker) -> Unit)?,
) {
    val catalog = styling.catalog(conference) ?: return fallback?.invoke(SlotTracker.None) ?: Unit
    LaunchedEffect(catalog) { catalog.refreshIfDue() }
    val contract = data.contract
    val json = remember(data) { data.toJson() }
    val queries = remember(catalog, contract, specific, seriesDefault) { catalog.queries(contract, specific, seriesDefault) }
    val host = rememberHost(styling, catalog, actions)
    val colors = rememberSlotColors()
    // When this conference has no template for the slot, the composable draws, still tracked.
    val native = remember(catalog, contract) { nativeTracker(styling, catalog, contract) }
    // Re-planned when the data or the colours change, and on a refreshed catalog (LiverySlot
    // watches the repository's revision): a mode switch or a new wallpaper recolours live.
    // slotId: a card scrolled away and back draws its last answer at once, not Confetti's row first.
    // planNow: a card new to the screen (scrolled in, a page opened) draws the template the slots
    // like it chose, with its own data, on its first frame; Confetti's row only before any did.
    LiverySlot(key = Triple(json, colors, specific), host = host, modifier = modifier, slotId = contract.ref, planNow = {
        catalog.planNow(contract, specific, seriesDefault, json, colors.dark, colors.app)
    }, fallback = { reason ->
        // Nothing to draw (the header): nothing to see, so no impression either.
        val draw = fallback ?: return@LiverySlot
        // A reason means there's no template here, so Confetti's row is what the user sees: its
        // impression counts, once per item, as the native arm's does. None (still planning) is
        // the brief placeholder before a template arrives, and isn't counted.
        if (reason != null) {
            LaunchedEffect(contract, identity) {
                catalog.slotEvents.emit(TemplateEvent(
                    TemplateEvent.Type.Impression, styling.clock.nowEpochMs(), designId = SduiExperiment.NATIVE_DESIGN, detail = contract.ref,
                ))
            }
        }
        draw(native)
    }) {
        val revision = catalog.repository.revision.value
        catalog.planner.forAppData(queries, json, extra = colors.app ?: catalog.theme(colors.dark)() ?: Bindings.EMPTY)
            .also { catalog.planned(contract, specific, seriesDefault, revision, it) }
    }
}

/** The contracts [LiveryStyling.SeriesCatalog.warm] prepares: every app-data slot a phone screen opens with. */
private val WarmContracts = listOf(
    SessionContract, BreakContract, ConferenceContract, SectionContract, TitleContract,
    SpeakerContract, SessionHeaderContract, SpeakerHeaderContract,
)

/** A kind of slot: its contract and the tag sets that can choose its template at this revision. */
private data class ChoiceKey(val contract: String, val specific: List<Map<String, String>>, val seriesDefault: Boolean)

/** What [LiveryStyling.SeriesCatalog.warm] read for one contract: its series design, and its tagged ones. */
private class Seeds(val plain: Pair<ChoiceKey, Choice>?, val specific: Map<Pair<String, Map<String, String>>, Choice?>)

/** What a kind of slot chose: the template, and the experiment arms that chose it (on every event). */
private class Choice(val template: LoadedTemplate, val experiments: Map<String, String>)

/** One catalog revision's choices, for [LiveryStyling.SeriesCatalog.planNow]. */
private class Choices(
    val revision: Long,
    /** Contract → every tag (name to value) its live designs and templates carry. */
    val tags: Map<String, Set<Pair<String, String>>>,
    /** The series' theme pack per mode (dark → pack). */
    val themes: Map<Boolean, Bindings?>,
    val chosen: Map<ChoiceKey, Choice>,
    /**
     * (contract, one tag) → the design made for it, or null for none, for every tag the catalog's
     * designs carry; null until [LiveryStyling.SeriesCatalog.warm] has read them all.
     */
    val specific: Map<Pair<String, Map<String, String>>, Choice?>? = null,
) {
    /**
     * [kind]'s choice from [specific]: the first of its tag sets with a design, else the series'
     * own; null when one of them isn't known (not warm yet, or a set of more than one tag).
     */
    fun composed(kind: ChoiceKey): Choice? {
        val known = specific ?: return null
        for (set in kind.specific) {
            val key = kind.contract to set
            if (key !in known) return null
            known[key]?.let { return it }
        }
        return if (kind.seriesDefault) chosen[ChoiceKey(kind.contract, emptyList(), seriesDefault = true)] else null
    }

    /**
     * The slot's kind. A tag set no template of the contract carries can't choose one (a template
     * matches a query only with all of its tags), so it is dropped: every talk asks for a design
     * made for it (`session=<id>`), and a talk the catalog has none for is the same kind of slot
     * as every other.
     */
    fun key(contract: ConfettiContract, specific: List<Map<String, String>>, seriesDefault: Boolean): ChoiceKey {
        val carried = tags[contract.ref].orEmpty()
        return ChoiceKey(contract.ref, specific.filter { set -> set.all { (k, v) -> (k to v) in carried } }, seriesDefault)
    }
}

/** Contract → every tag its live designs and their templates carry. */
private fun designTags(manifest: Manifest?): Map<String, Set<Pair<String, String>>> {
    if (manifest == null) return emptyMap()
    val live = manifest.designs.filterNot { it.revoked }.associateBy { it.id }
    val tags = mutableMapOf<String, MutableSet<Pair<String, String>>>()
    for (design in live.values) tags.getOrPut(design.contract) { mutableSetOf() } += design.tags.toList()
    for (template in manifest.templates) {
        if (template.revoked || template.designId !in live) continue
        tags.getOrPut(template.contract) { mutableSetOf() } += template.tags.toList()
    }
    return tags
}

private fun nativeTracker(
    styling: LiveryStyling,
    catalog: LiveryStyling.SeriesCatalog,
    contract: ConfettiContract,
): SlotTracker = SlotTracker { action, args ->
    require(contract.actions[action.name] === action) { "${action.name} is not an action of ${contract.ref}" }
    // Only an argument the contract declares reaches analytics, as with a template (PROTOCOL §7).
    catalog.slotEvents.emit(TemplateEvent(
        TemplateEvent.Type.Action, styling.clock.nowEpochMs(), designId = SduiExperiment.NATIVE_DESIGN,
        action = action.name, detail = contract.ref, args = args.filterKeys { it == action.arg },
    ))
}

/**
 * A growth placement (`home.feed`, `session.footer`, `speaker.footer`): whatever the conference
 * catalog's rules decide for its attendees right now. Draws nothing when nothing is decided or
 * when it is dismissed.
 */
@Composable
fun PromoSlot(
    styling: LiveryStyling,
    placement: String,
    conference: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    segments: Set<String> = emptySet(),
) {
    val catalog = styling.catalog(conference) ?: return
    var dismissed by rememberSaveable(placement, conference) { mutableStateOf(false) }
    if (dismissed) return
    LaunchedEffect(catalog) { catalog.refreshIfDue() }
    val uriHandler = LocalUriHandler.current
    val host = rememberHost(styling, catalog, mapOf(
        PromoContract.ctaAction to { args -> args["url"]?.let(uriHandler::openUri) },
        PromoContract.dismiss to { _ -> dismissed = true },
    ))
    val colors = rememberSlotColors()
    LiverySlot(key = Triple(placement, conference, colors), host = host, modifier = modifier) {
        val decision = catalog.decider.decide(placement, styling.context(conference, segments))
            ?: return@LiverySlot PlanResult.Fallback("no decision for $placement")
        catalog.planner.forDecision(catalog.query(PromoContract), decision, extra = colors.app ?: catalog.theme(colors.dark)() ?: Bindings.EMPTY)
    }
}

/**
 * Whether the app around a slot is dark, and the user's Material 3 colours when dynamic colour is
 * in use ([LocalDynamicColorInUse]); read from the [MaterialTheme] the slot sits in, so the app's
 * own light/dark setting wins over the system's.
 */
private data class SlotColors(val dark: Boolean, val app: Bindings?)

/**
 * True where the app's [MaterialTheme] is the conference's colours and a slot should take them
 * rather than its catalog's theme pack: the base catalog, whose designs follow each conference's
 * own colour (see [LiveryComponents.ConferenceTheme]).
 */
val LocalSlotsFollowMaterial = staticCompositionLocalOf { false }

/**
 * Set where the app around the slots isn't a phone `MaterialTheme` (a watch): whether it is dark,
 * so the slots take the series' pack for that mode. Null: judged from the `MaterialTheme`.
 */
val LocalSlotsDark = staticCompositionLocalOf<Boolean?> { null }

@Composable
private fun rememberSlotColors(): SlotColors {
    LocalSlotsDark.current?.let { dark -> return remember(dark) { SlotColors(dark = dark, app = null) } }
    return rememberMaterialSlotColors()
}

@Composable
private fun rememberMaterialSlotColors(): SlotColors {
    val scheme = MaterialTheme.colorScheme
    val followMaterial = LocalDynamicColorInUse.current || LocalSlotsFollowMaterial.current
    return remember(scheme, followMaterial) {
        SlotColors(dark = scheme.surface.luminance() < 0.5f, app = if (followMaterial) scheme.toLiveryTheme() else null)
    }
}

/** Every action kind a Confetti contract declares; the router dispatches by kind (PROTOCOL §7). */
private val ActionKinds = listOf(
    "app:open-session", "app:toggle-bookmark", "app:open-speaker", "app:open-photo", "app:open-social", "app:open-room",
    "open-url", "dismiss",
)

@Composable
private fun rememberHost(styling: LiveryStyling, catalog: LiveryStyling.SeriesCatalog, actions: ActionHandlers): LiveryHost {
    // The latest handlers, so a recomposition with new lambdas never rebuilds the host.
    val current by rememberUpdatedState(actions)
    return remember(styling, catalog) {
        val events = catalog.slotEvents
        LiveryHost(
            repository = catalog.repository,
            actions = ActionRouter(
                handlers = ActionKinds.associateWith { kind ->
                    { _, _, args -> current.entries.firstOrNull { it.key.kind == kind }?.value?.invoke(args) ?: Unit }
                },
                urlAllowlist = styling::allowsUrl,
                events = events,
                clock = styling.clock,
            ),
            events = events,
            clock = styling.clock,
            images = catalog.imageResolver,
            resources = catalog.resources,
        )
    }
}
