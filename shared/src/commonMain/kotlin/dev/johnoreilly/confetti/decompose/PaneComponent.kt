package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushToFront
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.decompose.ConferenceComponent.Child

/** One pane of a conference, with the pages opened in it: its lists, or what was opened from them. */
class PaneComponent(
    componentContext: ComponentContext,
    initialPages: List<ConferencePage>,
    childFactory: (ConferencePage, ComponentContext) -> Child,
) : ComponentContext by componentContext {

    private val navigation = StackNavigation<ConferencePage>()

    /** The home page is [ConferencePage.Home] with no tab chosen: its component has that. */
    val stack: Value<ChildStack<ConferencePage, Child>> =
        childStack(
            source = navigation,
            serializer = ConferencePage.serializer(),
            initialStack = { initialPages },
            handleBackButton = true,
            childFactory = childFactory,
        )

    /** Opens [page] over the one shown. If it was open further down, it moves to the front. */
    fun open(page: ConferencePage) = navigation.pushToFront(page)

    fun replaceAll(page: ConferencePage) = navigation.replaceAll(page)

    /** Goes to [page]: back to it when it is under the current one, or on to it. */
    fun show(page: ConferencePage) {
        if (page is ConferencePage.Home) {
            // The tab first: while a page covers it, only the move back to it is seen as a change.
            val home = stack.value.items.firstNotNullOfOrNull { (it.instance as? Child.Home)?.component }
            if (home != null && home.currentTab() != page.tab) home.showTab(page.tab)
        }
        val target = if (page is ConferencePage.Home) ConferencePage.Home() else page
        navigation.navigate { pages ->
            val index = pages.indexOf(target)
            if (index >= 0) pages.take(index + 1) else pages + target
        }
    }

    /** Goes back a page; false when there is only one. */
    fun back(): Boolean {
        if (stack.value.backStack.isEmpty()) return false
        navigation.pop()
        return true
    }

    /** Calls [observer] with the page shown, now and each time it changes, the home page's tab included. */
    fun observePage(observer: (ConferencePage) -> Unit): Cancellation =
        stack.observeActive { active ->
            when (val child = active.instance) {
                is Child.Home -> child.component.stack.subscribe {
                    observer(ConferencePage.Home(child.component.currentTab()))
                }
                else -> {
                    observer(active.configuration)
                    null
                }
            }
        }
}

/** Whether the page is opened from a list, and so is shown beside it where there is room. */
internal val ConferencePage.isDetail: Boolean
    get() = when (this) {
        is ConferencePage.Session, is ConferencePage.Speaker, ConferencePage.Venue, ConferencePage.Settings -> true
        is ConferencePage.Home, ConferencePage.Search, ConferencePage.Assistant -> false
    }
