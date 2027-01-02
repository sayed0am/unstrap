package org.openstrap.app.device

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openstrap.app.ble.GattClient
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.HeartRateReading
import org.openstrap.core.strap.LiveHeartRate
import org.openstrap.core.strap.Strap
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.services.SportSession

/** Live HR's reasons: the workout and the screen are separate, and a pause with nothing open doesn't wait. */
class LiveHeartRateStreamTest {
    private val noLink = object : LiveLink {
        override val session: ChannelSession? = null
        override val gatt: GattClient? = null
        override val strap: Strap? = null
        override val activeStrap: Strap? = null
        override val activeSession: ChannelSession? = null
    }

    @Test
    fun theWorkoutAndTheScreenAreSeparateReasons() = runTest {
        val log = mutableListOf<String>()
        val live = LiveHeartRateStream(
            backgroundScope, noLink, MutableStateFlow(ConnectionState.Disconnected), MutableStateFlow(false), { log += it }, clock = { 0L },
        )
        live.setAppVisible(true)
        live.setWorkoutActive(true)
        live.setWorkoutActive(true)
        live.setAppVisible(false)
        live.setWorkoutActive(false)
        // Each change of the workout is logged once, whatever else is on.
        assertEquals(listOf("workout started: live hr stays on in the background", "workout ended"), log)
    }

    /** How often a stream is opened on a connect, with [announce] telling it of the new connection and its state. */
    private fun opens(announce: (LiveHeartRateStream, MutableStateFlow<ConnectionState>, () -> Unit) -> Unit): Int {
        var opens = 0
        runTest {
            val state = MutableStateFlow<ConnectionState>(ConnectionState.Authenticating)
            val link = object : LiveLink by noLink {
                override val activeStrap: Strap? get() { opens++; return null }
            }
            val live = LiveHeartRateStream(backgroundScope, link, state, MutableStateFlow(false), {}, clock = { 0L })
            live.setWorkoutActive(true)
            runCurrent()
            announce(live, state) { runCurrent() }
            runCurrent()
        }
        return opens
    }

    @Test
    fun aConnectOpensTheStreamOnce() {
        assertEquals(1, opens { live, state, settle -> live.onConnected(); settle(); state.value = ConnectionState.Connected(64, null) })
    }

    @Test
    fun aLinkThatCameBackUnseenOpensItAgain() {
        assertEquals(2, opens { live, state, settle ->
            live.onConnected()
            state.value = ConnectionState.Connected(64, null)
            settle()
            // Dropped and back before the stream saw any other state.
            live.onConnected()
        })
    }

    /** A session frame every second would push everything else out of the kept log, so a workout logs only a few. */
    @Test
    fun aWorkoutLogsItsFirstSessionFrameAndTheFirstWithAHeartRate() = runTest {
        val log = mutableListOf<String>()
        val live = LiveHeartRateStream(
            backgroundScope, noLink, MutableStateFlow(ConnectionState.Disconnected), MutableStateFlow(false), { log += it }, clock = { 0L },
        )
        fun frame(hex: String) = hex.hexToBytes().let { live.onSessionData(SportSession.parsePush(it) as SportSession.Push.Data, it) }
        fun frames() = log.filter { it.startsWith("sport session") }
        repeat(2) {
            log.clear()
            live.setWorkoutActive(true)
            frame("14 00 24010086 01000000 01000000 00 00000000 00 00 00000000")
            repeat(100) { frame("14 00 24010086 01000000 2c010000 95 08000000 73 b5 07000000") }
            assertEquals(
                listOf(
                    "sport session frame, 2 masks, hr 0: 14002401008601000000010000000000000000000000000000",
                    "sport session frame, 2 masks, hr 149: 140024010086010000002c010000950800000073b507000000",
                ),
                frames(),
            )
        }
        // Other fields are worth a line too.
        frame("14 00 24010006 4b000000 89 08000000 73 89")
        assertEquals(3, frames().size)
    }

    /** Issue 150, from the strap's stream to what a workout records: the session frames only say when it is off the arm. */
    @Test
    fun aWorkoutRecordsTheLiveStreamAndNotTheSessionFrames() = runTest {
        val beats = MutableSharedFlow<Int?>()
        var stops = 0
        val strap = object : Strap {
            override val connected = MutableStateFlow(true)
            override suspend fun open(scope: CoroutineScope) = Unit
            override suspend fun battery() = null
            override suspend fun firmware() = null
            override val liveHeartRate = object : LiveHeartRate {
                override suspend fun stream(onReading: (HeartRateReading) -> Unit) = beats.collect { onReading(HeartRateReading(it)) }
                override suspend fun stop() { stops++ }
            }
        }
        val link = object : LiveLink by noLink {
            override val activeStrap = strap
        }
        val live = LiveHeartRateStream(
            backgroundScope, link, MutableStateFlow(ConnectionState.Connected(64, null)), MutableStateFlow(false), {},
            clock = { testScheduler.currentTime },
        )
        val recorded = mutableListOf<Int>()
        backgroundScope.launch { live.heartRateReadings.collect { recorded += it } }
        fun frame(hex: String) = hex.hexToBytes().let { live.onSessionData(SportSession.parsePush(it) as SportSession.Push.Data, it) }
        live.setWorkoutActive(true)
        runCurrent()
        beats.emit(149)
        frame("14 00 24010006 4b000000 5f 08000000 73 5f")
        runCurrent()
        assertEquals(149, live.liveHeartRate.value)
        // Off the arm: the number the stream is stuck on is neither shown nor recorded.
        frame("14 00 24010006 4c000000 00 08000000 73 00")
        beats.emit(80)
        runCurrent()
        assertEquals(null, live.liveHeartRate.value)
        assertEquals(listOf(149), recorded)
        assertEquals(0, stops)
        live.setWorkoutActive(false)
        runCurrent()
        assertEquals("the strap is told to stop once the workout ends", 1, stops)
    }

    @Test
    fun pauseReturnsAtOnceWhenNothingIsOpen() = runTest {
        val live = LiveHeartRateStream(
            backgroundScope, noLink, MutableStateFlow(ConnectionState.Disconnected), MutableStateFlow(false), {}, clock = { 0L },
        )
        live.pause()
    }
}
