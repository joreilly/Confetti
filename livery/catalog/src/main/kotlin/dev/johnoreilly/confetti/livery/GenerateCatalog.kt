package dev.johnoreilly.confetti.livery

import ee.schimke.composeai.rcwidget.RcWearContainer
import okio.ByteString.Companion.toByteString
import ee.schimke.livery.compose.material3.toLiveryTheme
import ee.schimke.livery.protocol.ThemeRoles
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo
import ee.schimke.composeai.rccreation.compose.capture.RemoteDensity
import ee.schimke.composeai.rccreation.compose.capture.RemoteDensityBehavior
import ee.schimke.composeai.rccreation.compose.capture.captureCommonRemoteDocument
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import ee.schimke.composeai.rcplayer.protocol.RcBitmapData
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcHeader
import ee.schimke.composeai.rcplayer.protocol.RcHeaderValue
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import ee.schimke.composeai.rcplayer.compose.RcImageLoader
import ee.schimke.composeai.rcplayer.compose.RcFontVariations
import ee.schimke.composeai.rcplayer.compose.RcTypefaceLoader
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import ee.schimke.livery.client.BindResult
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.ContractBinder
import com.materialkolor.dynamicColorScheme
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.NamedValue
import ee.schimke.livery.render.RenderSpec
import ee.schimke.livery.render.TemplateRenderer
import ee.schimke.livery.protocol.PlacementRule
import ee.schimke.livery.protocol.ThemePack
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put
import java.io.File

@OptIn(ExperimentalSerializationApi::class)
private val json = Json { prettyPrint = true; prettyPrintIndent = "  "; ignoreUnknownKeys = true }

class CapturedTemplate(
    val design: DesignDef, val template: TemplateDef, val bytes: ByteArray,
    val reads: Set<String>, val emits: Set<String>, val fonts: Set<String>,
)

/** Captures one template to Remote Compose bytes on the JVM, recording what it read and emitted. */
fun capture(design: DesignDef, template: TemplateDef): CapturedTemplate = runBlocking {
    val scope = TemplateScope(design.contract, design.brand)
    val bytes = captureCommonRemoteDocument(
        // A widget's player is API level 7, which has no density behaviour: its document is laid
        // out at 160 dpi (a dp is a pixel), as Livery's own widget captures are.
        creationDisplayInfo = if (template.isWidget) {
            RemoteCreationDisplayInfo(width = template.widthDp, height = template.heightDp, densityDpi = 160)
        } else {
            RemoteCreationDisplayInfo(
                width = template.widthDp, height = template.heightDp, densityDpi = 160,
                densityBehavior = RemoteDensityBehavior.Dp,
            )
        },
        // The host's density as an expression, not the capture's constant: any dp a design turns
        // into pixels (RemoteDp.toPx) is converted on the device that plays it.
        remoteDensity = RemoteDensity.Host,
        // Written in what the target's player reads: Glance Wear's or a launcher's allow-list.
        profile = template.captureProfile,
    ) {
        CompositionLocalProvider(LocalTemplateScope provides scope) { template.content() }
    }
    CapturedTemplate(design, template, bytes, scope.reads, scope.emits, scope.fonts)
}

/** The contract as Livery reads it, so binding here is exactly what the device does. */
fun ConfettiContract.toLivery(): Contract = json.decodeFromJsonElement(toJson())

fun bind(contract: ConfettiContract, data: JsonObject): Bindings =
    when (val r = ContractBinder.bind(contract.toLivery(), data)) {
        is BindResult.Ok -> r.bindings
        is BindResult.Invalid -> error("${contract.ref}: ${r.problems.joinToString { "${it.name}: ${it.message}" }}")
    }

/** Renders a captured template with its design's example data (and a theme pack's values) to PNG. */
fun render(
    captured: CapturedTemplate, data: JsonObject, theme: Bindings = Bindings.EMPTY, dark: Boolean = true,
    /** Another size than the capture's (a watch's container), with the values its host writes in. */
    widthDp: Int = captured.template.widthDp, heightDp: Int = captured.template.heightDp, host: Bindings = Bindings.EMPTY,
    fontScale: Float = 1f,
): ByteArray {
    val spec = RenderSpec(widthDp, heightDp, density = 2f, dark = dark, fontScale = fontScale)
    val bytes = if (captured.template.isWearWidget) {
        // Glance supplies a header with the actual host dimensions in pixels. Match it here
        // so the window size seen by the player agrees with the preview canvas.
        val doc = RcDocumentCodec.decode(captured.bytes, RcWireLimits())
        val header = doc.header.copy(properties = doc.header.properties.map { property ->
            when (property.key) {
                RcHeader.DOC_WIDTH -> property.copy(value = RcHeaderValue.IntValue(spec.widthPx))
                RcHeader.DOC_HEIGHT -> property.copy(value = RcHeaderValue.IntValue(spec.heightPx))
                else -> property
            }
        })
        RcDocumentCodec.encode(doc.copy(header = header))
    } else captured.bytes
    return TemplateRenderer.png(
        template = bytes.toByteString(),
        bindings = bind(captured.design.contract, data) + theme + host,
        spec = spec,
        images = PreviewImages,
        typefaces = CatalogFonts.forSeries(captured.design.brand.series),
    ).toByteArray()
}

/** Where the catalogs live when run from the repository root or from this module (tests). */
fun catalogsRoot(): File = listOf(File("catalogs"), File("livery/catalog/catalogs")).first { it.isDirectory }.absoluteFile

/**
 * The series catalogs' own font files (`catalogs/<series>/fonts/`), so renders draw the face a
 * device would download with the template rather than the JVM's default.
 */
object CatalogFonts {
    private val cache = mutableMapOf<String, RcTypefaceLoader>()

    fun forSeries(series: String, root: File = catalogsRoot()): RcTypefaceLoader = cache.getOrPut(series) {
        val dir = root.resolve("$series/fonts")
        val files = dir.resolve("fonts.json").takeIf { it.isFile }
            ?.let(::readFonts).orEmpty()
        val families = files.groupBy { it.family }.mapValues { (_, faces) ->
            FontFamily(faces.map { Font(dir.resolve(it.file), FontWeight(it.weight)) })
        }
        object : RcTypefaceLoader {
            override val families: Set<String> get() = families.keys + RcTypefaceLoader.Default.families
            override fun typeface(family: String, variations: RcFontVariations?): FontFamily? =
                // The player asks in lower case ("space mono"), as LiveryTypefaceLoader allows for.
                families.entries.firstOrNull { it.key.equals(family, ignoreCase = true) }?.value
                    ?: RcTypefaceLoader.Default.typeface(family, variations)
        }
    }
}

/** One entry of a catalog's `fonts/fonts.json` (this module has no serialization plugin). */
private data class FontFileJson(val file: String, val family: String, val weight: Int)

private fun readFonts(file: File): List<FontFileJson> =
    json.parseToJsonElement(file.readText()).jsonArray.map { e ->
        val o = e.jsonObject
        FontFileJson(o.getValue("file").jsonPrimitive.content, o.getValue("family").jsonPrimitive.content, o["weight"]?.jsonPrimitive?.int ?: 400)
    }

/** Every image a preview asks for is the same placeholder avatar: renders never touch the network. */
internal object PreviewImages : RcImageLoader {
    const val BACKGROUND = 0xFF5B6B7F
    const val FOREGROUND = 0xFFE8EDF3

    private val avatar by lazy {
        val bitmap = ImageBitmap(160, 160)
        Canvas(bitmap).apply {
            drawRect(0f, 0f, 160f, 160f, Paint().apply { color = Color(BACKGROUND) })
            drawCircle(Offset(80f, 62f), 30f, Paint().apply { color = Color(FOREGROUND) })
            drawCircle(Offset(80f, 160f), 58f, Paint().apply { color = Color(FOREGROUND) })
        }
        bitmap
    }
    override suspend fun load(bitmap: RcBitmapData): ImageBitmap = avatar
}

/** The contract checks Livery's publisher doesn't do because it can't see Kotlin. */
fun checkContracts(captured: List<CapturedTemplate>, catalog: File, brand: ConferenceBrand): List<String> {
    val problems = mutableListOf<String>()
    // Every example binds through the same gate the device uses.
    AllContracts.forEach { c -> c.examples.forEach { (name, data) -> runCatching { bind(c, c.data(data)) }.onFailure { problems += "example $name: ${it.message}" } } }
    // Every design emits every action of its contract somewhere, and reads every required input.
    captured.groupBy { it.design }.forEach { (design, templates) ->
        val emitted = templates.flatMap { it.emits }.toSet()
        design.contract.actions.keys.filterNot { it in emitted }.forEach { problems += "${design.id}: never emits ${design.contract.ref} action '$it'" }
        templates.filter { it.template.name.startsWith("in-app") }.forEach { t ->
            design.contract.inputs.values.filter { it.required && it.name !in t.reads }
                .forEach { problems += "${design.id}/in-app: doesn't show required input '${it.name}'" }
        }
    }
    // Each template names its brand's font, and the catalog ships that font.
    val shipped = catalog.resolve("fonts/fonts.json").takeIf { it.isFile }
        ?.let(::readFonts)?.map { it.family }?.toSet().orEmpty()
    captured.forEach { t ->
        (t.fonts - shipped).filterNot { it.startsWith("system:") || it.startsWith("google:") }
            .forEach { problems += "${t.design.id}/${t.template.name}: font '$it' isn't in ${brand.series}/fonts/fonts.json" }
    }
    // Theme packs only set Material 3 theme roles (colours, shapes, fonts).
    val roles = (ThemeRoles.MATERIAL3 + ThemeRoles.SHAPES + ThemeRoles.FONTS).toSet()
    catalog.resolve("themes").listFiles { f -> f.extension == "json" }.orEmpty().forEach { f ->
        val pack = json.decodeFromString<ThemePack>(f.readText())
        pack.values.keys.filterNot { it in roles }.forEach { problems += "themes/${f.name}: '$it' is not a theme role" }
    }
    // Placements name a design that exists and carry data its contract accepts.
    catalog.resolve("placements").listFiles { f -> f.extension == "json" }.orEmpty().forEach { f ->
        val rule = json.decodeFromString<PlacementRule>(f.readText())
        val design = AllDesigns.find { it.id == rule.template.designId && it.brand.series == brand.series }
        if (design == null) problems += "${brand.series}/placements/${f.name}: no ${brand.series} design ${rule.template.designId}"
        else runCatching { bind(design.contract, rule.data) }.onFailure { problems += "placements/${f.name}: ${it.message}" }
    }
    return problems
}

private fun JsonElement.pretty() = json.encodeToString(JsonElement.serializer(), this) + "\n"

/**
 * Builds each conference's catalog source tree, `<out>/<series>/`, as `livery build` reads it: the
 * hand-edited data from `<source>/<series>/` (themes/, placements/, experiments/, fonts/: what an
 * admin's agent changes most), plus what the Kotlin generates: catalog.json, contracts/ from
 * Contracts.kt, and per design design.json, <template>.rc and <template>.json.
 *
 * The designs' source is the Kotlin. A `.rc` is build output (this, into `build/`) or lives on the
 * `livery-templates` branch the workflow publishes; it is never committed. Renders go to [renders].
 *
 * One catalog per series: each is published to its own URL and bundled as its own copy, so one
 * conference's change never ships, or breaks, another's.
 *
 * Arguments: `<source> <out> [renders]`.
 */
fun main(args: Array<String>) {
    val source = File(args.getOrElse(0) { "livery/catalog/catalogs" })
    val out = File(args.getOrElse(1) { "livery/catalog/build/livery/captured" })
    val renders = args.getOrNull(2)?.let(::File)
    for (brand in AllBrands) {
        val catalog = out.resolve(brand.series)
        catalog.deleteRecursively()
        source.resolve(brand.series).takeIf { it.isDirectory }?.copyRecursively(catalog)
        catalog.mkdirs()
        val captured = generate(brand, catalog)
        renders?.let { renderSeries(brand, captured, catalog, it) }
    }
    println("catalogs: ${out.absolutePath}")
    renders?.let { println("renders: ${it.absolutePath}") }
}

/** Captures [brand]'s designs into [catalog], after checking them; returns what it captured. */
fun generate(brand: ConferenceBrand, catalog: File): List<CapturedTemplate> {
    catalog.resolve("catalog.json").writeText(buildJsonObject {
        put("catalog", "confetti-${brand.series}"); put("channel", "main")
        put("ttlSeconds", 3600); put("expiresInDays", 30)
    }.pretty())
    catalog.resolve("contracts").apply { mkdirs() }.let { dir ->
        AllContracts.forEach { dir.resolve("${it.fileName}.json").writeText(it.toJson().pretty()) }
    }

    val captured = AllDesigns.filter { it.brand.series == brand.series }.flatMap { d -> d.templates.map { capture(d, it) } }
    val problems = checkContracts(captured, catalog, brand)
    if (problems.isNotEmpty()) error("Contract problems:\n  " + problems.joinToString("\n  "))

    val designsDir = catalog.resolve("designs")
    designsDir.deleteRecursively()
    captured.groupBy { it.design }.forEach { (design, templates) ->
        val dir = designsDir.resolve(design.id).apply { mkdirs() }
        dir.resolve("design.json").writeText(buildJsonObject {
            put("id", design.id); put("contract", design.contract.ref); put("title", design.title)
            put("author", "confetti"); put("variant", design.variant); put("install", design.install)
            if (!design.automatic) put("automatic", false)
            design.forkedFrom?.let { put("forkedFrom", it) }
            put("tags", buildJsonObject { put("series", design.brand.series); design.tags.forEach { (k, v) -> put(k, v) } })
            if (design.audience.isNotEmpty()) put("audience", buildJsonArray {
                add(buildJsonObject { put("match", buildJsonObject { design.audience.forEach { (k, v) -> put(k, v) } }) })
            })
            // Review-only: the pictures draw the design's own example (and `long`), not every contract example.
            put("examples", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(design.example)) })
        }.pretty())
        templates.forEach { t ->
            dir.resolve("${t.template.name}.rc").writeBytes(t.bytes)
            dir.resolve("${t.template.name}.json").writeText(buildJsonObject {
                put("target", json.parseToJsonElement(t.template.target))
                // Preserve unset animation IDs. The publisher otherwise emits a disabled animation
                // spec with ID 0 on every component, which breaks the Wear OS 7 renderer.
                if (t.template.isWearWidget) put("defaultAnimations", true)
                put("reads", buildJsonArray { t.reads.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                put("emits", buildJsonArray { t.emits.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                if (t.fonts.isNotEmpty()) put("fonts", buildJsonArray { t.fonts.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            }.pretty())
            println("${brand.series}/${design.id}/${t.template.name}.rc  ${t.bytes.size} bytes  reads=${t.reads.size} emits=${t.emits} fonts=${t.fonts}")
        }
    }
    return captured
}

private fun renderSeries(brand: ConferenceBrand, captured: List<CapturedTemplate>, catalog: File, out: File) {
    out.mkdirs()
    fun pack(id: String) = catalog.resolve("themes/$id.json").takeIf { it.isFile }
        ?.let { Bindings(json.decodeFromString<ThemePack>(it.readText()).values) } ?: error("no theme pack $id")
    captured.forEach { t ->
        val c = t.design.contract
        // A Wear widget is drawn with the series' dark pack baked in (`baked:dark`), as the watch draws it.
        val theme = if (t.template.isWearWidget) pack(ConferenceSeries.themePack(brand.series, dark = true)) else Bindings.EMPTY
        out.resolve("${t.design.id}-${t.template.name}.png").writeBytes(render(t, c.data(c.examples.getValue(t.design.example)), theme))
        // Every template, widgets and Wear included, at the contract's input limits.
        c.examples["long"]?.let { long ->
            out.resolve("${t.design.id}-${t.template.name}-long.png").writeBytes(render(t, c.data(long), theme))
        }
        // A Wear widget in each of the containers Glance Wear's own previews give (its size, padding
        // and corners), as the watch writes them in.
        if (t.template.isWearWidget) {
            val small = t.template.name == "wear-small"
            for (frame in GlanceWearFrames.filter { it.small == small }) {
                val values = frame.bindings()
                for ((suffix, example) in listOf("" to t.design.example, "-long" to "long")) {
                    val data = c.examples[example] ?: continue
                    out.resolve("${t.design.id}-${t.template.name}-${frame.name}$suffix.png").writeBytes(
                        render(t, c.data(data), theme, widthDp = frame.widthDp, heightDp = frame.heightDp, host = values),
                    )
                }
            }
        }
    }
    if (brand == Droidcon) {
        // What an admin's data-only change looks like: the same droidcon documents, recoloured by
        // a different theme pack's values (here a venue blue for droidcon Berlin), no new capture.
        val berlin = Bindings(mapOf(
            "theme.primary" to NamedValue.Color(0xFF4FC3F7), "theme.secondary" to NamedValue.Color(0xFFFFD54F),
            "theme.tertiary" to NamedValue.Color(0xFF7E57C2), "theme.onPrimary" to NamedValue.Color(0xFF0B1A2A),
        ))
        captured.filter { it.template.name == "in-app" && it.design.contract != PromoContract }.forEach { t ->
            val c = t.design.contract
            out.resolve("${t.design.id}-in-app-berlin-theme.png").writeBytes(render(t, c.data(c.examples.getValue(t.design.example)), berlin))
        }
    }
    // Light and dark: the same documents with each mode's theme pack, as the app pushes them.
    // Material 3 dynamic colour: a user's wallpaper scheme pushed as the theme roles instead of
    // the conference's, the layout unchanged. Two stand-in wallpapers, one per mode.
    val dynamic = mapOf(
        "dynamic-teal-light" to (Color(0xFF00897B) to false),
        "dynamic-rose-dark" to (Color(0xFFD81B60) to true),
    )
    captured.filter { it.template.name.startsWith("in-app") }.forEach { t ->
        val c = t.design.contract
        val data = c.data(c.examples.getValue(t.design.example))
        for (dark in listOf(false, true)) {
            val mode = if (dark) "dark" else "light"
            out.resolve("${t.design.id}-${t.template.name}-$mode.png")
                .writeBytes(render(t, data, pack(ConferenceSeries.themePack(brand.series, dark)), dark))
        }
        dynamic.forEach { (name, seed) ->
            val (color, dark) = seed
            val scheme = dynamicColorScheme(seedColor = color, isDark = dark, isAmoled = false)
            out.resolve("${t.design.id}-${t.template.name}-$name.png").writeBytes(render(t, data, scheme.toLiveryTheme(), dark))
        }
    }
}

/** A Wear widget container, as a watch's widget host reports it: the size, padding inside it, and corners. */
data class GlanceWearFrame(
    val name: String,
    val small: Boolean,
    val widthDp: Int,
    val heightDp: Int,
    val horizontalPaddingDp: Float,
    val verticalPaddingDp: Float,
    val cornerRadiusDp: Float,
) {
    fun bindings() = Bindings(mapOf(
        RcWearContainer.HORIZONTAL_PADDING to NamedValue.F(horizontalPaddingDp),
        RcWearContainer.VERTICAL_PADDING to NamedValue.F(verticalPaddingDp),
        RcWearContainer.CORNER_RADIUS to NamedValue.F(cornerRadiusDp),
    ))
}

/**
 * Glance Wear's own preview frames (`androidx.glance.wear:wear-tooling-preview` 1.0.0-alpha22,
 * `WidgetPreviewParams`): the default squircle host (a Pixel Watch) on 204 and 240 dp screens, and
 * the fully round one (a Samsung) on 216 and 240 dp. The padding is inside the size, so a round
 * 240 dp Large leaves 90×104 dp for content.
 */
val GlanceWearFrames = listOf(
    GlanceWearFrame("squircle-204", small = true, 166, 60, 8f, 8f, 26f),
    GlanceWearFrame("squircle-240", small = true, 200, 60, 8f, 8f, 26f),
    // Alpha25 changed the squircle insets. Keep older hosts above as regression cases.
    GlanceWearFrame("compact-204", small = true, 163, 44, 10f, 10f, 32f),
    GlanceWearFrame("compact-240", small = true, 195, 44, 10f, 10f, 32f),
    GlanceWearFrame("rectangle", small = true, 192, 60, 16f, 12f, 0f),
    GlanceWearFrame("round-216", small = true, 182, 54, 13f, 8f, 999f),
    GlanceWearFrame("round-240", small = true, 200, 60, 15f, 8f, 999f),
    GlanceWearFrame("squircle-204", small = false, 166, 96, 8f, 8f, 26f),
    GlanceWearFrame("squircle-240", small = false, 200, 108, 8f, 8f, 26f),
    GlanceWearFrame("compact-204", small = false, 163, 104, 10f, 10f, 32f),
    GlanceWearFrame("compact-240", small = false, 195, 104, 10f, 10f, 32f),
    GlanceWearFrame("rectangle", small = false, 168, 112, 32f, 16f, 0f),
    GlanceWearFrame("round-216", small = false, 150, 120, 29f, 16f, 999f),
    GlanceWearFrame("round-240", small = false, 160, 136, 35f, 16f, 999f),
)
