package org.openstrap.ui.samples

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.repositories.LiveSteps
import org.openstrap.core.repositories.RoomDayRepository
import org.openstrap.core.samples.SampleDays
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.settings.UserProfile
import org.openstrap.core.today.Moment
import org.openstrap.core.today.MomentResolver
import org.openstrap.ui.activity.ActivityScreen
import org.openstrap.ui.dashboard.DailyHistory
import org.openstrap.ui.dashboard.DayPicker
import org.openstrap.ui.dashboard.DayScreenState
import org.openstrap.ui.dashboard.DayViewModel
import org.openstrap.ui.dashboard.Detail
import org.openstrap.ui.dashboard.MomentHeader
import org.openstrap.ui.dashboard.StrapChip
import org.openstrap.ui.dashboard.layoutMoment
import org.openstrap.ui.detail.MetricDetailScreen
import org.openstrap.ui.detail.ScoreDetailScreen
import org.openstrap.ui.drawing.momentMood
import org.openstrap.ui.parts.FloatingNavBar
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.GlassOverlay
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.ui.parts.LocalGlowMood
import org.openstrap.ui.parts.NavItem
import org.openstrap.ui.parts.OnBack
import org.openstrap.ui.presentation.todayTitle
import org.openstrap.ui.recovery.RecoveryScreen
import org.openstrap.ui.sleep.SleepScreen
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.OpenStrapTheme
import org.openstrap.ui.today.TodayScreen
import platform.UIKit.UIViewController
import kotlin.time.Clock

/** The tabs and the details they open, over two made up weeks ([SampleDays]) in a database that lives as long as the app. */
fun sampleScreens(): UIViewController {
    val db = Room.inMemoryDatabaseBuilder<OpenStrapDatabase>().setDriver(BundledSQLiteDriver()).build()
    val health = HealthRepository(db.healthDao())
    return ComposeUIViewController {
        LaunchedEffect(Unit) { SampleDays.load(db.healthDao()) }
        val days = viewModel { DayViewModel(RoomDayRepository(health, LiveSteps()), flowOf(Person)) }
        OpenStrapTheme { Tabs(days, remember { { metric, from, to -> health.daily(metric, from, to) } }) }
    }
}

/** Whose made up weeks they are, old enough for every score to have what it needs. */
private val Person = UserProfile(birthYear = 1990, weightKg = 75f, heightCm = 178)

private val Items = listOf(
    NavItem("Today", AppIcons.HouseSimple, AppIcons.HouseSimpleFill, Color.White),
    NavItem("Recovery", AppIcons.Plant, AppIcons.PlantFill, MetricColors.readiness),
    NavItem("Sleep", AppIcons.Moon, AppIcons.MoonFill, MetricColors.sleepDeep),
    NavItem("Activity", AppIcons.SneakerMove, AppIcons.SneakerMoveFill, MetricColors.steps),
)

@Composable
private fun Tabs(days: DayViewModel, history: DailyHistory) {
    val shown by days.screen.collectAsStateWithLifecycle()
    val withData by days.daysWithData.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable(stateSaver = Detail.StackSaver) { mutableStateOf(emptyList<Detail>()) }
    val glass = rememberHazeState()
    val sheets = remember { GlassHost() }
    // The other details need workouts, which the made up weeks have none of.
    val onOpen = { detail: Detail -> if (detail is Detail.OfMetric || detail is Detail.OfScore) open = open + detail }
    val moment = remember(shown.recovery) { momentOf(shown) }
    val header = @Composable {
        MomentHeader(
            if (tab == 0) todayTitle(moment, shown.date) else Items[tab].label, shown.date,
            StrapChip("80%", StrapChip.Dot.Fine, "Strap connected, 80 percent", battery = 80),
            days::previousDay, days::nextDay, DayPicker(withData, days::select), onOpenYou = {}, onOpenStrap = {}, onOpenAllMetrics = {},
        )
    }
    CompositionLocalProvider(LocalGlassHost provides sheets, LocalGlowMood provides momentMood(moment)) {
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().hazeSource(glass)) {
                val under = PaddingValues(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + 96.dp)
                when (tab) {
                    0 -> TodayScreen(
                        shown.day, null, header, under, layoutMoment(moment, isToday = true), { onOpen(Detail.OfMetric(it)) },
                        shown.recovery, healthspan = shown.healthspan, history = history, onOpen = onOpen, usualSteps = shown.usualSteps,
                        activity = shown.activity,
                    )
                    1 -> RecoveryScreen(
                        shown.day, shown.recovery, header, under, { onOpen(Detail.OfMetric(it)) }, { onOpen(Detail.OfScore(it)) },
                        healthspan = shown.healthspan, history = history,
                    )
                    2 -> SleepScreen(shown.day, header, under, onOpen, shown.recovery)
                    else -> ActivityScreen(
                        shown.day, shown.recovery, emptyList(), shown.activity, header, under, { onOpen(Detail.OfMetric(it)) },
                        onOpenWorkout = {}, onAllWorkouts = {}, onEditProfile = {}, history = history, usualSteps = shown.usualSteps,
                        onOpen = onOpen,
                    )
                }
            }
            val detail = open.lastOrNull()
            if (detail == null) {
                FloatingNavBar(Items, tab, { tab = it }, Modifier.align(Alignment.BottomCenter), glass)
            } else {
                val onBack = { open = open.dropLast(1) }
                OnBack(back = onBack)
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    DetailPage(detail, shown, history, safe, onOpen, { open = open.dropLast(1) + it }, days::select, onBack)
                }
            }
            GlassOverlay(sheets, glass)
        }
    }
}

@Composable
private fun DetailPage(
    detail: Detail, shown: DayScreenState, history: DailyHistory, safe: PaddingValues,
    onOpen: (Detail) -> Unit, onSwitch: (Detail) -> Unit, onSelectDay: (LocalDate) -> Unit, onBack: () -> Unit,
) {
    when (detail) {
        is Detail.OfMetric -> MetricDetailScreen(
            detail.metric, detail.night, shown.day, history, null, false, onOpen, onSwitch, onSelectDay, safe, onBack, shown.recovery,
        )
        is Detail.OfScore -> ScoreDetailScreen(
            detail.score, shown.day, shown.recovery, null, history, onOpen, onSwitch, onSelectDay, safe, onBack, activity = shown.activity,
        )
        else -> Unit
    }
}

private fun momentOf(shown: DayScreenState): Moment = MomentResolver.resolve(
    Clock.System.now(), phoneZone(), shown.date, recording = false, lastWorkoutEnd = null,
    shown.day.sleep?.end, shown.recovery?.usualBedtime, emptyList(),
)
