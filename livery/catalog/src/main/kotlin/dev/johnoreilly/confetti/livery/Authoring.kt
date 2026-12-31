package dev.johnoreilly.confetti.livery

import androidx.compose.ui.graphics.toArgb
import ee.schimke.livery.protocol.ThemeRoles
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.action.hostAction
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rememberNamedRemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.rememberNamedRemoteColor
import ee.schimke.composeai.rccreation.compose.state.rememberNamedRemoteInt
import ee.schimke.composeai.rccreation.compose.state.rememberNamedRemoteString
import ee.schimke.composeai.rccreation.compose.state.rememberRemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.rs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The contract a template is being captured for, and what it touched: the inputs it reads and the
 * actions it emits. Livery wants both in the template's `<target>.json` (`reads`, `emits`);
 * recording them at capture time means they can't drift from the document, and anything outside
 * the contract fails the capture.
 */
class TemplateScope(val contract: ConfettiContract, val brand: ConferenceBrand? = null) {
    val reads = linkedSetOf<String>()
    val emits = linkedSetOf<String>()
    /** Font families the document names: the sidecar's `fonts`, so their files download with it. */
    val fonts = linkedSetOf<String>()

    /** The family labels use, recorded as used. */
    fun font(): String? = brand?.fontFamily?.also { fonts += it }

    fun read(input: Input) {
        check(contract.inputs[input.name] === input) { "${input.name} is not an input of ${contract.ref}" }
        reads += input.name
    }

    /** A list's value ([ListSpec.countName], [ListSpec.valueName]), named under one of the contract's lists. */
    fun readList(list: ListSpec, value: String) {
        check(contract.lists[list.name] === list) { "${list.name} is not a list of ${contract.ref}" }
        reads += value
    }

    /** A theme role ([ThemeRoles]): Livery's, so no contract declares it, but it is still a read. */
    fun readTheme(role: String) {
        check(role in ThemeRoles.MATERIAL3) { "$role is not a Material 3 theme role" }
        reads += role
    }

    fun emit(action: Action) {
        check(contract.actions[action.name] === action) { "${action.name} is not an action of ${contract.ref}" }
        emits += action.name
    }
}

val LocalTemplateScope = staticCompositionLocalOf<TemplateScope> { error("not capturing a template") }

/**
 * A contract string input, as a `USER` named value (PROTOCOL §4.2). Its initial value is the
 * contract's default, never example data: a host pushes only the inputs it binds, so an optional
 * input the app leaves out keeps the initial value, and an example there (a ticket URL, a
 * speaker's name) would show up as real data.
 */
@Composable
fun input(input: Input): RemoteString {
    val scope = LocalTemplateScope.current
    require(input.type == InputType.String) { "${input.name} is ${input.type}" }
    scope.read(input)
    return rememberNamedRemoteString(input.name, input.default?.jsonPrimitive?.contentOrNull ?: "")
}

@Composable
fun inputBool(input: Input): RemoteBoolean {
    val scope = LocalTemplateScope.current
    require(input.type == InputType.Bool) { "${input.name} is ${input.type}" }
    scope.read(input)
    val initial = input.default?.jsonPrimitive?.booleanOrNull ?: false
    return rememberNamedRemoteBoolean(input.name, initial)
}

/**
 * A Material 3 colour role ([ThemeRoles], `theme.primary`): the host fills it from its colour
 * scheme and a theme pack can replace it; [initial] (the brand's colour) draws until one does.
 */
@Composable
fun themeColor(role: String, initial: Color): RemoteColor {
    LocalTemplateScope.current.readTheme(role)
    return rememberNamedRemoteColor(role, RemoteColor(initial.toArgb()))
}

/** A colour input, starting at its default until the host binds it. */
@Composable
fun inputColor(input: Input): RemoteColor {
    require(input.type == InputType.Color) { "${input.name} is ${input.type}" }
    LocalTemplateScope.current.read(input)
    val initial = input.default?.jsonPrimitive?.contentOrNull ?: "#00000000"
    return rememberNamedRemoteColor(input.name, RemoteColor(initial.removePrefix("#").toLong(16).toInt()))
}

/** An int input, starting at its default until the host binds it. */
@Composable
fun inputInt(input: Input): RemoteInt {
    require(input.type == InputType.Int) { "${input.name} is ${input.type}" }
    LocalTemplateScope.current.read(input)
    return rememberNamedRemoteInt(input.name, input.default?.jsonPrimitive?.intOrNull ?: 0)
}

/** How many items of [list] are bound (`<list>.count`, PROTOCOL §4.1); 0 until the host sets it. */
@Composable
fun listCount(list: ListSpec): RemoteInt {
    LocalTemplateScope.current.readList(list, list.countName)
    return rememberNamedRemoteInt(list.countName, 0)
}

/**
 * A string [field] of item [index] of [list] (`<list>.<index>.<field>`). A design unrolls a list:
 * one row per index it draws, each shown while `index < listCount(list)`.
 */
@Composable
fun listText(list: ListSpec, index: Int, field: Input): RemoteString {
    require(field.type == InputType.String) { "${field.name} is ${field.type}" }
    val name = list.valueName(index, field)
    LocalTemplateScope.current.readList(list, name)
    return rememberNamedRemoteString(name, "")
}

/**
 * An image input, drawn from `livery:value/<input>` (PROTOCOL §6.1); the client resolves it.
 *
 * [drawnDp] is the largest side the design draws it at. The client keeps the picture no larger in
 * memory than it needs for that: a speaker's 400 × 400 photo is 640 KB decoded, and 40 KB for a 24dp
 * avatar. One design gives an input one size, so it isn't decoded twice. Leave it out where the picture
 * is written into the document (a watch widget, a link's page), which no client decodes from its URL.
 */
@Composable
fun inputImage(input: Input, drawnDp: Int? = null): RemoteImageBitmap {
    require(input.type == InputType.Image) { "${input.name} is ${input.type}" }
    LocalTemplateScope.current.read(input)
    val url = "livery:value/${input.name}"
    if (drawnDp == null) return rememberRemoteImageBitmap(url)
    val px = drawnDp * DENSEST
    return remember(url, px) { RemoteImageBitmap(url, px, px) }
}

/** Pixels to a dp on the densest screens (xxxhdpi): a document is captured once for every screen. */
private const val DENSEST = 4

/** A contract action with no argument. */
@Composable
fun emit(action: Action): RemoteAction {
    require(action.arg == null) { "${action.name} takes ${action.arg}" }
    LocalTemplateScope.current.emit(action)
    return hostAction(action.name.rs)
}

/**
 * A contract action with its one string argument. Livery maps a bare text value only to the
 * argument `value`, so any other argument is sent as a JSON object built in the document.
 */
@Composable
fun emit(action: Action, value: RemoteString): RemoteAction {
    val arg = requireNotNull(action.arg) { "${action.name} takes no argument" }
    LocalTemplateScope.current.emit(action)
    return hostAction(action.name.rs, if (arg == "value") value else "{\"$arg\":\"".rs + value + "\"}")
}

/*
 * Context parameters (Kotlin 2.4, no flag): a design declares the contract it is written against
 * as `context(t: ContractScope<SpeakerContract>)`, and reads inputs and emits actions by picking
 * from that contract (`text { name }`, `action { open }`). Inside the picker `this` is the
 * contract, so `text { title }` in a speaker design doesn't compile. The checks `input` and `emit`
 * make at capture time stay as a backstop (e.g. `text { SessionContract.title }` still fails
 * there).
 */

/** The contract and brand a design is written for, provided by the catalog entry that captures it. */
class ContractScope<out C : ConfettiContract>(val contract: C, val brand: ConferenceBrand)

/** A string input of this design's contract. */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> text(pick: C.() -> Input): RemoteString = input(t.checked().pick())

/** A boolean input of this design's contract. */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> flag(pick: C.() -> Input): RemoteBoolean = inputBool(t.checked().pick())

/** An image input of this design's contract, drawn at most [drawnDp] on a side ([inputImage]). */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> image(drawnDp: Int, pick: C.() -> Input): RemoteImageBitmap = inputImage(t.checked().pick(), drawnDp)

/** An action of this design's contract, with no argument. */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> action(pick: C.() -> Action): RemoteAction = emit(t.checked().pick())

/** An action of this design's contract with its one argument, [value] (`tickets`'s url). */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> action(pick: C.() -> Action, value: RemoteString): RemoteAction = emit(t.checked().pick(), value)

/** The brand's colours, as the theme roles a theme pack overrides. */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> colors(): BrandColors = brandColors(t.brand)

/**
 * The page a design sits on (`theme.background`), where [BrandColors.surface] is a card's colour: for
 * a design with no edges of its own that still has to hide what scrolls under it, such as a section
 * header, which lists pin. Apart from [colors], so only the designs that draw it read it.
 */
context(t: ContractScope<C>)
@Composable
fun <C : ConfettiContract> pageColor(): RemoteColor = themeColor(ThemeRoles.BACKGROUND, t.brand.surface)

/** The scope's contract, once checked against the template being captured. */
@Composable
private fun <C : ConfettiContract> ContractScope<C>.checked(): C {
    val capturing = LocalTemplateScope.current.contract
    check(capturing === contract) { "a ${contract.ref} design is being captured as ${capturing.ref}" }
    return contract
}
