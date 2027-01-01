package org.openstrap.app.screenshots

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.toKotlinLocalDate
import org.junit.Test
import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.app.testing.sleepNight
import org.openstrap.app.ui.dashboard.LocalGoals
import org.openstrap.app.ui.dashboard.SleepNight
import org.openstrap.app.ui.glow.SleepEditing
import org.openstrap.app.ui.glow.SleepScoreDetail
import org.openstrap.core.db.SleepSession
import org.openstrap.core.settings.Goals
import org.openstrap.ui.dashboard.DayUiState
import org.robolectric.annotation.Config

/**
 * Pins the Sleep detail's Week (board HaloDetailSleepWeek): a full week with the week before, a week with nights
 * missing, one with too few nights for the goal, and one with no sleep. The day is the fixed Friday 13 November 2026, as in [DetailShots].
 */
class SleepWeekShots : ScreenshotTest() {
    private val day = LocalDate.of(2026, 11, 13)

    private fun week(name: String, vararg minutes: Int?) {
        val nights = minutes.mapIndexed { i, m ->
            val d = day.minusDays((minutes.size - 1 - i).toLong())
            val start = d.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
            sleepNight(d, m?.let { SleepSession(start, start + it * 60L, score = 82) })
        }
        val state = DayUiState(date = day.toKotlinLocalDate(), nights = nights, sleep = nights.last().session, loaded = true)
        shoot(
            "detail", name,
            prepare = { compose.onNodeWithText(Strings.app.get(R.string.core_metric_range_week)).performSemanticsAction(SemanticsActions.OnClick) },
        ) {
            CompositionLocalProvider(LocalGoals provides Goals(sleepMinutes = 450)) {
                SleepScoreDetail(
                    state, null, { _, _, _ -> flowOf(emptyList()) }, onOpen = {}, onSwitch = {}, onSelectDay = {},
                    contentPadding = PaddingValues(), onBack = {}, editing = SleepEditing(),
                )
            }
        }
    }

    private val before = arrayOf<Int?>(451, 440, 460, 455, 450, 449, 452)

    @Test fun full() = week("sleep_week", *before, 482, 490, 456, 464, 452, 461, 444)

    @Test fun gaps() = week("sleep_week_gaps", 482, null, 310, 725, null, 446, null)

    @Test fun few() = week("sleep_week_few", null, null, null, null, null, 482, 456)

    @Test fun none() = week("sleep_week_none", null, null, null, null, null, null, null)

    @Test @Config(qualifiers = "+zh-rCN") fun chinese() = week("sleep_week_zh", *before, 482, 490, 456, 464, 452, 461, 444)

    @Test @Config(qualifiers = "+es") fun spanish() = week("sleep_week_es", *before, 482, 490, 456, 464, 452, 461, 444)
}
