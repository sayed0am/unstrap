package org.openstrap.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

/**
 * Saved state for the pages of a stack: a page under another one leaves the tree, and what it saved (a draft not saved
 * yet, its scroll) waits here until it's back. A page that leaves [open] is closed, so its state is dropped and it
 * opens afresh the next time. Wrap each page in [SaveableStateHolder.SaveableStateProvider] with its key.
 */
// The keys are a new list on each change and are read whole, so its stability changes nothing here.
@Suppress("ComposeUnstableCollections")
@Composable
fun <K : Any> rememberPageStates(open: List<K>): SaveableStateHolder {
    val states = rememberSaveableStateHolder()
    val last = remember { mutableSetOf<K>() }
    SideEffect {
        (last - open.toSet()).forEach(states::removeState)
        last.clear()
        last.addAll(open)
    }
    return states
}

/**
 * A page's key: the pages down to it, so two stacks on screen at once (one sliding out, one in) never share one.
 */
fun <P : Enum<P>> pageKey(stack: List<P>): String = stack.joinToString("/") { it.name }

/** The keys of every page open in [pages]: in the one stack, and in the pane beside the list on a wide screen. */
fun <P : Enum<P>> openPageKeys(pages: List<P>): List<String> =
    listOf(pages, pages.drop(1)).flatMap { stack -> List(stack.size) { pageKey(stack.take(it + 1)) } }
