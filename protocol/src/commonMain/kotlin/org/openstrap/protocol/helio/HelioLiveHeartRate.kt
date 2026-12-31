package org.openstrap.protocol.helio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.HeartRateMeasurement
import org.openstrap.core.strap.HeartRateReading
import org.openstrap.core.strap.LiveHeartRate
import org.openstrap.core.strap.StandardBluetooth
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.catching
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.toHex
import org.openstrap.protocol.u8
import kotlin.concurrent.Volatile
import org.openstrap.protocol.services.LiveHeartRate as Commands

/** The Helio's live heart rate: the channel push (0x0048), or the standard 2A37 on a strap without it, as in Zepp 10.10.5. */
internal class HelioLiveHeartRate(
    private val session: ChannelSession,
    private val link: BluetoothLink,
    private val log: (String) -> Unit,
) : LiveHeartRate {
    private val onChannel get() = session.services.has(Endpoints.HEART_RATE)

    /** The open stream has brought a heart rate, so it runs whatever the strap answered to the start. */
    @Volatile private var heard = false

    /** It ends only when it is cancelled: a start that failed is tried again, and a failed keep-alive only logged. */
    override suspend fun stream(onReading: (HeartRateReading) -> Unit) = coroutineScope {
        val channel = onChannel
        heard = false
        if (channel) listenOnChannel(onReading) else listenToStandard(onReading)
        startUntilItRuns(channel)
        while (true) {
            delay(Commands.KEEP_ALIVE_MS)
            // Zepp only logs the keep-alive's result: a failed one doesn't stop the stream.
            catching { keepAlive(channel) }.onFailure { log("live hr keep-alive failed: $it") }
        }
    }

    /**
     * Starts the stream, and again after a wait each time it fails, for as long as something uses it: the strap runs no
     * session of its own for a walk, run, treadmill or cycling, so this stream is all the heart rate they have.
     */
    private suspend fun startUntilItRuns(channel: Boolean) {
        var tries = 0
        while (true) {
            val started = catching { if (channel) openChannel() else openStandard() }
                .onFailure { log("live hr start failed: $it") }.getOrDefault(false)
            if (started || heard) return
            val wait = RETRY_WAITS_MS[tries.coerceAtMost(RETRY_WAITS_MS.lastIndex)]
            tries++
            log("live hr not started, try ${tries + 1} in $wait ms")
            delay(wait)
            if (heard) return
        }
    }

    /**
     * The 0x001D open, then the 0x0048 subscribe; true once the strap accepts the subscribe. Zepp's `az5` gives up unless
     * the open answers `05 00` within 15 s. Here a refused or missing answer is only logged, since the strap sends heart
     * rate on the subscribe alone.
     */
    private suspend fun openChannel(): Boolean {
        catching { session.request(Endpoints.OPEN_APP, Commands.OPEN, OPEN_TIMEOUT_MS) { it.isNotEmpty() && it.u8(0) == OPEN_REPLY } }
            .onSuccess {
                val ok = it.size >= 2 && it.u8(1) == OPEN_OK
                log(if (ok) "live hr open: ${it.toHex()}" else "live hr open refused: ${it.toHex()}, subscribing anyway")
            }
            .onFailure { log("live hr open failed, subscribing anyway: $it") }
        val subscribed = session.request(Endpoints.HEART_RATE, Commands.SUBSCRIBE, SUBSCRIBE_TIMEOUT_MS) {
            it.isNotEmpty() && it.u8(0) == SUBSCRIBE_REPLY
        }
        log("live hr subscribe: ${subscribed.toHex()}")
        return subscribed.size >= 2 && subscribed.u8(1) == SUBSCRIBE_OK
    }

    private suspend fun openStandard(): Boolean {
        link.write(HelioBluetooth.HEART_RATE_CONTROL, Commands.LEGACY_START, withReply = true)
        log("live hr started via 2A39")
        return true
    }

    private suspend fun keepAlive(channel: Boolean) {
        if (channel) {
            session.send(Endpoints.OPEN_APP, Commands.KEEP_ALIVE)
        } else {
            link.write(HelioBluetooth.HEART_RATE_CONTROL, Commands.LEGACY_KEEP_ALIVE, withReply = true)
        }
    }

    private fun CoroutineScope.listenOnChannel(onReading: (HeartRateReading) -> Unit) {
        // The subscribe's own answer comes here too, so the first push with and without a reading are logged by themselves:
        // they tell a stream that never started from a strap that can't read the pulse. Never the number itself, as people
        // share the log.
        var emptyLogged = false
        launch(start = CoroutineStart.UNDISPATCHED) {
            session.messagesFor(Endpoints.HEART_RATE).collect { p ->
                if (p.isEmpty() || p.u8(0) != PUSH) return@collect
                val bpm = Commands.parsePush(p)
                if (bpm != null && !heard) {
                    log("live hr: first reading, ${p.size} bytes")
                    heard = true
                } else if (bpm == null && !emptyLogged) {
                    emptyLogged = true
                    log("live hr: the strap sends no reading, ${p.size} bytes")
                }
                if (bpm != null) onReading(HeartRateReading(bpm))
            }
        }
        // A run of keep-alives is answered alike; log the answer each time it changes (`05 00` open, `05 03` closed).
        var last: String? = null
        launch(start = CoroutineStart.UNDISPATCHED) {
            session.messagesFor(Endpoints.OPEN_APP).collect { p ->
                val hex = p.toHex()
                if (p.isNotEmpty() && p.u8(0) == OPEN_REPLY && hex != last) {
                    last = hex
                    log("live hr 001d < $hex")
                }
            }
        }
    }

    /**
     * Never beside the channel: Zepp builds one path per connection and subscribes to 2A37 only on a strap without
     * 0x0048 (`srg0.h`; its 2A37 class `gok` exists only inside the GATT path `dok`).
     */
    private suspend fun CoroutineScope.listenToStandard(onReading: (HeartRateReading) -> Unit) {
        var measurements = 0
        launch(start = CoroutineStart.UNDISPATCHED) {
            link.valuesOf(StandardBluetooth.HEART_RATE).collect { value ->
                if (measurements++ == 0) log("live hr: first 2A37 value, ${value.size} bytes")
                HeartRateMeasurement.parse(value)?.let(onReading)
            }
        }
        catching { link.listen(StandardBluetooth.HEART_RATE) }.onFailure { log("2A37 subscribe failed: $it") }
    }

    override suspend fun stop() {
        if (onChannel) {
            session.send(Endpoints.OPEN_APP, Commands.CLOSE)
            session.send(Endpoints.HEART_RATE, Commands.UNSUBSCRIBE)
        } else {
            link.write(HelioBluetooth.HEART_RATE_CONTROL, Commands.LEGACY_STOP, withReply = true)
        }
    }

    private companion object {
        const val OPEN_TIMEOUT_MS = 15_000L
        const val OPEN_OK = 0x00
        const val SUBSCRIBE_TIMEOUT_MS = 5_000L
        const val OPEN_REPLY = 0x05
        const val SUBSCRIBE_REPLY = 0x04
        const val SUBSCRIBE_OK = 0x01
        const val PUSH = 0x05

        /** The waits between tries to start, the last one for every try after it. */
        val RETRY_WAITS_MS = longArrayOf(2_000, 5_000, 10_000, 30_000)
    }
}
