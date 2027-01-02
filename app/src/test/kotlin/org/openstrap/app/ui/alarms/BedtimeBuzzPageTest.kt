package org.openstrap.app.ui.alarms

import org.openstrap.ui.alarms.line
import org.openstrap.ui.alarms.BedtimeBuzzScreen
import org.openstrap.ui.alarms.bedtimeSummary
import org.openstrap.ui.alarms.text
import org.openstrap.core.scores.plusDays
import android.os.Looper
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.openstrap.ui.presentation.TimeOfDay
import org.openstrap.app.testing.ComposeRules
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.core.settings.BedtimeBuzzSettings
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.today.BedtimePlan
import org.openstrap.core.today.NextBuzz
import org.openstrap.ui.alarms.BedtimeBuzzViewModel
import org.openstrap.ui.alarms.ShownBuzz
import org.openstrap.ui.words.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDate
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** The Bedtime buzz page (#87): switching it on, the bedtime it goes by, and what its rows say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h1200dp")
class BedtimeBuzzPageTest {
    @get:Rule val rules = ComposeRules()
    @get:Rule val folder = TemporaryFolder()
    private val compose get() = rules.compose
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val settings by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } },
        )
    }
    private val played = mutableListOf<BuzzPattern>()
    private var vm: BedtimeBuzzViewModel? = null

    @After fun tearDown() {
        vm?.viewModelScope?.cancel()
        scope.cancel()
    }

    private fun open(usual: Int?): BedtimeBuzzViewModel {
        val model = BedtimeBuzzViewModel(settings, MutableStateFlow(BedtimePlan(usual)), { played += it }).also { vm = it }
        val host = GlassHost()
        compose.setContent {
            CompositionLocalProvider(LocalGlassHost provides host) {
                BedtimeBuzzScreen(model, PaddingValues(), {})
                host.layers.forEach { layer -> key(layer) { layer.content.value() } }
            }
        }
        waitFor { model.chosen.value != null }
        compose.waitForIdle()
        return model
    }

    private fun waitFor(done: () -> Boolean) = compose.waitUntil(WAIT_MS) {
        shadowOf(Looper.getMainLooper()).idle()
        done()
    }

    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onLast().performClick()
        compose.waitForIdle()
    }

    /** The switch's own row: the page's title says the same. */
    private fun flip() = tap("Bedtime buzz")

    @Test fun `with a usual bedtime the switch turns it on`() {
        val vm = open(USUAL)
        flip()
        waitFor { vm.chosen.value == BedtimeBuzzSettings(on = true) }
        compose.waitForIdle()
        compose.onNodeWithText("Usual, 23:09").assertExists()
        // The next buzz isn't worked out yet, and it has a bedtime to go by.
        compose.onNodeWithText("Needs a bedtime").assertDoesNotExist()
    }

    @Test fun `without one the switch asks for a time, and Cancel leaves it off`() {
        val vm = open(usual = null)
        flip()
        compose.onNodeWithText("My usual").assertIsNotEnabled()
        tap("Cancel")
        assertEquals(BedtimeBuzzSettings(), vm.chosen.value)
        flip()
        tap("Save")
        waitFor { vm.chosen.value == BedtimeBuzzSettings(on = true, time = 23 * 60) }
    }

    @Test fun `a set time goes back to the usual, and the buzz is played as it's picked`() {
        val vm = open(USUAL)
        vm.setTime(22 * 60)
        waitFor { vm.chosen.value?.time == 22 * 60 }
        compose.waitForIdle()
        compose.onAllNodesWithText("22:00").onFirst().performClick()
        compose.waitForIdle()
        tap("My usual")
        tap("Save")
        waitFor { vm.chosen.value?.time == null }
        compose.waitForIdle()
        tap("Buzz")
        tap("Long")
        tap("Save")
        waitFor { played == listOf(BuzzPattern.ONE_LONG) }
        assertEquals(BuzzPattern.ONE_LONG, vm.chosen.value?.pattern)
    }

    private val friday = LocalDate(2026, 11, 13)

    private fun line(now: String, night: LocalDate, at: String) = ShownBuzz.of(
        NextBuzz(night, Instant.parse("${at}:00Z")), Instant.parse("${now}:00Z"), TimeZone.UTC,
    ).let { Strings.app.format(it.day.line, TimeOfDay.format(it.time)) }

    @Test fun `the next buzz is tonight's on both sides of midnight`() {
        assertEquals("Tonight at 22:39", line("2026-11-13T09:00", friday, "2026-11-13T22:39"))
        assertEquals("Tonight at 00:20", line("2026-11-13T23:00", friday, "2026-11-14T00:20"))
        assertEquals("Tonight at 00:20", line("2026-11-14T00:05", friday, "2026-11-14T00:20"))
        assertEquals("Tomorrow at 22:39", line("2026-11-13T23:00", friday.plusDays(1), "2026-11-14T22:39"))
        assertEquals("Today at 08:30", line("2026-11-14T06:00", friday, "2026-11-14T08:30"))
        assertEquals("Tomorrow at 08:30", line("2026-11-13T20:00", friday, "2026-11-14T08:30"))
    }

    @Test fun `the Alarms row says when, off, or what's missing`() {
        val on = BedtimeBuzzSettings(on = true)
        assertEquals("22:39, 30 min before bed", bedtimeSummary(on, BedtimePlan(USUAL)))
        assertEquals("23:45, 30 min before bed", bedtimeSummary(on.copy(time = 15), BedtimePlan(USUAL)))
        assertEquals("Needs a bedtime", bedtimeSummary(on, BedtimePlan()))
        assertEquals("Off", bedtimeSummary(on.copy(on = false), BedtimePlan(USUAL)))
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val USUAL = 23 * 60 + 9
    }
}
