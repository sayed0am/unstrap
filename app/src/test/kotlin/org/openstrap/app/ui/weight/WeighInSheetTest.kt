package org.openstrap.app.ui.weight

import org.openstrap.ui.weight.WeighInSheet
import kotlinx.datetime.TimeZone
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.ui.presentation.BodyUnits
import org.openstrap.ui.presentation.WeightCopy
import org.openstrap.app.testing.ComposeRules
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.core.db.WeighIn
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDate

/** The weight is picked to a tenth (#122), and saving without scrolling keeps it to the gram, and its time to the second. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class WeighInSheetTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose
    private var saved: Float? = null
    private var savedAt: Long? = null

    /** Friday 13 November 2026, 07:31:09 UTC. */
    private val now = 1_794_555_069L
    private val copy = WeightCopy(false, LocalDate(2026, 11, 13), TimeZone.UTC, use24Hour = true)

    private fun open(kg: Float?, imperial: Boolean = false, entry: WeighIn? = null, clock: Long = now) {
        val host = GlassHost()
        compose.setContent {
            CompositionLocalProvider(LocalGlassHost provides host) {
                WeighInSheet(entry, kg, imperial, copy, { t, w -> savedAt = t; saved = w }, {}, zone = TimeZone.UTC, clock = { clock })
                host.layers.forEach { layer -> key(layer) { layer.content.value() } }
            }
        }
    }

    /** Scrolls the wheel called [name] to its [row]th number. */
    private fun scroll(name: String, row: Int) {
        compose.onNode(hasContentDescription(name)).performScrollToIndex(row)
        compose.waitForIdle()
    }

    private fun save(): Float {
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        return saved!!
    }

    @Test fun `tenths of a kilo are kept`() {
        open(80f)
        scroll("Tenths", 1)
        assertEquals(80.1f, save())
    }

    @Test fun `a new weight takes both wheels`() {
        open(null)
        scroll("Whole number", 104 - 25)
        scroll("Tenths", 3)
        assertEquals(104.3f, save())
    }

    @Test fun `saving without scrolling keeps the weight unrounded`() {
        open(72.46f, imperial = true)
        assertEquals(72.46f, save())
    }

    @Test fun `tenths of a pound are kept`() {
        open(BodyUnits.lbToKg(172f), imperial = true)
        scroll("Tenths", 8)
        assertEquals(172.8f, BodyUnits.kgToLb(save()), 0.01f)
    }

    @Test fun `nothing over 300 kg is saved, which the log would turn down`() {
        open(300f)
        scroll("Tenths", 4)
        assertEquals(300f, save())
    }

    @Test fun `a new one is taken now, and an untouched one keeps its second`() {
        open(80f)
        save()
        assertEquals(now, savedAt)
    }

    @Test fun `editing opens on the entry and keeps its time`() {
        open(null, entry = WeighIn("a", now - 86_400 * 4 - 7, 78.8f))
        compose.onNodeWithText("Mon 9 Nov").assertExists()
        assertEquals(78.8f, save())
        assertEquals(now - 86_400 * 4 - 7, savedAt)
    }

    @Test fun `a time that hasn't come can't be saved`() {
        open(null, entry = WeighIn("a", now + 3_600, 78.8f))
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("That time hasn't come yet. Pick an earlier one.").assertExists()
    }
}
