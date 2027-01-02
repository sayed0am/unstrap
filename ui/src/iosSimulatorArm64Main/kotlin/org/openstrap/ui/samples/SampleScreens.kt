// A sample passes its view models down, where an app keeps them at its root.
@file:Suppress("ViewModelForwarding", "ComposeViewModelForwarding")

package org.openstrap.ui.samples

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import org.openstrap.core.scores.nowSeconds
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.db.Workout
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.repositories.LiveSteps
import org.openstrap.core.repositories.RoomDayRepository
import org.openstrap.core.repositories.RoomWorkoutRepository
import org.openstrap.core.samples.SampleDays
import org.openstrap.core.scores.Activity
import org.openstrap.core.scores.MaxHeartRates
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.RewardsKeeper
import org.openstrap.core.scores.WeightLog
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.settings.PairedDevice
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.UserProfile
import org.openstrap.core.settings.heartZones
import org.openstrap.core.strap.Sleep
import org.openstrap.core.strap.Strap
import org.openstrap.core.today.BedtimePlan
import org.openstrap.core.today.Moment
import org.openstrap.core.today.MomentResolver
import org.openstrap.core.workout.WorkoutState
import org.openstrap.ui.activity.ActivityDetailContext
import org.openstrap.ui.activity.ActivityScreen
import org.openstrap.ui.activity.WeekDetail
import org.openstrap.ui.alarms.AlarmsViewModel
import org.openstrap.ui.alarms.BedtimeBuzzViewModel
import org.openstrap.ui.dashboard.DailyHistory
import org.openstrap.ui.dashboard.DayPicker
import org.openstrap.ui.dashboard.DayScreenState
import org.openstrap.ui.dashboard.DayViewModel
import org.openstrap.ui.dashboard.Detail
import org.openstrap.ui.dashboard.LocalGoals
import org.openstrap.ui.dashboard.MomentHeader
import org.openstrap.ui.dashboard.Score
import org.openstrap.ui.dashboard.StrapChip
import org.openstrap.ui.dashboard.layoutMoment
import org.openstrap.ui.detail.MetricDetailScreen
import org.openstrap.ui.detail.ScoreDetailScreen
import org.openstrap.ui.device.DeviceViewModel
import org.openstrap.ui.drawing.momentMood
import org.openstrap.ui.firmware.FirmwareViewModel
import org.openstrap.ui.parts.FloatingNavBar
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.GlassOverlay
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.ui.parts.LocalGlowMood
import org.openstrap.ui.parts.NavItem
import org.openstrap.ui.parts.OnBack
import org.openstrap.ui.phone.LocalPhone
import org.openstrap.ui.presentation.todayTitle
import org.openstrap.ui.recovery.HealthspanScreen
import org.openstrap.ui.recovery.RecoveryScreen
import org.openstrap.ui.root.AppRootViewModel
import org.openstrap.ui.sleep.SleepScreen
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.OpenStrapTheme
import org.openstrap.ui.today.TodayScreen
import org.openstrap.ui.workout.WorkoutsScreen
import org.openstrap.ui.workout.WorkoutsViewModel
import platform.UIKit.UIViewController

/**
 * The app's screens over two made up weeks ([SampleDays]), in a database and settings that live as long as the app, with a
 * strap that is made up too ([SampleStrap]).
 */
fun sampleScreens(): UIViewController {
    val db = Room.inMemoryDatabaseBuilder<OpenStrapDatabase>().setDriver(BundledSQLiteDriver()).build()
    val sample = Sample(db.healthDao())
    return ComposeUIViewController {
        LaunchedEffect(Unit) { sample.load() }
        LaunchedEffect(Unit) { sample.session.run() }
        LaunchedEffect(Unit) { sample.strap.beat { sample.session.state.value is WorkoutState.Recording } }
        OpenStrapTheme { Screens(sample) }
    }
}

/** Whose made up weeks they are, old enough for every score to have what it needs. */
private val Person = UserProfile(birthYear = 1990, weightKg = 75f, heightCm = 178)

/** What an app puts together for its screens. */
private class Sample(val dao: HealthDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val health = HealthRepository(dao)
    val settings = SettingsStore(SettingsInMemory())
    val strap = SampleStrap()
    val session = SampleSession(dao, strap)
    val phone = SamplePhone(strap, settings)
    val history: DailyHistory = { metric, from, to -> health.daily(metric, from, to) }
    private val maxHeartRates = MaxHeartRates(dao, settings.profile, scope)
    private val weight = WeightLog(dao, settings, scope)

    suspend fun load() {
        settings.saveProfile(Person)
        settings.savePairedDevice(PairedDevice("00:00:00:00:00:00", "00".repeat(KEY_BYTES), "Strap"))
        SampleDays.load(dao)
        loadWorkouts(dao)
        for (week in 0 until WEIGH_INS) weight.add(nowSeconds() - week * A_WEEK_S, KG + week * LOST_A_WEEK_KG)
        maxHeartRates.now()
    }

    fun days() = DayViewModel(RoomDayRepository(health, LiveSteps()), settings.profile)

    fun workouts() = WorkoutsViewModel(RoomWorkoutRepository(dao, settings.profile, maxHeartRates, settings.heartZones))

    fun pages(workouts: WorkoutsViewModel) = PageModels(
        AppRootViewModel(
            settings, health, dao, strap, recording = flowOf(null), RewardsKeeper(dao, settings, maxHeartRates),
            updateWaiting = MutableStateFlow(false), weight, workouts.workouts,
        ),
        DeviceViewModel(settings, strap, SampleBackground, { emptyFlow() }, SampleBackups, SampleHealthStore, sampleData = {}),
        AlarmsViewModel(strap.alarms, strap.health), FirmwareViewModel(strap, strap.firmware, settings),
        BedtimeBuzzViewModel(settings, MutableStateFlow(BedtimePlan(usual = BEDTIME)), play = {}), strap, maxHeartRates,
    )

    private companion object {
        const val KEY_BYTES = 16
        const val WEIGH_INS = 6
        const val A_WEEK_S = 7 * 86_400L
        const val KG = 75f
        const val LOST_A_WEEK_KG = 0.4f
        const val BEDTIME = 23 * 60
    }
}

/** The tabs, and over them the pages and the workout. */
@Composable
private fun Screens(
    sample: Sample, days: DayViewModel = viewModel { sample.days() }, workouts: WorkoutsViewModel = viewModel { sample.workouts() },
) {
    val models = remember { sample.pages(workouts) }
    var pages by remember { mutableStateOf(emptyList<Page>()) }
    var starting by remember { mutableStateOf<Starting>(Starting.No) }
    val state by sample.session.state.collectAsStateWithLifecycle()
    val goals by models.root.goals.collectAsStateWithLifecycle()
    val glass = rememberHazeState()
    val sheets = remember { GlassHost() }
    CompositionLocalProvider(LocalGlassHost provides sheets, LocalPhone provides sample.phone, LocalGoals provides goals) {
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().hazeSource(glass)) {
                val page = pages.lastOrNull()
                val workout = starting != Starting.No || state != WorkoutState.Idle
                // What is covered is no longer there for a screen reader.
                Box(if (page != null || workout) Modifier.clearAndSetSemantics {} else Modifier) {
                    Tabs(
                        days, workouts, sample.history, safe, onPage = { pages = listOf(it) },
                        onStart = { starting = it?.let(Starting::Ready) ?: Starting.Choosing },
                    )
                }
                if (page != null) Box(Modifier.fillMaxSize().background(Color.Black)) {
                    SamplePage(page, models, safe, open = { pages = pages + it }, close = { pages = pages.dropLast(1) })
                }
                if (workout) Box(Modifier.fillMaxSize().background(Color.Black)) {
                    // These screens keep clear of the status bar themselves.
                    val bottom = PaddingValues(bottom = safe.calculateBottomPadding())
                    WorkoutLayer(starting, { starting = it }, sample.session, models, workouts, bottom)
                }
            }
            GlassOverlay(sheets, glass)
        }
    }
}

private val Items = listOf(
    NavItem("Today", AppIcons.HouseSimple, AppIcons.HouseSimpleFill, Color.White),
    NavItem("Recovery", AppIcons.Plant, AppIcons.PlantFill, MetricColors.readiness),
    NavItem("Sleep", AppIcons.Moon, AppIcons.MoonFill, MetricColors.sleepDeep),
    NavItem("Activity", AppIcons.SneakerMove, AppIcons.SneakerMoveFill, MetricColors.steps),
)

@Composable
private fun Tabs(
    days: DayViewModel, workoutsVm: WorkoutsViewModel, history: DailyHistory, safe: PaddingValues,
    onPage: (Page) -> Unit, onStart: (sport: Int?) -> Unit,
) {
    val workouts by workoutsVm.workouts.collectAsStateWithLifecycle()
    val shown by days.screen.collectAsStateWithLifecycle()
    val withData by days.daysWithData.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable(stateSaver = Detail.StackSaver) { mutableStateOf(emptyList<Detail>()) }
    val glass = rememberHazeState()
    val onOpen = { detail: Detail -> open = open + detail }
    val moment = remember(shown.recovery) { momentOf(shown) }
    val header = @Composable {
        MomentHeader(
            if (tab == 0) todayTitle(moment, shown.date) else Items[tab].label, shown.date,
            StrapChip("80%", StrapChip.Dot.Fine, "Strap connected, 80 percent", battery = 80),
            days::previousDay, days::nextDay, DayPicker(withData, days::select),
            onOpenYou = { onPage(Page.You) }, onOpenStrap = { onPage(Page.Strap) }, onOpenAllMetrics = {},
        )
    }
    CompositionLocalProvider(LocalGlowMood provides momentMood(moment)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().hazeSource(glass)) {
                val under = PaddingValues(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + 96.dp)
                when (tab) {
                    0 -> TodayScreen(
                        shown.day, null, header, under, layoutMoment(moment, isToday = true), { onOpen(Detail.OfMetric(it)) },
                        shown.recovery, healthspan = shown.healthspan, history = history, onOpen = onOpen, usualSteps = shown.usualSteps,
                        activity = shown.activity,
                        onOpenRecovery = { onOpen(Detail.Recovery) }, onOpenHealthspan = { onOpen(Detail.Healthspan) },
                        onOpenProfile = { onPage(Page.Profile) }, onStartSport = onStart, onOtherSport = { onStart(null) },
                    )
                    1 -> RecoveryScreen(
                        shown.day, shown.recovery, header, under, { onOpen(Detail.OfMetric(it)) }, { onOpen(Detail.OfScore(it)) },
                        healthspan = shown.healthspan, onOpenHealthspan = { onOpen(Detail.Healthspan) },
                        onOpenProfile = { onPage(Page.Profile) }, history = history,
                    )
                    2 -> SleepScreen(shown.day, header, under, onOpen, shown.recovery)
                    else -> ActivityScreen(
                        shown.day, shown.recovery, workouts, shown.activity, header, under, { onOpen(Detail.OfMetric(it)) },
                        onOpenWorkout = { onOpen(Detail.Workout(it)) }, onAllWorkouts = { onOpen(Detail.AllWorkouts) },
                        onEditProfile = { onPage(Page.Profile) }, onStartWorkout = onStart, onAllSports = { onStart(null) },
                        history = history, usualSteps = shown.usualSteps,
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
                    DetailPage(detail, shown, workoutsVm, history, safe, onOpen, { open = open.dropLast(1) + it }, days::select, onBack)
                }
            }
        }
    }
}

@Composable
private fun DetailPage(
    detail: Detail, shown: DayScreenState, workoutsVm: WorkoutsViewModel, history: DailyHistory, safe: PaddingValues,
    onOpen: (Detail) -> Unit, onSwitch: (Detail) -> Unit, onSelectDay: (LocalDate) -> Unit, onBack: () -> Unit,
) {
    val workouts by workoutsVm.workouts.collectAsStateWithLifecycle()
    val score = @Composable { score: Score ->
        ScoreDetailScreen(
            score, shown.day, shown.recovery, null, history, onOpen, onSwitch, onSelectDay, safe, onBack, workouts = workouts,
            activity = shown.activity,
        )
    }
    when (detail) {
        is Detail.OfMetric -> MetricDetailScreen(
            detail.metric, detail.night, shown.day, history, null, false, onOpen, onSwitch, onSelectDay, safe, onBack, shown.recovery,
        )
        is Detail.OfScore -> score(detail.score)
        is Detail.Workout -> WorkoutPage(detail.start, workoutsVm, safe, onBack)
        Detail.AllWorkouts -> WorkoutsScreen(workouts, safe, onOpen = { onOpen(Detail.Workout(it)) }, onBack = onBack)
        Detail.Healthspan -> HealthspanScreen(shown.healthspan, safe, onBack)
        Detail.Recovery -> score(Score.Recovery)
        Detail.Sleep -> score(Score.Sleep)
        Detail.Week -> WeekDetail(
            ActivityDetailContext(
                shown.day, shown.recovery, workouts, shown.activity, history, onOpen = onOpen, onSwitch = {}, onSelectDay = onSelectDay,
                onEditProfile = {}, contentPadding = safe, onBack = onBack,
            ),
        )
    }
}

private fun momentOf(shown: DayScreenState): Moment = MomentResolver.resolve(
    Clock.System.now(), phoneZone(), shown.date, recording = false, lastWorkoutEnd = null,
    shown.day.sleep?.end, shown.recovery?.usualBedtime, emptyList(),
)
