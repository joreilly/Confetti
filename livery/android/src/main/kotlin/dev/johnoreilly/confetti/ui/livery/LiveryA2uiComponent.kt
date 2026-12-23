package dev.johnoreilly.confetti.ui.livery

import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.a2ui.compose.runtime.DynamicA2uiProperty
import androidx.a2ui.compose.runtime.StaticA2uiProperty
import androidx.a2ui.compose.ui.A2uiComponent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.johnoreilly.confetti.livery.ConfettiContract
import ee.schimke.livery.a2ui.A2uiPropertySpec
import ee.schimke.livery.a2ui.LiveryA2ui
import ee.schimke.livery.protocol.Contract
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One Livery contract as an A2UI component, for AndroidX's A2UI renderer: its inputs are the
 * component's properties, and it draws in the conference's design for the contract, or the design or
 * template the model named.
 *
 * What the component is, its schema included, comes from Livery (`livery-a2ui`). Livery's own renderer
 * for Android (`livery-a2ui-compose`) isn't published yet, and once it is, it can replace this.
 */
internal class LiveryA2uiComponent(
    private val styling: LiveryStyling,
    private val catalog: LiveryStyling.SeriesCatalog,
    private val conference: String,
    private val contract: ConfettiContract,
    /** [contract] as the catalog has it. */
    published: Contract,
    /** The template to draw when the catalog picks none by itself. */
    private val usual: String?,
) : A2uiComponent {
    private val spec = LiveryA2ui.component(published)
    override val name: String = spec.name
    override val description: String = spec.description

    private val inputs: Map<String, DynamicA2uiProperty<out Any>> =
        spec.properties.filter { it.key in published.inputs || it.key in published.lists }.associate { it.key to dynamic(it) }
    private val design = static(LiveryA2ui.DESIGN)
    private val variant = static(LiveryA2ui.VARIANT)
    private val template: StaticA2uiProperty<Any> = A2uiProperty.any(
        LiveryA2ui.TEMPLATE,
        description = "Usually left out: the app picks the conference's own design. To draw one exact template, copy its " +
            "{\"sha256\", \"url\"} from the list of templates.",
    )
    private val actions: Map<String, StaticA2uiProperty<Map<String, Any?>>> =
        property(LiveryA2ui.ACTIONS).properties.associate { it.key to A2uiProperty.action(it.key, description = it.description) }
    private val actionsProperty: StaticA2uiProperty<A2uiComponentProperties> = A2uiProperty.nested(
        LiveryA2ui.ACTIONS,
        properties = actions.values.toList(),
        description = "Leave out: the app opens the session's or speaker's page. Set one to do something else with that tap.",
        isAdditionalPropertiesAllowed = false,
    )

    override val properties: List<A2uiProperty<*>> =
        inputs.values + listOf(design, variant, actionsProperty, template)

    private fun property(key: String): A2uiPropertySpec = spec.properties.first { it.key == key }

    private fun static(key: String): StaticA2uiProperty<String> = A2uiProperty.string(key, description = property(key).description)

    private fun dynamic(p: A2uiPropertySpec): DynamicA2uiProperty<out Any> = when (p.kind) {
        A2uiPropertySpec.Kind.DynamicString -> A2uiProperty.dynamicString(p.key, p.required, p.description)
        A2uiPropertySpec.Kind.DynamicNumber -> A2uiProperty.dynamicNumber(p.key, p.required, p.description)
        A2uiPropertySpec.Kind.DynamicBoolean -> A2uiProperty.dynamicBoolean(p.key, p.required, p.description)
        else -> A2uiProperty.dynamicValue(p.key, p.required, p.description)
    }

    @Composable
    override fun A2uiComponentScope.isReady(properties: A2uiComponentProperties): Boolean = true

    @Composable
    override fun A2uiComponentScope.Content(properties: A2uiComponentProperties, modifier: Modifier) {
        val scope = this
        val resolved = LinkedHashMap<String, Any?>()
        for ((key, property) in inputs) resolved[key] = properties.bind(property)
        val keys = contract.inputs.keys + contract.lists.keys
        val data = JsonObject(resolved.mapNotNull { (key, value) -> value?.takeIf { key in keys }?.let { key to LiveryA2ui.toJson(it) } }.toMap())
        val wired = properties[actionsProperty]
        AssistantSlot(
            styling = styling,
            catalog = catalog,
            conference = conference,
            contract = contract,
            data = data,
            // The same card while its data changes: what a tap opens in place keeps it on screen.
            identity = JsonObject(data.filterKeys { it == "title" || it == "name" || it == "headline" }),
            design = properties[design],
            variant = properties[variant],
            template = templateHash(properties),
            usual = usual,
            onAction = { action, args ->
                val declared = args.filterKeys { it == action.arg }
                wired?.let { it[actions.getValue(action.name)] }?.let { scope.dispatchAction(LiveryA2ui.eventPayload(it, declared).action) }
            },
            modifier = modifier,
        )
    }

    private fun templateHash(properties: A2uiComponentProperties): String? {
        if (template !in properties) return null
        val named = LiveryA2ui.toJson(properties[template]) as? JsonObject ?: return null
        return (named["sha256"] as? JsonPrimitive)?.contentOrNull
            ?: (named["url"] as? JsonPrimitive)?.contentOrNull?.substringAfterLast('/')?.removeSuffix(".rc")
    }
}
