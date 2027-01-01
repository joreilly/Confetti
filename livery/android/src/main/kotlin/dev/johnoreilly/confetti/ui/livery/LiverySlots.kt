package dev.johnoreilly.confetti.ui.livery

import androidx.compose.runtime.MutableState
import dev.johnoreilly.confetti.ui.components.Promo
import ee.schimke.livery.client.KeyValueFrequencyStore
import ee.schimke.livery.client.KeyValueStore
import ee.schimke.livery.client.OptionalSlots
import ee.schimke.livery.client.PlacementServer
import ee.schimke.livery.client.SlotShown
import ee.schimke.livery.compose.LiveryOptionalSlot
import ee.schimke.livery.compose.OptionalSlotState
import ee.schimke.livery.compose.rememberOptionalSlot
import ee.schimke.livery.projection.ProjectedAnswers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import dev.johnoreilly.confetti.livery.Action
import dev.johnoreilly.confetti.livery.BreakContract
import dev.johnoreilly.confetti.livery.ChatItemContract
import dev.johnoreilly.confetti.livery.ConferenceContract
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ConfettiContract
import dev.johnoreilly.confetti.livery.ContractData
import dev.johnoreilly.confetti.livery.PromoContract
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.ScheduleCardContract
import dev.johnoreilly.confetti.livery.SectionContract
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.fragment.SessionDetails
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
import ee.schimke.livery.client.LocalBucketing
import ee.schimke.livery.client.LocalRulesDecider
import ee.schimke.livery.client.MemoryFrequencyStore
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.compose.CardFailurePolicy
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.compose.LiveryResources
import ee.schimke.livery.compose.LiverySlot
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.TemplateEvent
import ee.schimke.livery.protocol.TemplateRef
import kotlin.coroutines.cancellation.CancellationException
import ee.schimke.livery.client.RefreshResult
import ee.schimke.livery.compose.material3.LiveryThemeState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /**
     * Every slot's events, with where they happened ([LiveryEvents]): Livery's analytics shape, a
     * log, a test probe.
     */
    val events: LiveryEvents = LiveryEvents { _, _ -> },
    val images: (TemplateRepository) -> ImageResolver? = { null },
    val capabilities: PlayerCapabilities = InApp,
    /** Hosts an `open-url` action may open. */
    val urlAllowlist: Set<String> = setOf("droidcon.com", "kotlinconf.com", "jetbrains.com", "confetti-app.dev"),
    /** Whether slots ask each catalog's server for a newer catalog (at most every [refreshEveryMs]). */
    val refresh: Boolean = true,
    val refreshEveryMs: Long = 5 * 60_000L,
    /**
     * What every query tells Livery about the device, beside the conference's facts: its form
     * factor ([ConferenceSeries.FORM_FACT]), so a design with an audience of `form=tablet` draws
     * only there.
     */
    val deviceFacts: Map<String, String> = emptyMap(),
    /**
     * What a card does when its player can't draw its document ([CardFailurePolicy]): the app's
     * builds pick it ([cardFailurePolicy]); [CardFailurePolicy.Crash], Livery's default, elsewhere.
     */
    val failurePolicy: CardFailurePolicy = CardFailurePolicy.Crash,
    /**
     * How a conference's server is asked for the card of an optional place, where the catalog's
     * rules say it may have one. By default it never has any.
     */
    private val placementServer: (conference: String) -> PlacementServer = { PlacementServer { null } },
    /** Where a series keeps its answers and how often it showed what. Null: only for this run. */
    private val stores: (series: String) -> KeyValueStore? = { null },
) {
    /** Counts what optional places showed, whatever becomes of the screen. */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val catalogs: Map<String, SeriesCatalog> = catalogs.mapValues { (series, repo) -> SeriesCatalog(series, repo) }

    /** The conference's catalog: its series', else the base one (Confetti's own look). */
    fun catalog(conference: String): SeriesCatalog? = catalogs[ConferenceSeries.catalogFor(conference, catalogs.keys)]

    fun context(conference: String, segments: Set<String> = emptySet()) = DecisionContext(
        nowEpochMs = clock.nowEpochMs(), platform = platform, locale = locale, appVersion = appVersion,
        bucketingId = bucketingId, segments = segments + ConferenceSeries.segment(conference),
    )

    /**
     * Drops every crash-guard marker written ahead of a card that hasn't drawn yet
     * ([SeriesCatalog.warmSessionHeader]), in every catalog: for when the app leaves the
     * foreground, so a process ended there blocks no design that never drew.
     */
    suspend fun releaseWarmGuards() {
        catalogs.values.forEach { it.resources.releaseWarmGuards() }
    }

    /** Whether an `open-url` may go to [url]: https only, by the host it really reaches (Livery's own parser). */
    fun allowsUrl(url: String): Boolean = urlAllowed(url, urlAllowlist)

    /**
     * One series' catalog and everything planned from it. One per series for the app's life, compared
     * by identity; composables follow it through its flows. [Stable] so Compose decides that when it
     * compiles: since Livery 0.37 (TemplateRepository.crashGuard) the compiler left this inner
     * class without the `$stable` field it then read at run time (NoSuchFieldError).
     */
    @Stable
    inner class SeriesCatalog(val series: String, val repository: TemplateRepository) {
        /**
         * The catalog's experiments, assigned on the device (the same arm on every platform for the
         * same [bucketingId]). Every slot event goes through [Experiments.sink], which adds the
         * arm's exposure the first time it draws.
         */
        val experiments = Experiments(
            manifest = {
                val m = repository.current()
                val forced = dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions.forcedSeason
                if (m == null || forced == null) m else {
                    val (matched, rest) = m.experiments.partition { e ->
                        e.id.startsWith(forced, ignoreCase = true) ||
                            e.arms.any { it.theme.equals(forced, ignoreCase = true) || it.variants.values.any { v -> v.equals(forced, ignoreCase = true) } }
                    }
                    if (matched.isEmpty()) m
                    else m.copy(experiments = matched.map { it.copy(startEpochMs = null, endEpochMs = null) } + rest)
                }
            },
            context = { context(conference = series) },
            assigner = LocalBucketing,
            events = eventsFor(conference = null),
        )

        /** The serial of the catalog revision last read ([readSerial]): which publish the slots draw from. */
        @Volatile private var serial: Long? = null

        /**
         * Notes the current revision's serial for [eventsFor]: on [warm], and as a slot plans (so
         * before it reports what it drew). Livery reads the manifest only from a coroutine.
         */
        suspend fun readSerial() {
            serial = repository.current()?.serial ?: serial
        }

        /**
         * Events tagged with where they happened: this catalog, its [serial] (a design's version is
         * its catalog's publish, beside the event's own `template` hash) and the [conference].
         */
        fun eventsFor(conference: String?): EventSink = EventSink { e ->
            events.emit(e, buildMap {
                put(LiveryEvents.CATALOG, series)
                serial?.let { put(LiveryEvents.SERIAL, it) }
                conference?.let { put(LiveryEvents.CONFERENCE, it) }
            })
        }
        val planner = SlotPlanner(repository, experiments.sink, clock, experiments)

        private val store = stores(series)
        private val rules = LocalRulesDecider({ repository.current() }, store?.let { KeyValueFrequencyStore(it) } ?: MemoryFrequencyStore(), LocalBucketing)
        private val answers = ProjectedAnswers()
        private val optional = ConcurrentHashMap<String, OptionalSlots>()

        /**
         * What [conference]'s screens show in their optional places. What was shown how often is
         * kept in [stores], so a limit of three times holds between launches.
         */
        fun optionalSlots(conference: String): OptionalSlots = optional.getOrPut(conference) {
            OptionalSlots(
                repository, rules, placementServer(conference), answers, planner, clock,
                context = { context(conference) },
                query = { contract ->
                    TemplateQuery(contract, capabilities, tags = mapOf(ConferenceSeries.TAG to series), facts = conferenceFacts(conference))
                },
                store = store?.let { ConferenceStore(it, conference) },
            )
        }

        val imageResolver: ImageResolver? = images(repository)

        /**
         * The series' prepared documents, fonts, images and slot answers, shared by every slot of
         * it: a session list is many cards of a few templates, so only a template's first card (or
         * none, after [warm]) does any work before it draws. Each slot has a host of its own (its
         * actions are its own), all over these resources.
         */
        val resources = LiveryResources(repository, imageResolver)

        /**
         * Gets every template this series' slots can draw ready before its screens show, with
         * Livery's [LiveryResources.warmCatalog]: for each of [WarmContracts] (the agenda's
         * sessions, breaks and headers, the session and speaker pages' headers), the series'
         * design and every design made for one talk, track or format
         * ([SlotPlanner.prepareTagged]), each prepared with its fonts. A card scrolled in, or a page
         * opened for the first time, then plans from memory ([planNow]) and draws its own design
         * on its first frame, a keynote's included. Also reads the theme packs [planNow] binds.
         * Run on every catalog revision; [awaitWarm] waits for it.
         */
        suspend fun warm(): Unit = coroutineScope {
            val revision = repository.revision.value
            val conference = warmConference
            readSerial()
            val themes = async {
                try {
                    mapOf(true to theme(true)(), false to theme(false)())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            val warmed = try {
                // Which optional places have something, before a screen asks: an empty one takes no room.
                conference?.let { optionalSlots(it).prepare() }
                // With the conference's facts too: a design made for it is the one its slots draw.
                val slots = WarmContracts.map { it to null } +
                    // A tablet opens on the schedule grid.
                    if (deviceFacts[ConferenceSeries.FORM_FACT] == ConferenceSeries.TABLET) GridCardSizes.map { ScheduleCardContract to it } else emptyList()
                resources.warmCatalog(planner, slots.flatMap { (contract, size) ->
                    listOfNotNull(conference?.let { query(contract, conference = it, size = size) }, query(contract, size = size))
                })
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A template that can't be read now is planned and prepared by its first card instead.
                false
            }
            themes.await()?.let { packs -> if (revision >= warmThemes.revision) warmThemes = WarmThemes(revision, packs) }
            if (warmed && revision > warmedRevision) {
                warmedRevision = revision
                warmedConference = conference
                warmedRevisions.value = revision
            }
        }

        /**
         * The conference whose screens [warm] prepares designs for, beside the catalog's designs
         * for everyone: the one last shown ([awaitWarm], [watchDesigns]). A catalog is shared by
         * every conference of its series (the base one by most).
         */
        @Volatile private var warmConference: String? = null
        @Volatile private var warmedConference: String? = null

        /**
         * Waits until the catalog's current revision is warm ([warm]), warming it if no screen has
         * yet: what a splash screen holds for, so the first screen draws complete.
         */
        suspend fun awaitWarm(conference: String? = null) {
            if (conference != null) warmConference = conference
            if (warmedRevision == repository.revision.value && warmedConference == warmConference) return
            warm()
        }

        /** The latest catalog revision [warm] prepared every design of. */
        @Volatile private var warmedRevision = -1L

        /** [warmedRevision], to wait on: [warmSessionHeader] plans only once a revision is warm. */
        private val warmedRevisions = MutableStateFlow(-1L)

        /**
         * Readies the header [session]'s page draws, before the page opens: plans it from memory as
         * the header's slot will ([planNow]), once the catalog is warm, and
         * [preloads][LiveryResources.preload] it. Since Livery 0.38 the preload also writes the
         * design's crash-guard marker, held for [LiveryResources.warmGuardMillis]: a page opened in
         * that time draws the header's design on its first frame, instead of holding it a frame to
         * write the marker (only a design no card has drawn yet in this process waits that frame).
         * Nothing when the catalog has no header design here, or isn't warm within [WarmWaitMillis].
         */
        suspend fun warmSessionHeader(conference: String, session: SessionDetails, dark: Boolean, app: Bindings?) {
            try {
                withTimeoutOrNull(WarmWaitMillis) { warmedRevisions.first { it >= 0 && it == repository.revision.value } } ?: return
                val planned = planNow(
                    queries(SessionHeaderContract, session.designTags(), conference = conference),
                    session.toSessionHeaderCard(roomLink = true).toJson(), dark, app,
                ) ?: return
                resources.preload(planned.plan)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Only a head start: the page's header plans and prepares itself as it would have.
            }
        }

        /** The series' theme pack per mode (dark → pack), as [warm] read it for one catalog revision. */
        @Volatile private var warmThemes = WarmThemes(revision = -1, packs = emptyMap())

        /**
         * The plan [ConferenceSlot] would make, from memory ([SlotPlanner.forAppDataNow]): a card
         * scrolling into the agenda (or a session page's header) is the same kind of slot as the
         * cards before it, or one [warm] prepared, so it binds its own data to that template and
         * draws in the frame it appears, instead of Confetti's row for a frame while it plans.
         *
         * A slot whose own design isn't known yet draws the nearest less specific one that is,
         * down to the series' usual design (`lessSpecific`): the conference's look for the frames
         * its own takes, never Confetti's row. Null plans the usual way. It never suspends or
         * reads the disk; the usual plan still runs behind it and replaces it if it chose differently.
         */
        fun planNow(queries: List<TemplateQuery>, data: JsonObject, dark: Boolean, app: Bindings?): PlanResult.Ready? {
            val extra = app ?: warmThemes.takeIf { it.revision == repository.revision.value }?.packs
                ?.let { packs -> if (dark in packs) packs[dark] ?: Bindings.EMPTY else null }
                ?: return null
            return planner.forAppDataNow(queries, data, extra, lessSpecific = true)
        }

        /** The values each contract of the catalog's current revision declares, by contract ref, once read. */
        @Volatile private var declared: Pair<Long, Map<String, Set<String>>>? = null

        /**
         * [data] with only the values this catalog's version of [contract] declares. A catalog
         * downloaded before an app update knows nothing of the inputs the update added (a session's
         * photos), and Livery refuses a card with a value it doesn't know: without them the design
         * draws as it did, until the refresh.
         */
        suspend fun declared(contract: ConfettiContract, data: JsonObject): JsonObject {
            val revision = repository.revision.value
            if (declared?.first != revision) {
                val contracts = repository.current()?.contracts ?: return data
                declared = revision to contracts.associate { it.ref to it.inputs.keys + it.lists.keys }
            }
            return declaredNow(contract, data)
        }

        /** [declared] from memory: [data] as it is while the catalog hasn't been read. */
        fun declaredNow(contract: ConfettiContract, data: JsonObject): JsonObject {
            val known = declared?.second?.get(contract.ref) ?: return data
            return if (data.keys.all { it in known }) data else JsonObject(data.filterKeys { it in known })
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
                noteServed(repository.refresh())
            } catch (e: CancellationException) {
                // The slot that started it left composition mid-download (scrolled away): nothing
                // was refreshed, so let the next slot try now rather than in refreshEveryMs.
                lastRefreshEpochMs = Long.MIN_VALUE / 2
                throw e
            } catch (_: Exception) {
                // Offline or a bad catalog: the bundled or cached one keeps drawing until next time.
            }
        }

        /**
         * Asks the server for a newer catalog now, whenever it last asked (the developer setting's
         * force refresh). What it says, in a few words: [RefreshResult]'s.
         */
        suspend fun refreshNow(): String {
            if (!refresh) return "no server to refresh from"
            refreshLock.withLock { lastRefreshEpochMs = clock.nowEpochMs() }
            return try {
                when (val result = repository.refresh(force = true).also(::noteServed)) {
                    is RefreshResult.Updated -> "updated (serial ${result.serial})"
                    RefreshResult.Unchanged -> "up to date (serial ${repository.current()?.serial ?: 0})"
                    is RefreshResult.Skipped -> "skipped: ${result.reason}"
                    is RefreshResult.Failed -> "failed: ${result.reason}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "failed: ${e.message ?: e::class.simpleName}"
            }
        }

        /**
         * Whether the server has served this catalog: its last refresh found a manifest there (new,
         * unchanged or recently fetched) rather than failing (a 404: nothing published there).
         * Snapshot state. A pull request's preview draws only the series its review published.
         */
        var served by mutableStateOf(false)
            private set

        private fun noteServed(result: RefreshResult) {
            served = result !is RefreshResult.Failed
        }

        /** The contracts this catalog has a live design for; null until [watchDesigns] reads it. */
        private var designed by mutableStateOf<Set<String>?>(null)

        /** Whether the catalog has a design for [contract]: a screen makes room for a slot only then. */
        fun hasDesign(contract: ConfettiContract): Boolean = designed?.contains(contract.ref) == true

        /** Keeps [hasDesign] current: reads the catalog now and on every new revision. */
        suspend fun watchDesigns(conference: String? = null) {
            if (conference != null) warmConference = conference
            repository.revision.collect {
                val manifest = repository.current()
                designed = manifest?.designs.orEmpty().filterNot { it.revoked }.mapTo(mutableSetOf()) { it.contract }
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

        /** The last theme read per conference (its facts can pick a pack), so a screen opened later starts in it. */
        private val lastThemes = mutableMapOf<String, LiveryThemeState>()

        fun lastTheme(conference: String): LiveryThemeState? = lastThemes[conference]

        /** Remembers [theme] for [lastTheme], unless nothing has been read yet. */
        fun keepTheme(conference: String, theme: LiveryThemeState) {
            if (theme != LiveryThemeState()) lastThemes[conference] = theme
        }

        private var appliedSeason: String? = null

        /**
         * Replans every slot when the developer setting's forced season changes. Only then:
         * [SlotPlanner.invalidate] drops what [warm] prepared, which a screen's first frame draws from.
         */
        fun applyForcedSeason(season: String?) {
            if (season == appliedSeason) return
            appliedSeason = season
            planner.invalidate()
        }

        /** Facts for [conference]: device facts combined with the conference's own facts. */
        fun conferenceFacts(conference: String): Map<String, String> = deviceFacts + ConferenceSeries.facts(conference)

        /**
         * The series' design for [contract]; with [tags], only one tagged for them too (a keynote's).
         * With [conference], its facts ([ConferenceSeries.facts]): a design made for that
         * conference (its audience matches) is picked ahead of the one for everyone. With [size], the
         * template made for a slot that big, where a design has one per size.
         */
        fun query(contract: ConfettiContract, tags: Map<String, String> = emptyMap(), conference: String? = null, size: DpSize? = null) =
            TemplateQuery(
                contract.ref, capabilities, widthDp = size?.width?.value?.toInt(), heightDp = size?.height?.value?.toInt(), tags = mapOf(ConferenceSeries.TAG to series) + tags, minor = contract.minor,
                facts = deviceFacts + conference?.let(ConferenceSeries::facts).orEmpty(),
            )

        /**
         * A query per tag set in [specific], most specific first, then the series' own unless
         * [seriesDefault] is false (a watch: the phone's design is no fallback there).
         */
        fun queries(contract: ConfettiContract, specific: List<Map<String, String>>, seriesDefault: Boolean = true, conference: String? = null, size: DpSize? = null) =
            specific.map { query(contract, it, conference, size) } + if (seriesDefault) listOf(query(contract, conference = conference, size = size)) else emptyList()

        /**
         * One slot's events, for [conference] ([eventsFor]), each tagged `exp_sdui=livery`: the arm
         * Firebase assigned this conference. An `Impression` reports a catalog experiment's
         * exposure once, as [Experiments.sink] does.
         */
        fun slotEvents(conference: String): EventSink {
            val out = eventsFor(conference)
            return EventSink { tagged ->
                val e = tagged.copy(experiments = tagged.experiments + (SduiExperiment.ID to SduiExperiment.LIVERY))
                out.emit(e)
                if (e.type == TemplateEvent.Type.Impression) {
                    for ((experiment, arm) in e.experiments) experiments.exposed(experiment, arm, e.atEpochMs, e.placement, e.designId)
                }
            }
        }
    }

    companion object {
        /**
         * The app's own player: rc-players' Compose player (rc-player-compose, through Livery's
         * LiverySlot), at level 7, which plays Remote Compose particle systems (ParticlesCreate and
         * the impulses that seed them) and the experimental operations (a flow row) on every API
         * level the app runs on.
         */
        val InApp = PlayerCapabilities(Surfaces.IN_APP, maxRcApiLevel = 7, profiles = setOf("androidx", "experimental"), features = setOf(PARTICLES))

        /** Livery's feature for a document with a particle system, as its publisher marks it. */
        const val PARTICLES = "particles"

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
     * The slot's size, where the screen sets it (a session in the schedule grid): it picks the
     * design's template for that size. The slot then stays empty while it plans, as [modifier]
     * already holds its place, rather than draw Confetti's card for a frame.
     */
    size: DpSize? = null,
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
    val queries = remember(catalog, contract, specific, seriesDefault, conference, size) { catalog.queries(contract, specific, seriesDefault, conference, size) }
    val host = rememberHost(styling, catalog, conference, actions)
    val colors = rememberSlotColors()
    // When this conference has no template for the slot, the composable draws, still tracked.
    val native = remember(catalog, contract, conference) { nativeTracker(styling, catalog.slotEvents(conference), contract) }
    // Re-planned when the data or the colours change, and on a refreshed catalog (LiverySlot
    // watches the repository's revision): a mode switch or a new wallpaper recolours live.
    // slotId: a card scrolled away and back draws its last answer at once, not Confetti's row first.
    // planNow: a card new to the screen (scrolled in, a page opened) draws the template the slots
    // like it chose, with its own data, on its first frame; Confetti's row only before any did.
    // identity: the same item with new data (bookmarked, expanded) keeps its card on screen until the
    // new answer is ready, never Confetti's in between.
    val key = listOf(json, colors, specific, size)
    LiverySlot(key = key, host = host, modifier = modifier, slotId = contract.ref, identity = identity ?: key, planNow = {
        catalog.planNow(queries, catalog.declaredNow(contract, json), colors.dark, colors.app)
    }, fallback = { reason ->
        // Nothing to draw (the header): nothing to see, so no impression either.
        val draw = fallback ?: return@LiverySlot
        if (reason == null && size != null) return@LiverySlot
        // A reason means there's no template here, so Confetti's row is what the user sees: its
        // impression counts, once per item, as the native arm's does. None (still planning) is
        // the brief placeholder before a template arrives, and isn't counted.
        if (reason != null) {
            LaunchedEffect(contract, identity) {
                catalog.slotEvents(conference).emit(TemplateEvent(
                    TemplateEvent.Type.Impression, styling.clock.nowEpochMs(), designId = SduiExperiment.NATIVE_DESIGN, detail = contract.ref,
                ))
            }
        }
        draw(native)
    }) {
        catalog.readSerial()
        catalog.planner.forAppData(queries, catalog.declared(contract, json), extra = colors.app ?: catalog.theme(colors.dark)() ?: Bindings.EMPTY)
    }
}

/**
 * A slot of a UI the assistant's model wrote: [contract] drawn from [data], which the app filled, in
 * the exact [template] (a SHA-256) or the [design] the model named, or else the one the conference's
 * own slots draw. [onAction] gets every action of the contract, by name.
 */
@Composable
internal fun AssistantSlot(
    styling: LiveryStyling,
    catalog: LiveryStyling.SeriesCatalog,
    conference: String,
    contract: ConfettiContract,
    data: JsonObject,
    identity: Any,
    design: String?,
    variant: String?,
    template: String?,
    /** The template for when the catalog picks none by itself: one it only fetches once something needs it. */
    usual: String?,
    onAction: (action: Action, args: Map<String, String>) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val currentOnAction by rememberUpdatedState(onAction)
    val actions: ActionHandlers = remember(contract) {
        contract.actions.values.associateWith { action -> { args -> currentOnAction(action, args) } }
    }
    val host = rememberHost(styling, catalog, conference, actions)
    val colors = rememberSlotColors()
    val named = Triple(design, variant, template)
    LiverySlot(key = Triple(data, colors, named), host = host, modifier = modifier, identity = identity to named) {
        catalog.readSerial()
        val extra = colors.app ?: catalog.theme(colors.dark)() ?: Bindings.EMPTY
        val query = catalog.query(contract, conference = conference)
        suspend fun exactly(sha256: String): PlanResult? {
            val loaded = catalog.repository.ensure(TemplateRef(sha256 = sha256), query) ?: return null
            val published = loaded.contract ?: return null
            val bound = ContractBinder.bind(published, data) as? BindResult.Ok ?: return null
            return PlanResult.Ready(RenderPlan(loaded, published, bound.bindings + extra))
        }
        template?.let { exactly(it) }?.let { return@LiverySlot it }
        val preferred = when {
            design != null -> query.copy(designId = design)
            variant != null -> query.copy(variant = variant)
            else -> null
        }
        val planned = catalog.planner.forAppData(listOfNotNull(preferred, query), data, extra)
        if (planned is PlanResult.Ready) planned else usual?.let { exactly(it) } ?: planned
    }
}

/** The contracts [LiveryStyling.SeriesCatalog.warm] prepares: every app-data slot a phone screen opens with, and the chat's. */
private val WarmContracts = listOf(
    SessionContract, BreakContract, ConferenceContract, SectionContract, TitleContract,
    SpeakerContract, SessionHeaderContract, SpeakerHeaderContract, ChatItemContract,
)

/** A talk's, a short talk's and a lightning talk's card in the schedule grid: one size for each template a design has. */
private val GridCardSizes =
    listOf(DpSize(276.dp, 156.dp), DpSize(276.dp, 76.dp), DpSize(276.dp, 36.dp), DpSize(276.dp, 16.dp))

/** Every slot a preview can draw, on any device: a phone's grid cards too, which [LiveryStyling.SeriesCatalog.warm] leaves out. */
internal fun previewQueries(catalog: LiveryStyling.SeriesCatalog, conference: String): List<TemplateQuery> =
    (WarmContracts.map { it to null } + GridCardSizes.map { ScheduleCardContract to it })
        .map { (contract, size) -> catalog.query(contract, conference = conference, size = size) }

/** The series' theme packs [LiveryStyling.SeriesCatalog.warm] read for one catalog revision. */

private fun nativeTracker(
    styling: LiveryStyling,
    events: EventSink,
    contract: ConfettiContract,
): SlotTracker = SlotTracker { action, args ->
    require(contract.actions[action.name] === action) { "${action.name} is not an action of ${contract.ref}" }
    // Only an argument the contract declares reaches analytics, as with a template (PROTOCOL §7).
    events.emit(TemplateEvent(
        TemplateEvent.Type.Action, styling.clock.nowEpochMs(), designId = SduiExperiment.NATIVE_DESIGN,
        action = action.name, detail = contract.ref, args = args.filterKeys { it == action.arg },
    ))
}

/**
 * An optional place of a screen (`home.feed`, `session.footer`, `speaker.footer`): nothing, what the
 * catalog's rules put there, or, where they say the server may have a card, the server's answer
 * (Livery's [OptionalSlots]). Empty once dismissed.
 */
@Composable
internal fun rememberLiveryPromo(
    styling: LiveryStyling,
    catalog: LiveryStyling.SeriesCatalog,
    placement: String,
    conference: String,
    params: Map<String, String>,
): Promo {
    LaunchedEffect(catalog) { catalog.refreshIfDue() }
    val slot = rememberOptionalSlot(catalog.optionalSlots(conference), placement, params)
    // The card dismissed, by its id: the next one still shows.
    val dismissed = rememberSaveable(placement, conference, params.toString()) { mutableStateOf<String?>(null) }
    return remember(styling, catalog, conference, slot, dismissed) { LiveryPromo(styling, catalog, conference, slot, dismissed) }
}

@Stable
private class LiveryPromo(
    private val styling: LiveryStyling,
    private val catalog: LiveryStyling.SeriesCatalog,
    private val conference: String,
    private val slot: OptionalSlotState,
    dismissed: MutableState<String?>,
) : Promo {
    private var dismissed by dismissed

    private val shownId: String?
        get() = when (val shown = slot.shown) {
            SlotShown.Nothing -> null
            is SlotShown.Local -> shown.decision.decisionId
            is SlotShown.Answered -> shown.answer.id
        }

    override val isEmpty: Boolean get() = slot.isEmpty || shownId == dismissed

    @Composable
    override fun Content(modifier: Modifier) {
        if (isEmpty) return
        val uriHandler = LocalUriHandler.current
        val host = rememberHost(styling, catalog, conference, mapOf(
            PromoContract.ctaAction to { args -> args["url"]?.let(uriHandler::openUri) },
            PromoContract.dismiss to { _ -> dismissed = shownId },
        ), optional = true)
        val colors = rememberSlotColors()
        val pack = catalog.rememberThemePack(colors.dark)
        LiveryOptionalSlot(slot, host, modifier, theme = colors.app ?: pack ?: Bindings.EMPTY)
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
    "app:open-chat-item", "app:toggle-chat-item",
    "open-url", "dismiss",
)

@Composable
private fun rememberHost(styling: LiveryStyling, catalog: LiveryStyling.SeriesCatalog, conference: String, actions: ActionHandlers, optional: Boolean = false): LiveryHost {
    // The latest handlers, so a recomposition with new lambdas never rebuilds the host.
    val current by rememberUpdatedState(actions)
    return remember(styling, catalog, conference, optional) {
        // An optional place's impressions count for its rules' limits too.
        val events = catalog.slotEvents(conference).let { if (optional) catalog.optionalSlots(conference).events(it, styling.scope) else it }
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
            failurePolicy = styling.failurePolicy,
        )
    }
}

/** [store], with the answers of each conference of a series apart. */
private class ConferenceStore(private val store: KeyValueStore, private val conference: String) : KeyValueStore {
    override suspend fun get(key: String) = store.get("$key.$conference")
    override suspend fun put(key: String, value: String) = store.put("$key.$conference", value)
    override suspend fun remove(key: String) = store.remove("$key.$conference")
}

/** The series' theme pack per mode (dark → pack), read at one catalog [revision]. */
private class WarmThemes(val revision: Long, val packs: Map<Boolean, Bindings?>)

/** How long [LiveryStyling.SeriesCatalog.warmSessionHeader] waits for the catalog to warm. */
private const val WarmWaitMillis = 30_000L

/**
 * Readies [session]'s page header while its card is on screen ([LiveryStyling.SeriesCatalog.warmSessionHeader]),
 * and returns a call to ready it again, for the card's tap: the head start the first opening of a
 * session page needs to draw its header's design on its first frame.
 */
@Composable
internal fun rememberSessionHeaderWarmer(styling: LiveryStyling, conference: String, session: SessionDetails): () -> Unit {
    val catalog = styling.catalog(conference)
    val colors = rememberSlotColors()
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(session)
    LaunchedEffect(catalog, conference, session.id, colors) {
        catalog?.warmSessionHeader(conference, current, colors.dark, colors.app)
    }
    return remember(catalog, conference, colors, scope) {
        { catalog?.let { scope.launch { it.warmSessionHeader(conference, current, colors.dark, colors.app) } }; Unit }
    }
}
