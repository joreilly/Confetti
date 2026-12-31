package dev.johnoreilly.confetti.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import dev.johnoreilly.confetti.decompose.ConferencePage

/**
 * Shows the last of [backStack], each entry with its own saved state and ViewModels, let go when it
 * leaves the stack. [animated] is false where the change is of a tab rather than of a screen.
 * [sceneStrategies] may show others of the stack with it, by the [metadata] of each.
 */
@Composable
internal fun <T : Any> AppNavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    sceneStrategies: List<SceneStrategy<T>> = emptyList(),
    metadata: (T) -> Map<String, Any> = { emptyMap() },
    content: @Composable (T) -> Unit,
) {
    val none: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
        { EnterTransition.None togetherWith ExitTransition.None }
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = onBack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = if (animated) screenTransitionSpec() else none,
        popTransitionSpec = if (animated) screenPopTransitionSpec() else none,
        predictivePopTransitionSpec = if (animated) defaultPredictivePopTransitionSpec() else { _ -> none() },
        sceneStrategies = sceneStrategies + SinglePaneSceneStrategy(),
        entryProvider = { key -> NavEntry(key, metadata = metadata(key)) { content(it) } },
    )
}

/** Whether screens slide over each other as the platform's own do (iOS), or fade and grow in. */
internal expect val screensSlide: Boolean

private fun <T : Any> screenTransitionSpec(): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform {
    if (screensSlide) return defaultTransitionSpec()
    return { fadeAndScale(isPop = false) }
}

private fun <T : Any> screenPopTransitionSpec(): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform {
    if (screensSlide) return defaultPopTransitionSpec()
    return { fadeAndScale(isPop = true) }
}

/**
 * What opens from a list's item, which grows into it: the rest only fades. A back gesture does that
 * only where an item did ([GrownPages]); otherwise it moves the page as it moves any other.
 */
internal fun ConferencePage.transitionMetadata(grown: GrownPages, pages: List<ConferencePage>): Map<String, Any> {
    if (screensSlide || (this !is ConferencePage.Session && this !is ConferencePage.Speaker)) return emptyMap()
    return NavDisplay.transitionSpec { fade() } +
        NavDisplay.popTransitionSpec { fade() } +
        NavDisplay.predictivePopTransitionSpec { if (grown.grewFromBelow(this@transitionMetadata, pages)) fade() else null }
}

private fun fade(): ContentTransform = fadeIn(tween()) togetherWith fadeOut(tween())

/** Which pages an item of the page below grew into, rather than being opened by a link or a speaker's name. */
internal class GrownPages {
    private val below = mutableMapOf<ConferencePage, ConferencePage>()

    /** [page], the last of [pages], was seen growing from an item of the one below. */
    fun onGrown(page: ConferencePage, pages: List<ConferencePage>) {
        if (pages.lastOrNull() != page || pages.size < 2) return // It is on its way out.
        below.keys.retainAll(pages)
        below[page] = pages[pages.lastIndex - 1]
    }

    /** Whether [page] can shrink into the page below it. When a gesture has begun, [pages] still has both. */
    fun grewFromBelow(page: ConferencePage, pages: List<ConferencePage>): Boolean {
        val index = pages.lastIndexOf(page)
        return index > 0 && below[page] == pages[index - 1]
    }
}

/** The screen in front comes from, and goes to, a little larger; the one behind a little smaller. */
private fun fadeAndScale(isPop: Boolean): ContentTransform =
    (fadeIn(tween()) + scaleIn(tween(), initialScale = if (isPop) 0.95f else 1.15f)) togetherWith
        (fadeOut(tween()) + scaleOut(tween(), targetScale = if (isPop) 1.15f else 0.95f))
