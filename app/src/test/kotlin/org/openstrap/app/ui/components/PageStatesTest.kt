package org.openstrap.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.settings.UserProfile
import org.openstrap.app.testing.ComposeRules
import org.openstrap.app.ui.device.ProfileScreen
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A page keeps its unsaved edits while another is over it, and forgets them once it's closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class PageStatesTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose

    private enum class Page { Profile, HeartZones }

    private var pages by mutableStateOf(listOf(Page.Profile))

    private fun show() {
        val host = GlassHost()
        compose.setContent {
            CompositionLocalProvider(LocalGlassHost provides host) {
                val states = rememberPageStates(openPageKeys(pages))
                PushContent(pages, depth = { it.size }) { stack ->
                    if (stack.isNotEmpty()) states.SaveableStateProvider(pageKey(stack)) {
                        if (stack.last() == Page.Profile) ProfileScreen(UserProfile(), PaddingValues(), {}, {})
                    }
                }
            }
        }
    }

    private fun go(to: List<Page>) {
        compose.runOnIdle { pages = to }
        compose.waitForIdle()
    }

    /** The first switch on the page, beta-blockers. */
    private fun betaBlockers() = run {
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Taking beta-blockers"))
        compose.onAllNodes(isToggleable()).onFirst()
    }

    @Test fun `an unsaved edit is still there after a page opened over it closes`() {
        show()
        betaBlockers().performClick()
        go(listOf(Page.Profile, Page.HeartZones))
        compose.onAllNodesWithText("Taking beta-blockers").assertCountEquals(0)
        go(listOf(Page.Profile))
        betaBlockers().assertIsOn()
    }

    @Test fun `a page closed and opened again starts from what's stored`() {
        show()
        betaBlockers().performClick()
        go(emptyList())
        go(listOf(Page.Profile))
        betaBlockers().assertIsOff()
    }
}
