package org.openstrap.app.device

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.core.catching
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.LiveHeartRate
import org.openstrap.protocol.services.SportSession
import org.openstrap.protocol.toHex

/**
 * Live heart rate from the strap, whichever way it sends it ([LiveHeartRate]). As in Zepp 10.10.5 it streams only while
 * something uses it ([wanted]): a screen that shows it, with the app in front, or a workout recording. Never just
 * because the strap connected. There is no switch for it, as in Zepp: the strap's own measuring is set by its monitor
 * frequency.
 */
// One setter per reason to stream, as StrapController has them, plus start, stop and the reading.
@Suppress("TooManyFunctions")
internal class LiveHeartRateStream(
    private val scope: CoroutineScope,
    private val link: LiveLink,
    private val connection: StateFlow<ConnectionState>,
    private val firmwareUpdating: StateFlow<Boolean>,
    private val log: (String) -> Unit,
    private val clock: () -> Long = android.os.SystemClock::elapsedRealtime,
) {
    val liveHeartRate = MutableStateFlow<Int?>(null)
    val heartRateReadings = MutableSharedFlow<Int>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Which of the strap's heart rate sources is shown and recorded ([HeartRateSources]); guarded by itself. */
    private val sources = HeartRateSources()

    /** Where a heart rate came from, for the log. */
    private enum class Source { STREAM, SESSION }

    /** Why live HR is wanted, besides a screen showing it: the app in front, or a workout recording. */
    private enum class Reason { AppVisible, Workout }

    private val reasons = MutableStateFlow<Set<Reason>>(emptySet())

    /** The screens showing live HR now, each by its own key (Zepp's HeartRateCenter consumers). */
    private val screens = MutableStateFlow<Set<Any>>(emptySet())

    /** A workout records it, or a screen shows it with the app in front. */
    private fun wanted(r: Set<Reason>, shown: Set<Any>) = Reason.Workout in r || (Reason.AppVisible in r && shown.isNotEmpty())

    /** Bumped by each new connection, so a stream is opened again even when the link dropped and came back unseen. */
    private val connects = MutableStateFlow(0)

    /** True from the first command of a stream to the end of its stop, so a stop is sent only for a stream that opened. */
    private val wireOpen = MutableStateFlow(false)

    /** What the open stream was asked of, for its stop. Touched by the one coroutine in [follow] only. */
    private var open: LiveHeartRate? = null

    /** What [follow] acts on: stream or not, on which connection. */
    private data class Plan(val stream: Boolean, val connect: Int)

    init {
        // One ordered coroutine owns the wire: collectLatest ends a stream (cancelled, then joined) before the next
        // block starts, so a stop and a start can't cross, and a failed flash that ends firmwareUpdating restarts it.
        scope.launch {
            combine(reasons, screens, connection, firmwareUpdating, connects) { r, shown, c, fw, n ->
                Plan(wanted(r, shown) && c is ConnectionState.Connected && !fw, n)
            }.distinctUntilChanged().collectLatest { follow(it) }
        }
    }

    fun setAppVisible(visible: Boolean) { set(Reason.AppVisible, visible) }

    /** Called with true at each workout's start, also when the one before left the stream on. */
    fun setWorkoutActive(active: Boolean) {
        if (active) {
            synchronized(sources) { sources.newWorkout() }
            frameLog = FrameLog()
        }
        if (set(Reason.Workout, active)) log(if (active) "workout started: live hr stays on in the background" else "workout ended")
    }

    /** A screen showing live HR came or went. */
    fun showOnScreen(key: Any, shown: Boolean) {
        screens.update { if (shown) it + key else it - key }
    }

    /** True when [reason] changed. */
    private fun set(reason: Reason, on: Boolean): Boolean {
        var changed = false
        reasons.update { current ->
            changed = (reason in current) != on
            if (on) current + reason else current - reason
        }
        return changed
    }

    /**
     * A new connection, set up but not yet shown as Connected: starts again if something still uses it, as Zepp's `uyl.f`
     * restarts its consumers.
     */
    fun onConnected() {
        connects.update { it + 1 }
    }

    /** The link ended: the stream with it. */
    fun onLinkEnded() {
        liveHeartRate.value = null
        synchronized(sources) { sources.reset() }
    }

    /**
     * Stops streaming and returns once the strap has been told (or a few seconds passed), for a firmware update, which
     * sets [firmwareUpdating] first: the stream follows it on its own, and starts again if the update fails.
     */
    suspend fun pause() {
        withTimeoutOrNull(PAUSE_WAIT_MS) { wireOpen.first { !it } }
    }

    private suspend fun follow(plan: Plan) {
        if (plan.stream) stream() else closeWire()
    }

    /** Tells the strap to stop, if a stream was opened and the link is still up. Not cancellable: both commands go out. */
    private suspend fun closeWire() {
        liveHeartRate.value = null
        val live = open
        open = null
        if (!wireOpen.value) return
        withContext(NonCancellable) {
            if (connection.value is ConnectionState.Connected) {
                catching { live?.stop() }.onFailure { log("live hr stop failed: $it") }
            }
            wireOpen.value = false
        }
    }

    // The catch-all rethrows a cancellation, and a failed stream only stops showing live HR.
    @Suppress("SuspendFunSwallowedCancellation", "TooGenericExceptionCaught")
    private suspend fun stream() {
        liveHeartRate.value = null
        val live = link.activeStrap?.liveHeartRate ?: return
        synchronized(sources) { sources.reset() }
        open = live
        wireOpen.value = true
        coroutineScope {
            launch { clearWhenStale() }
            try {
                live.stream { offer(it.bpm) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                log("live hr failed: $e")
                liveHeartRate.value = null
            }
        }
    }

    /**
     * A `12` or `14` frame of the strap's workout session (0x0019), [raw] as it came: whether the strap is off the arm, and
     * the heart rate only while the live stream is silent ([HeartRateSources]). It arrives through [StrapManager] whether
     * or not this stream runs.
     */
    fun onSessionData(data: SportSession.Push.Data, raw: ByteArray) {
        if (frameLog.wants(data, raw)) {
            log("sport session frame, ${data.masks} masks, hr ${data.heartRate ?: if (data.noReading) "0" else "none"}: ${raw.toHex()}")
        }
        val decision = synchronized(sources) {
            sources.offerSession(data.heartRate, data.noReading, plain = data.masks == 1, now = clock())
        }
        act(Source.SESSION, decision)
    }

    @Volatile private var frameLog = FrameLog()

    /**
     * Which of a workout's session frames are logged, one a second being too many for the kept log: the first, the first
     * with a heart rate, and each new set of fields, up to [MAX_LINES]. Their layout per sport is still being learned.
     */
    private class FrameLog {
        private val masks = HashSet<List<Long>>()
        private var heartRate = false
        private var lines = 0

        fun wants(data: SportSession.Push.Data, raw: ByteArray): Boolean {
            // The workout's first frame is always a new set of fields.
            val newFields = masks.add(SportSession.dataMasks(raw).orEmpty())
            val firstHeartRate = data.heartRate != null && !heartRate
            if (firstHeartRate) heartRate = true
            return (lines < MAX_LINES && (newFields || firstHeartRate)).also { if (it) lines++ }
        }
    }

    /** A reading of the live stream, null when the strap says it has none. */
    private fun offer(bpm: Int?) = act(Source.STREAM, synchronized(sources) { sources.offer(bpm, noReading = bpm == null, clock()) })

    private fun act(source: Source, decision: HeartRateSources.Decision) {
        when (decision) {
            is HeartRateSources.Decision.Reading -> onReading(decision.bpm)
            HeartRateSources.Decision.NoReading -> {
                if (liveHeartRate.value != null) log("live hr: no reading from the strap ($source)")
                liveHeartRate.value = null
            }
            HeartRateSources.Decision.Ignore -> Unit
        }
    }

    /** A number no source has refreshed for [HeartRateSources.STALE_MS] is cleared rather than left on screen. */
    private suspend fun clearWhenStale() {
        while (true) {
            delay(STALE_CHECK_MS)
            val stale = synchronized(sources) { sources.isStale(clock()).also { if (it) sources.cleared() } }
            if (stale && liveHeartRate.value != null) {
                log("live hr: no reading for ${HeartRateSources.STALE_MS} ms, cleared")
                liveHeartRate.value = null
            }
        }
    }

    /**
     * Shown live, and recorded during a workout; the strap also records per-second HR itself and history sync stores it.
     * Called directly only by the emulator's simulated strap.
     */
    fun onReading(bpm: Int) {
        liveHeartRate.value = bpm
        heartRateReadings.tryEmit(bpm)
    }

    private companion object {
        const val STALE_CHECK_MS = 2_000L
        const val PAUSE_WAIT_MS = 5_000L
        const val MAX_LINES = 10
    }
}
