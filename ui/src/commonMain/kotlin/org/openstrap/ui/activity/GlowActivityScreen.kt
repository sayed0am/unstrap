package org.openstrap.ui.activity

import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.detail.ActivityLime
import org.openstrap.ui.detail.rowIcon
import org.openstrap.ui.parts.AFTER_NEXT_SYNC
import org.openstrap.ui.parts.NO_READING
import org.openstrap.ui.parts.PartialDaySheet
import org.openstrap.ui.parts.bucket
import org.openstrap.ui.parts.clock
import org.openstrap.ui.parts.latestRecoveryEstimate
import org.openstrap.ui.parts.rememberNormal
import org.openstrap.ui.parts.tabCards
import org.openstrap.ui.today.ActivityCard
import org.openstrap.ui.today.restingNote
import org.openstrap.ui.words.*
import org.openstrap.ui.workout.SportTile
import org.openstrap.ui.workout.activeSeconds
import org.openstrap.ui.workout.sportColor
import org.openstrap.ui.workout.workoutTags
import org.openstrap.ui.parts.HoldLiveHeartRate
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.UsualSteps
import org.openstrap.core.scores.WorkoutSuggestions
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.rounded
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.clockNow
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import org.openstrap.ui.parts.CardNumber
import org.openstrap.ui.parts.CardStatus
import org.openstrap.ui.parts.CardTone
import org.openstrap.ui.parts.ScreenBlocks
import org.openstrap.ui.parts.ScreenList
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.parts.HaloCardSize
import org.openstrap.ui.parts.HaloRow
import org.openstrap.ui.parts.HaloTile
import org.openstrap.ui.parts.HaloTitle
import org.openstrap.ui.parts.ListPanel
import org.openstrap.ui.parts.LocalGlowPaused
import org.openstrap.ui.parts.LocalHeroLightAngle
import org.openstrap.ui.parts.MetricRow
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.parts.Pane
import org.openstrap.ui.parts.RowLead
import org.openstrap.ui.parts.RowLine
import org.openstrap.ui.parts.RowSpec
import org.openstrap.ui.parts.RowTrail
import org.openstrap.ui.parts.TileSize
import org.openstrap.ui.parts.TileTone
import org.openstrap.ui.parts.TitleTag
import org.openstrap.ui.parts.TitleVariant
import org.openstrap.ui.parts.ZoneBar
import org.openstrap.ui.parts.gridSize
import org.openstrap.ui.parts.layout
import org.openstrap.ui.parts.movingBorder
import org.openstrap.ui.parts.nearestReading
import org.openstrap.ui.parts.rowSides
import org.openstrap.ui.theme.CardSize
import org.openstrap.ui.theme.AppLayout
import org.openstrap.ui.theme.AppType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import org.openstrap.ui.presentation.ActivityCopy
import org.openstrap.ui.presentation.LoadBands
import org.openstrap.ui.presentation.Metric
import org.openstrap.ui.presentation.TabCopy
import org.openstrap.ui.presentation.TimeOfDay
import org.openstrap.ui.presentation.TodayCopy
import org.openstrap.ui.presentation.Units
import org.openstrap.ui.presentation.Vo2maxCopy
import org.openstrap.ui.presentation.sportName
import org.openstrap.ui.presentation.topSports
import org.openstrap.ui.parts.scrub
import org.openstrap.ui.dashboard.ActivityCard
import org.openstrap.ui.dashboard.ActivityFacts
import org.openstrap.ui.dashboard.CaloriesCopy
import org.openstrap.ui.dashboard.Detail
import org.openstrap.ui.dashboard.GoalMetric
import org.openstrap.ui.dashboard.LocalGoals
import org.openstrap.ui.dashboard.OffStatus
import org.openstrap.ui.dashboard.OffWords
import org.openstrap.ui.dashboard.PARTIAL_DAY
import org.openstrap.ui.dashboard.Score
import org.openstrap.ui.dashboard.Wear
import org.openstrap.ui.dashboard.activityCards
import org.openstrap.ui.dashboard.goalTag
import org.openstrap.ui.dashboard.loadOffStatus
import org.openstrap.ui.dashboard.offTag
import org.openstrap.ui.dashboard.recoveryOffStatus
import org.openstrap.ui.drawing.DotSize
import org.openstrap.ui.drawing.LightAngle
import org.openstrap.ui.drawing.limeHero
import org.openstrap.ui.pictures.Blocks
import org.openstrap.ui.pictures.DayBars
import org.openstrap.ui.pictures.DayLine
import org.openstrap.ui.pictures.LevelFill
import org.openstrap.ui.pictures.PictureSize
import org.openstrap.ui.pictures.drawHourDots
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.ui.theme.SportIcons
import org.openstrap.ui.workout.ZONE_COLORS
import org.openstrap.core.scores.Activity
import org.openstrap.core.scores.History
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.scores.WorkoutAnalysis
import org.openstrap.core.scores.Workouts
import org.openstrap.ui.dashboard.ActivityHistory
import org.openstrap.ui.dashboard.DayUiState
import org.openstrap.ui.dashboard.GoalFacts

/** Heart points' weekly aim: 100 or more over the last seven days. */
private const val HEART_POINTS_TARGET = ActivityCopy.HEART_POINTS_TARGET

/** Workouts the list shows, the day's first, before "All workouts". */
private const val LISTED_WORKOUTS = 5

/*
 * The Activity tab (spec 5.3): "how much did I move and train". A card to start a sport today, steps glowing, Load
 * against your usual, this week's facts and the workouts ([activityCards]). Every card and row opens its detail; the
 * method behind each number (calories, active minutes, VO2 max, Load's parts) is in their info sheets. Workouts under
 * way and the morning check-in live on Today.
 */
@Composable
fun GlowActivityScreen(
    state: DayUiState,
    recovery: RecoveryResult?,
    workouts: List<WorkoutAnalysis>,
    /** Each day's Heart points, for today's total until the strap's own comes. */
    activity: ActivityHistory,
    header: @Composable () -> Unit,
    contentPadding: PaddingValues,
    onOpenMetric: (Metric) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onAllWorkouts: () -> Unit,
    onEditProfile: () -> Unit,
    modifier: Modifier = Modifier,
    onStartWorkout: (Int) -> Unit = {},
    onAllSports: () -> Unit = {},
    suggestion: WorkoutSuggestions.Suggestion? = null,
    onSaveSuggestion: () -> Unit = {},
    onDismissSuggestion: () -> Unit = {},
    onAddWorkout: () -> Unit = {},
    /** The live heart rate, when the live switch is on; lights Heart rate from the right. */
    liveHeartRate: Int? = null,
    /** Per-day history, for your resting range behind the heart rate line; null leaves the band out. */
    history: org.openstrap.ui.dashboard.DailyHistory? = null,
    /** Opens a detail over the tab: the Activity details behind the Small pair, Load and the Today list. */
    onOpen: (org.openstrap.ui.dashboard.Detail) -> Unit = {},
    /** Your usual steps by the end of each hour ([UsualSteps]); null until there's a usual. */
    usualSteps: List<Float>? = null,
    /** How much of the day the strap was worn, for the Partial day tag ([org.openstrap.ui.dashboard.wear]). */
    wear: Wear? = null,
) {
    val open = { s: Score -> onOpen(Detail.OfScore(s)) }
    val list = rememberLazyListState()
    val isToday = state.date == today()
    // Your three most used first, as on a phone; a wider card goes on with the rest you use, then the everyday sports,
    // one tile per sport whichever kind.
    val sports = remember(workouts) {
        val shown = topSports(workouts).map { it.sportType }.toMutableList()
        (topSports(workouts, MORE_BY_USE).map { it.sportType } + Workouts.EVERYDAY).forEach { t ->
            if (shown.none { Workouts.tileType(it) == Workouts.tileType(t) }) shown += t
        }
        shown.toList()
    }
    val stored = activity.heartPointsOn(state.date)
    val heartPoints = state.pai?.total ?: stored[state.date]?.total
    val r = recovery
    val live = liveHeartRate?.takeIf { isToday }
    HoldLiveHeartRate(isToday)
    val slots = activityCards(ActivityFacts(isToday = isToday, suggestion = suggestion != null, live = live != null))
    val restingRange = rememberNormal(Metric.RestingHr, state.date, history)
    // A partial day lowers the steps and the day's totals: those two cards carry the tag (spec 4.3).
    var partialInfo by rememberSaveable { mutableStateOf(false) }
    // Built once, so the cards given it can skip (audit K11).
    val partialTag = remember { TitleTag(PARTIAL_DAY) { partialInfo = true } }
    val partial = partialTag.takeIf { wear?.partial == true }
    if (partialInfo && wear != null) PartialDaySheet(wear, isToday, onDismiss = { partialInfo = false })
    androidx.compose.foundation.layout.Box(modifier) {
    CompositionLocalProvider(LocalGlowPaused provides { list.isScrollInProgress }) {
        ScreenList(contentPadding, list) {
            add(Pane.Full, ScreenBlocks.HEADER) { header() }
            tabCards(slots) { card, m ->
                when (card) {
                    ActivityCard.Start -> StartCard(sports, onStartWorkout, onAllSports)
                    ActivityCard.Steps -> StepsGlow(state, usualSteps, activity, partial) { onOpenMetric(Metric.Steps) }
                    ActivityCard.ActiveMinutes -> r?.activity.let { a ->
                        // Blocks toward the week's target, a block per 5 minutes. A target, never off.
                        PictureSmall(
                            stringResource(Res.string.glow_activity_active_minutes), a?.weekEquivalent?.toString(),
                            stringResource(Res.string.glow_unit_min).takeIf { a != null },
                            a?.let { TabCopy.activeMinutes(it.weekEquivalent, Activity.MVPA_WEEKLY_TARGET) } ?: NO_READING,
                            onClick = { open(Score.ActiveMinutes) }, modifier = m,
                            picture = a?.let { w ->
                                { pm ->
                                    Blocks(w.weekEquivalent, ActivityLime, PictureSize.Small, pm, target = Activity.MVPA_WEEKLY_TARGET)
                                }
                            },
                        )
                    }
                    ActivityCard.HeartPoints -> {
                        val week = remember(stored, state.date, state.pai) { heartPointsWeek(state.date, stored, state.pai?.daily) }
                        // The last 7 days as bars, today's in full ink. The aim is the week's total, so no line per day.
                        PictureSmall(
                            stringResource(Res.string.glow_activity_heart_points),
                            heartPoints?.roundToInt()?.toString(), null,
                            heartPoints?.let { TabCopy.heartPoints(it.roundToInt(), HEART_POINTS_TARGET) } ?: AFTER_NEXT_SYNC,
                            onClick = { open(Score.HeartPoints) }, modifier = m,
                            picture = week.takeIf { days -> days.any { it != null } }?.let { days ->
                                { pm -> DayBars(days, ActivityLime, PictureSize.Small, pm) }
                            },
                        )
                    }
                    ActivityCard.Load -> DayLoadCard(r) { open(Score.Load) }
                    ActivityCard.HeartRate -> HeartRateCard(
                        state, live, restingRange,
                    ) { onOpenMetric(Metric.HeartRate) }
                    ActivityCard.Facts -> DayFactsList(state, r, workouts, isToday, onEditProfile, open, partial)
                    ActivityCard.Workouts -> WorkoutsList(
                        state.date, workouts, suggestion?.takeIf { isToday }, onOpenWorkout, onAllWorkouts, onAddWorkout,
                        onSaveSuggestion, onDismissSuggestion,
                    )
                }
            }
        }
    }
    }
}

/* ----------------------------------------------- Start ---------------------------------------------- */

/**
 * Start a workout (spec 5.3): a Wide edge card in the neutral light from below, its title, then your three most used
 * sports as 64 dp tiles with their names under them and All sports after them. Words with the icons, since an icon
 * alone doesn't say "start". On a wider card (unfolded) as many more tiles as fit at a phone's spacing, your other
 * sports and then the everyday ones ([sports] in that order). A sport opens Ready with it chosen ([onStart]); All
 * sports opens Choose with every sport. The tiles are the buttons, so the card itself opens nothing and has no caret.
 * Today only.
 */
@Composable
private fun StartCard(sports: List<Int>, onStart: (Int) -> Unit, onAllSports: () -> Unit) {
    // Unlit (its look), with the rainbow light travelling round its border, as on Today.
    HaloCard(Modifier.movingBorder(), verticalArrangement = Arrangement.Top) {
        HaloTitle(stringResource(Res.string.glow_activity_start_workout))
        Spacer(Modifier.height(AppLayout.TitleGap))
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            // Four on a phone; wider, as many as fit at a phone's column, so the tiles never spread apart, centred.
            val columns = maxOf(4, ((maxWidth + StartTileGap) / (StartTileColumn + StartTileGap)).toInt())
            Row(
                Modifier.widthIn(max = StartTileColumn * columns + StartTileGap * (columns - 1)).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StartTileGap),
            ) {
                sports.take(columns - 1).forEach { type ->
                    // Each in its family's colour, as in Choose a sport (board HaloActivity).
                    SportTile(
                        SportIcons.of(type), Workouts.sportName(type), Modifier.weight(1f), outdoor = type in Workouts.OUTDOOR,
                        color = sportColor(type),
                    ) { onStart(type) }
                }
                SportTile(
                    AppIcons.MoreHorizontalCircle01, stringResource(Res.string.glow_activity_all_sports), Modifier.weight(1f),
                    outdoor = false, color = AllSportsInk, onClick = onAllSports,
                )
            }
        }
    }
}

/** All sports' tile: light grey, belonging to no family (board HaloActivity). */
private val AllSportsInk = Ink.Strong

/** A tile's column on a phone: four tiles and their gaps in 344 dp. */
private val StartTileColumn = 80.dp
private val StartTileGap = 8.dp

/** How many sports by use a wide Start card offers before the everyday ones pad it. */
private const val MORE_BY_USE = 8


/* ----------------------------------------------- Steps ---------------------------------------------- */

/**
 * Steps as the Activity tab's hero glow (spec 2.6, 5.3), lit all over like Recovery's and Sleep's, dark behind the number. It was a level
 * glow, lime rising to the share of the goal under a black top, which read as two cards in one beside the other heroes
 * (user, 2026-11-06); the share is in the words under the number. The title with the goal as its note, the day's steps
 * hour by hour, then the number at the foot with how far toward the goal and, once there is one, against your [usual] by now
 * (compare by pace). Tapping an hour puts its steps in the number; tapping it again, or another card, puts the day
 * back. Opens the Steps detail.
 */
@Composable
private fun StepsGlow(state: DayUiState, usual: List<Float>?, history: ActivityHistory, tag: TitleTag?, onClick: () -> Unit) {
    val goal = LocalGoals.current.steps
    // The goal tag after the number once met, climbing the ladder (spec 2.5, Tags), none while the history loads.
    val goalTag = history.stepsFacts(state.date, value = state.steps, goal = goal)?.let { goalTag(GoalMetric.Steps, it) }
    val isToday = state.date == today()
    val now = clockNow()
    val pace = ActivityCopy.paceOf(state.steps, usual, isToday, now.hour, now.minute)
    var hour by remember(state.date, state.hourlySteps) { mutableStateOf<Int?>(null) }
    HaloCard(
        Modifier.fillMaxWidth().gridSize(CardSize.Wide),
        tone = CardTone.lit(limeHero(MetricColors.steps, LocalHeroLightAngle.current ?: LightAngle.UpperRight)),
        onClick = onClick,
    ) {
        Column {
            // The goal sits low with the number, not at the title's right: the lime light is brightest in the upper right
            // corner, where no white ink reaches 4.5:1.
            HaloTitle(stringResource(Res.string.glow_activity_steps), tag = tag)
            Spacer(Modifier.height(AppLayout.TitleGap))
            HourPills(state.hourlySteps, hour) { hour = it }
            Spacer(Modifier.height(Space.S16))
            // A picked hour takes the number's place; one dotted number either way (spec 2.3). Its number stays the
            // second glow's size, so the hour pills above it keep their room.
            val h = hour
            val picked = h?.let { state.hourlySteps.getOrNull(it) }
            // The tag is the day's, so a picked hour leaves it out.
            val (count, label) = if (h != null && picked != null) rounded(picked) to ActivityCopy.hourLabel(h)
            else state.steps to ActivityCopy.activityLine(state.steps, goal, pace, isToday)
            Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
                CardNumber(Units.count(count, Units.DOT_LOCALE), null, goalTag.takeIf { h == null || picked == null }, dot = DotSize.Second)
                Text(
                    label,
                    color = Ink.Secondary, style = AppType.secondary, maxLines = 2,
                )
                Text(
                    stringResource(Res.string.glow_activity_goal, Units.count(goal)),
                    color = AppType.noteInk, style = AppType.secondary, maxLines = 1,
                )
            }
        }
    }
}

/**
 * Hourly dots (HaloCharts, Steps by hour): the day's steps as 24 columns, one an hour, a dot per 250 steps, white with
 * the latest hour with steps at full and the rest dimmer. Hours with none show one faint dot. Tapping an hour picks
 * it ([onPick]) and lights it in place of the latest; tapping it again lets it go. The hours under it in Caption.
 */
@Composable
private fun HourPills(hourly: List<Float>, picked: Int?, onPick: (Int?) -> Unit) {
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(HourPillsHeight).pointerInput(hourly, picked) {
                detectTapGestures { o ->
                    if (hourly.isEmpty()) return@detectTapGestures
                    val h = (o.x / (size.width.toFloat() / hourly.size)).toInt().coerceIn(0, hourly.lastIndex)
                    // A tap, not a scrub: no tick (spec 3.6).
                    onPick(if (h == picked) null else h)
                }
            },
        ) {
            // A dot per 250 steps an hour (HaloCharts, Steps by hour).
            drawHourDots(hourly, picked, Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.S4), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach {
                Text(it, color = Ink.Secondary, style = AppType.caption)
            }
        }
    }
}

private val HourPillsHeight = 56.dp

/* ------------------------------------------------ Load ---------------------------------------------- */

/**
 * Load today as a level fill over your usual band ([LoadBands.usualRange], spec 2.7), "12 today", "Your usual, 30 to 50"
 * and the week's balance in a word beside the title. Off your usual it carries the rim at the fill's end and "Above
 * usual" or "Below usual" after the number. A low Load is only so far until the day is over, so today never says Below
 * ([loadOffStatus]). Opens the Load detail, where Strain, fitness and fatigue live. TODO(step 6): the ghost line of
 * your usual Load by this time needs past days' Load hour by hour. The engine keeps each past day's Load only as a
 * total ([Recovery.dailyLoad]); hours would mean re-running it 24 times for each of 30 days in
 * every recompute, with nothing to cache them in.
 */
@Composable
private fun DayLoadCard(r: RecoveryResult?, onClick: () -> Unit) {
    val usual = r?.chronicLoad?.takeIf { it > 0f }
    val band = LoadBands.usualRange(usual)
    val load = r?.load
    val past = r != null && r.date != today()
    val tag = offTag(OffWords.Usual, loadOffStatus(load, usual, endOfDay = past))
    HaloCard(size = HaloCardSize.Wide, onClick = onClick) {
        HaloTitle(stringResource(Res.string.glow_activity_load), note = TabCopy.loadBalance(r?.loadTrend))
        if (load != null) {
            Spacer(Modifier.height(AppLayout.TitleGap))
            LevelFill(load, band, MetricColors.load, PictureSize.Wide, Modifier.fillMaxWidth().height(LevelFillHeight))
        }
        CardNumber(
            load?.roundToInt()?.toString(),
            stringResource(if (past) Res.string.glow_activity_load_that_day else Res.string.glow_activity_load_today), tag,
            Modifier.padding(top = Space.S12),
        )
        CardStatus(if (r == null) NO_READING else band?.let(ActivityCopy::usualBandLabel) ?: TabCopy.loadUsual(usual), Space.S8, 2)
    }
}

/** The level fill's height on the Load card: its 16 dp band with room for the dot's glow. */
private val LevelFillHeight = 28.dp

/* --------------------------------------------- Heart rate ------------------------------------------- */

/**
 * Heart rate (spec 5.3, 6): the day's line through your [resting] range as a dim band ([DayLine]), the number under it
 * following the finger while you hold the line. A reading moves all day, so there is no tag and no rim (resting heart
 * rate carries its own). Opens the heart rate detail.
 */
@Composable
private fun HeartRateCard(state: DayUiState, live: Int?, resting: History.Normal?, onClick: () -> Unit) {
    val step = HEART_STEP_SECONDS
    val values = remember(state.heartRate, state.dayStart) { bucket(state.heartRate, state.dayStart..state.dayEnd, step) }
    var picked by remember(values) { mutableStateOf<Int?>(null) }
    var width by remember { mutableIntStateOf(0) }
    val pad = with(LocalDensity.current) { LinePad.toPx() }
    val scrubbed = picked?.let { i -> values.getOrNull(i)?.let { it.roundToInt() to state.dayStart + i * step } }
    val now = scrubbed?.first ?: live ?: state.latestHeartRate
    HaloCard(size = HaloCardSize.Wide, onClick = onClick) {
        HaloTitle(stringResource(Res.string.glow_today_heart_rate), note = restingNote(state))
        if (state.heartRate.size >= 2) {
            Spacer(Modifier.height(AppLayout.TitleGap))
            DayLine(
                values, resting?.let { it.low..it.high }, MetricColors.heart, PictureSize.Wide,
                Modifier
                    .fillMaxWidth()
                    .height(DayLineHeight)
                    .onSizeChanged { width = it.width }
                    .scrub(values) { x -> picked = x?.let { nearestReading(values, it, width.toFloat(), pad) } },
            )
        }
        CardNumber(
            now?.toString(), stringResource(Res.string.glow_unit_bpm), null, Modifier.padding(top = Space.S12),
        )
        val at = scrubbed?.second ?: state.heartRate.lastOrNull()?.x
        // A held point is the average of a 10-minute stretch, not one reading.
        CardStatus(
            if (scrubbed != null) stringResource(
                Res.string.core_today_heart_average_from, step / SECONDS_PER_MINUTE, clock(scrubbed.second),
            )
            else TodayCopy.heartAt(live != null, at?.let(::clock)),
            Space.S8, 2,
        )
    }
}

/** The heart rate line's buckets: 10 minutes each. */
private const val HEART_STEP_SECONDS = 10 * 60L
private const val SECONDS_PER_MINUTE = 60L

/** The line's height on the card and the inset [DayLine] draws inside its edges. */
private val DayLineHeight = 70.dp
private val LinePad = 4.dp

/* ---------------------------------------------- Smalls ---------------------------------------------- */

/**
 * A Small with its picture (spec 2.5, Picture card): the title, the [picture] filling what the card has
 * left, the number in dots with its [unit], and the [status] in Secondary. Without a picture (waiting) the number sits
 * at the foot. Never lit: Active minutes and Heart points are targets, not readings with a normal.
 */
@Composable
private fun PictureSmall(
    title: String, value: String?, unit: String?, status: String, onClick: () -> Unit,
    picture: (@Composable (Modifier) -> Unit)?, modifier: Modifier = Modifier,
) {
    HaloCard(modifier, onClick = onClick, verticalArrangement = Arrangement.Top) {
        HaloTitle(title)
        if (picture != null) {
            // A short band for the picture (not a wall of dots), centred in the room between the title and the number.
            Spacer(Modifier.weight(1f))
            picture(Modifier.fillMaxWidth().height(SmallPictureHeight))
            Spacer(Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        CardNumber(value, unit, null, Modifier.padding(top = Space.S8))
        CardStatus(status, Space.S8, 2)
    }
}

/** A Small's picture: one short band above its number. */
private val SmallPictureHeight = 24.dp

/**
 * Heart points earned on each of the 7 days ending on [date], oldest first: the stored days, with [today]'s from the
 * strap's latest record when there is one. Null for a day with none stored.
 */
fun heartPointsWeek(
    date: LocalDate, stored: Map<LocalDate, org.openstrap.ui.dashboard.HeartPointsDay>, today: Float?,
): List<Float?> = (6L downTo 0L).map { back ->
    val d = date.minusDays(back)
    if (back == 0L) today ?: stored[d]?.daily else stored[d]?.daily
}

/* ---------------------------------------------- Numbers --------------------------------------------- */

/* ------------------------------------------------ Facts --------------------------------------------- */

/**
 * The day's smaller facts: VO2 max, time to recover, calories and distance, each opening its detail. Active minutes and
 * Heart points are the Small pair above.
 */
// One branch per fact and its missing case, as flat as the list reads. It was FactsList before the rename.
@Suppress("CyclomaticComplexMethod")
@Composable
private fun DayFactsList(
    state: DayUiState, r: RecoveryResult?, workouts: List<WorkoutAnalysis>, isToday: Boolean, onEditProfile: () -> Unit, open: (Score) -> Unit,
    /** The Partial day tag: calories and distance are the day's totals. */
    tag: TitleTag? = null,
) {
    val waiting = NO_READING
    val note = if (isToday) stringResource(Res.string.glow_activity_so_far) else null
    ListPanel(title = stringResource(Res.string.glow_activity_today), note = note, tag = tag) {
        val a = r?.activity
        // The latest workout the strap read VO2 max from; the estimate from your profile otherwise.
        val fromWorkouts = workouts.sortedByDescending { it.workout.start }
            .firstNotNullOfOrNull { w -> (w.workout.vo2max ?: w.effect?.vo2max?.roundToInt())?.takeIf { it > 0 } }
        val est = r?.vo2max
        MetricRow(
            stringResource(Res.string.glow_activity_vo2max), MetricColors.heart,
            fromWorkouts?.toString() ?: est?.let { Vo2maxCopy.estimate(it.low, it.high) },
            when {
                fromWorkouts != null -> stringResource(Res.string.glow_activity_vo2max_from_workouts)
                est != null -> est.band?.let { stringResource(Res.string.glow_activity_vo2max_band, Vo2maxCopy.band(it)) }
                    ?: stringResource(Res.string.glow_activity_vo2max_estimated)
                else -> stringResource(Res.string.glow_activity_vo2max_after_workout)
            },
            divider = false, onClick = { open(Score.Vo2Max) }, icon = Score.Vo2Max.rowIcon(),
        )
        val recover = latestRecoveryEstimate(workouts)?.let { w ->
            val now = nowSeconds()
            TodayCopy.recoverText(TodayCopy.recoverLeft(w.end, w.recoveryMinutes ?: 0, now), now, phoneZone())
        }
        // Recovered is the whole answer: no number, no dash.
        MetricRow(
            stringResource(Res.string.glow_activity_time_to_recover), MetricColors.load, recover?.first,
            recover?.second ?: stringResource(Res.string.glow_activity_no_recent_workout), dash = recover?.first != null,
            onClick = { open(Score.Recover) }, icon = Score.Recover.rowIcon(),
        )
        // Active kcal leads, the total under it; the ring in the icon's place fills to the goal (calories spec 4.4).
        val e = r?.calories
        val goal = LocalGoals.current.calories
        val active = e?.activeKcal?.roundToInt()
        // Its goal tag in the status's place once met: no bests are stored for calories, so it climbs no higher than
        // Double goal, and stops at Goal met on a day Load is above your usual or Recovery below it (spec 2.5).
        val easeOff = r != null && (
            loadOffStatus(r.load, r.chronicLoad?.takeIf { it > 0f }, endOfDay = !isToday) == OffStatus.Above ||
                recoveryOffStatus(r) == OffStatus.Below
            )
        val caloriesTag = active?.let { goalTag(GoalMetric.Calories, GoalFacts(it, goal), easeOff) }
        MetricRow(
            stringResource(Res.string.glow_activity_calories), MetricColors.calories, active?.let { Units.count(it) },
            e?.let { CaloriesCopy.rowLine(active ?: 0, goal, it.totalKcal.roundToInt()) }
                ?: stringResource(Res.string.glow_activity_add_profile_to_see),
            tag = caloriesTag,
            onClick = if (e == null && r != null) onEditProfile else { { open(Score.Calories) } },
            icon = Score.Calories.rowIcon(), ring = active?.let { CaloriesCopy.share(it, goal) },
        )
        // Ours from step length and height when we can; the strap's own figure otherwise. Always approximate.
        val distance = a?.distanceMeters ?: state.distanceMeters?.toFloat()
        MetricRow(
            stringResource(Res.string.glow_activity_distance), MetricColors.steps, distance?.let { Units.major(it, Units.Precision.Day) },
            if (distance == null) waiting else ActivityCopy.distanceSource(a?.distanceMeters != null),
            onClick = { open(Score.Distance) }, icon = Score.Distance.rowIcon(),
        )
    }
}

/* ---------------------------------------------- Workouts -------------------------------------------- */

/**
 * The day's workouts and the latest before it, a workout to save when the strap noticed one, then ways to add one
 * and to see them all. No scrolling window inside: the list is short and "All workouts" is always there. The rows sit
 * under day headers ("Today", "Yesterday", "Wed 21 Oct") rather than each saying its date.
 */
@Composable
private fun WorkoutsList(
    date: LocalDate, workouts: List<WorkoutAnalysis>, suggestion: WorkoutSuggestions.Suggestion?,
    onOpen: (Long) -> Unit, onAll: () -> Unit, onAdd: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit,
) {
    val zone = phoneZone()
    fun dayOf(a: WorkoutAnalysis) = Days.date(a.workout.start, zone)
    // Newest first within the day too, as under every day before it.
    val today = workouts.filter { dayOf(it) == date }.sortedByDescending { it.workout.start }
    val before = workouts.filter { dayOf(it) < date }.sortedByDescending { it.workout.start }
    val shown = today + before.take((LISTED_WORKOUTS - today.size).coerceAtLeast(0))
    // From every workout (newest first), so a row glows the same here and in All workouts.
    val usual = remember(workouts) { Workouts.usualLoad(workouts.map { it.workout.trainingLoad }) }
    val note = if (today.isNotEmpty()) pluralStringResource(Res.plurals.glow_activity_this_day, today.size, today.size) else null
    ListPanel(title = stringResource(Res.string.glow_activity_workouts), note = note) {
        var first = true
        fun divider() = !first.also { first = false }
        suggestion?.let { SuggestionRow(it, onSave, onDismiss, divider()) }
        if (shown.isEmpty()) MetricRow(
            stringResource(Res.string.glow_activity_no_workouts), MetricColors.heart, null,
            stringResource(Res.string.glow_activity_no_workouts_note), dash = false, divider = divider(),
        )
        var day: LocalDate? = null
        shown.forEach { a ->
            if (dayOf(a) != day) {
                day = dayOf(a)
                HaloTitle(
                    TabCopy.workoutDay(dayOf(a), today()), Modifier.rowSides().padding(top = Space.S12),
                    variant = TitleVariant.Group,
                )
                // The first row under a header has no hairline: the header already parts it from the day before.
                first = true
            }
            WorkoutRow(a, usual, divider()) { onOpen(a.workout.start) }
        }
        NavRow(stringResource(Res.string.glow_activity_add_workout), onClick = onAdd, divider = divider())
        NavRow(stringResource(Res.string.glow_activity_all_workouts), onClick = onAll)
    }
}

/**
 * A workout as a list row: its sport's icon in the sport's colour on the effort light (a heart-red glow as strong as the
 * workout's Load against your [usual], [Workouts.effort]), the sport with "Auto-detected" when the strap logged
 * it by itself, the sport's one fact and the start time ([TabCopy.workoutFact]), and the duration. A thin zone
 * bar under it, lined up with the name. [divider] draws the hairline above.
 */
@Composable
fun WorkoutRow(a: WorkoutAnalysis, usual: Float?, divider: Boolean, onClick: () -> Unit) {
    val fact = TabCopy.workoutFact(
        TabCopy.sportFact(a.workout.sportType), a.distanceMeters, a.distanceFromSteps,
        a.workout.exerciseSeconds?.toLong(), a.sets, a.workout.averageHeartRate,
    )
    val start = Instant.fromEpochSeconds(a.shownStart).toLocalDateTime(phoneZone())
    HaloRow(
        a.sportName,
        lead = RowLead.custom(RowSpec.Sport) {
            HaloTile(
                SportIcons.of(a.workout.sportType), size = TileSize.Medium,
                tone = TileTone.Effort(Workouts.effort(a.workout.trainingLoad, usual)), glyph = sportColor(a.workout.sportType),
            )
        },
        titleSuffix = workoutTags(a.workout.sportType, autoDetected = !a.startedByYou),
        line = { RowLine(TabCopy.workoutLine(fact, TimeOfDay.format(start.time)), Ink.Secondary) },
        value = Units.length(a.activeSeconds, Units.DOT_LOCALE), valueInk = Color.White,
        // Zone bar (chart kit): how the workout's time was spent, thin under its row, lined up with its name.
        below = { ZoneBar(a.zoneSeconds, ZONE_COLORS, Modifier.fillMaxWidth(), height = Space.S4) },
        trail = { RowTrail.Chevron() },
        onClick = onClick, divider = divider,
    )
}
