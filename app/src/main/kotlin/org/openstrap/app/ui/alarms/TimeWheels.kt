package org.openstrap.app.ui.alarms

import org.openstrap.app.ui.theme.Space
import org.openstrap.app.ui.theme.Greys
import androidx.compose.foundation.background
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openstrap.app.presentation.ClockSetting
import org.openstrap.app.ui.glow.GlowLayout
import org.openstrap.app.ui.glow.GlowType
import java.text.DateFormatSymbols
import kotlin.math.abs

/*
 * The time as two wheels (HaloAlarmSheet and HaloQuietHoursSheet boards): Funnel Display Light, the chosen number at 48
 * on a #17181C pill 64 tall, its neighbours at 32 and 40% white, the next ones at 24 and 18%. The hour and the minute
 * wheel sit either side of a colon; a phone on a 12 hour clock gets a third, short wheel for AM and PM.
 */

private val RowHeight = 56.dp
private const val VISIBLE_PAD = 2
private const val HOURS_A_DAY = 24
private const val HALF_DAY = 12
private const val MINUTES_AN_HOUR = 60
private const val MINUTE_STEP = 5
private val HourWheelWidth = 96.dp
private val MeridiemWheelWidth = 84.dp
private val UnitWidth = 40.sp
private val UnitTuck = (-4).sp

/** A wheel's number as two digits. */
private fun two(n: Int) = n.toString().padStart(2, '0')

/**
 * The time of day in minutes after midnight, [initial] to start with, [onChange] on every change. Minutes step by 5, or by 1
 * when [initial] isn't on a 5 (an alarm Zepp set to 06:42 keeps its minute).
 */
@Composable
internal fun TimeWheels(initial: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, use24Hour: Boolean = ClockSetting.use24Hour) {
    var hour by rememberSaveable { mutableIntStateOf(initial / MINUTES_AN_HOUR) }
    var minute by rememberSaveable { mutableIntStateOf(initial % MINUTES_AN_HOUR) }
    val minuteStep = remember { if (initial % MINUTES_AN_HOUR % MINUTE_STEP == 0) MINUTE_STEP else 1 }
    // Read here, not only in the wheels' own scope or the effect, so a scroll runs the effect again.
    val picked = hour * MINUTES_AN_HOUR + minute
    SideEffect { onChange(picked) }
    WheelBand(modifier) {
        if (use24Hour) {
            Wheel((0 until HOURS_A_DAY).toList(), hour, { hour = it }, ::two, Modifier.width(HourWheelWidth))
        } else {
            // 12 first, then 1 to 11: the hour within its half of the day.
            val twelve = listOf(HALF_DAY) + (1 until HALF_DAY)
            Wheel(
                twelve, if (hour % HALF_DAY == 0) HALF_DAY else hour % HALF_DAY,
                { hour = it % HALF_DAY + hour / HALF_DAY * HALF_DAY }, ::two, Modifier.width(HourWheelWidth),
            )
        }
        Text(":", Modifier.padding(horizontal = Space.S8), color = Color.White, style = GlowType.figureLarge)
        Wheel((0 until MINUTES_AN_HOUR step minuteStep).toList(), minute, { minute = it }, ::two, Modifier.width(HourWheelWidth))
        if (!use24Hour) {
            val names = remember { DateFormatSymbols.getInstance().amPmStrings }
            Wheel(
                listOf(0, 1), hour / HALF_DAY, { hour = hour % HALF_DAY + it * HALF_DAY }, { names[it] },
                Modifier.width(MeridiemWheelWidth),
            )
        }
    }
}

/**
 * Wheels side by side in the middle, the chosen row of each on one grey band. The whole band is theirs to touch: a swipe
 * beside the numbers turns the nearest wheel, and one past a wheel's end stops there instead of pulling the sheet down.
 */
@Composable
internal fun WheelBand(modifier: Modifier = Modifier, wheels: @Composable WheelScope.() -> Unit) {
    val touch = remember { WheelTouch() }
    Box(modifier.fillMaxWidth().nestedScroll(KeepScroll).padding(vertical = Space.S4), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(64.dp).clip(GlowLayout.TileShape).background(Greys.Control))
        // Under the wheels, so it only gets what falls beside them. A screen reader scrolls the wheels themselves.
        Box(
            Modifier.matchParentSize().clearAndSetSemantics { }
                .pointerInput(touch) {
                    awaitEachGesture { touch.hold(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.x) }
                }
                .scrollable(touch, Orientation.Vertical, reverseDirection = true, flingBehavior = touch),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            remember(this) { WheelScope(this, touch) }.wheels()
        }
    }
}

/** Where a [Wheel] can be: in a [WheelBand], which hands it the swipes beside it. */
@Stable
internal class WheelScope(row: RowScope, val touch: WheelTouch) : RowScope by row

/** Takes what a wheel leaves of a swipe or a fling, so none of it reaches the sheet. */
private object KeepScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/** Scrolls the wheel nearest to where the finger went down. */
@Stable
internal class WheelTouch : ScrollableState, FlingBehavior {
    /** A wheel in the band, and where it is across it. */
    class Reach(val state: LazyListState, val fling: FlingBehavior) {
        var left = 0f
        var right = 0f
    }

    private val wheels = mutableListOf<Reach>()
    private var held: Reach? = null

    fun add(wheel: Reach) {
        wheels += wheel
    }

    fun remove(wheel: Reach) {
        wheels -= wheel
        if (held === wheel) held = null
    }

    /** The finger went down at [x]. */
    fun hold(x: Float) {
        held = wheels.minByOrNull { maxOf(it.left - x, x - it.right) }
    }

    override val isScrollInProgress: Boolean get() = held?.state?.isScrollInProgress ?: false

    override fun dispatchRawDelta(delta: Float): Float = held?.state?.dispatchRawDelta(delta) ?: 0f

    override suspend fun scroll(scrollPriority: MutatePriority, block: suspend ScrollScope.() -> Unit) {
        held?.state?.scroll(scrollPriority, block)
    }

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float =
        held?.let { with(it.fling) { performFling(initialVelocity) } } ?: initialVelocity
}

/**
 * Number wheels with their [unit] right after them in grey, on the chosen number's baseline. As much room is kept before
 * them, so the number stays in the middle of the band (HaloWeightSheet and HaloBuzzLengthSheet boards). A last wheel as
 * wide as its digits, or with them at its end, keeps the unit next to the number.
 */
@Composable
internal fun NumberWheels(unit: String, modifier: Modifier = Modifier, wheels: @Composable WheelScope.() -> Unit) = WheelBand(modifier) {
    val width = with(LocalDensity.current) { UnitWidth.toDp() }
    Spacer(Modifier.width(width))
    wheels()
    // The space is in the number's own size: it is the gap, and it puts the small unit on the number's baseline.
    val text = buildAnnotatedString {
        withStyle(SpanStyle(letterSpacing = UnitTuck)) { append(" ") }
        withStyle(GlowType.body.toSpanStyle().copy(color = GlowType.noteColor)) { append(unit) }
    }
    Text(text, Modifier.width(width), style = GlowType.wheelChosen, maxLines = 1, softWrap = false)
}

/**
 * One wheel: [values] with the [chosen] one centred, snapping to each. Scrolling reports the centred value to [onPick].
 * [align] is where the numbers sit across it: against the point, on either side of one.
 */
@Composable
internal fun WheelScope.Wheel(
    values: List<Int>, chosen: Int, onPick: (Int) -> Unit, label: (Int) -> String, modifier: Modifier = Modifier,
    align: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val start = remember { values.indexOf(chosen).coerceAtLeast(0) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    // Two blank rows lead and trail, so the first and last value can reach the middle.
    val centre by remember {
        derivedStateOf {
            val px = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
            (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset * 2 >= px) 1 else 0).coerceIn(0, values.lastIndex)
        }
    }
    val pick by rememberUpdatedState(onPick)
    // Watched, not read in a SideEffect: a scroll doesn't run that again, so the pick never left the wheel.
    LaunchedEffect(state, values) { snapshotFlow { centre }.collect { c -> values.getOrNull(c)?.let { pick(it) } } }
    val fling = rememberSnapFlingBehavior(state)
    val reach = remember(state, fling) { WheelTouch.Reach(state, fling) }
    DisposableEffect(touch, reach) {
        touch.add(reach)
        onDispose { touch.remove(reach) }
    }
    LazyColumn(
        modifier.height(RowHeight * (2 * VISIBLE_PAD + 1)).onPlaced {
            val at = it.boundsInParent()
            reach.left = at.left
            reach.right = at.right
        },
        state = state, flingBehavior = fling,
        horizontalAlignment = align,
    ) {
        items(values.size + 2 * VISIBLE_PAD) { i ->
            val v = i - VISIBLE_PAD
            Box(Modifier.height(RowHeight), contentAlignment = Alignment.Center) {
                if (v in values.indices) {
                    val (style, alpha) = when (abs(v - centre)) {
                        0 -> GlowType.wheelChosen to 1f
                        1 -> GlowType.wheelNear to GlowType.WHEEL_NEAR_ALPHA
                        else -> GlowType.wheelFar to GlowType.WHEEL_FAR_ALPHA
                    }
                    Text(label(values[v]), Modifier.alpha(alpha), color = Color.White, style = style, maxLines = 1)
                }
            }
        }
    }
}
