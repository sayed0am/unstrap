package org.openstrap.protocol.helio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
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
import org.openstrap.protocol.services.LiveHeartRate as Commands

/** The Helio's live heart rate: the channel push (0x0048), or the standard 2A37 on a strap without it, as in Zepp 10.10.5. */
internal class HelioLiveHeartRate(
    private val session: ChannelSession,
    private val link: BluetoothLink,
    private val log: (String) -> Unit,
) : LiveHeartRate {
    private val onChannel get() = session.services.has(Endpoints.HEART_RATE)

    /**
     * A start or a keep-alive that failed is logged, and it goes on listening: the strap may send all the same, and only
     * the caller knows when nobody wants it any more.
     */
    // The catch-all rethrows a cancellation.
    @Suppress("SuspendFunSwallowedCancellation", "TooGenericExceptionCaught")
    override suspend fun stream(onReading: (HeartRateReading) -> Unit) = coroutineScope {
        val channel = onChannel
        try {
            if (channel) listenOnChannel(onReading) else listenToStandard(onReading)
            if (channel) openChannel() else openStandard()
            while (true) {
                delay(Commands.KEEP_ALIVE_MS)
                keepAlive(channel)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("live hr failed: $e")
            onReading(HeartRateReading(null))
        }
        awaitCancellation()
    }

    private suspend fun openChannel() {
        // Zepp's `az5`: up to 15 s for the open's answer, and 0x0048 only once it is `05 00`.
        val opened = session.request(Endpoints.OPEN_APP, Commands.OPEN, OPEN_TIMEOUT_MS) { it.u8(0) == OPEN_REPLY }
        log("live hr open: ${opened.toHex()}")
        check(opened.size >= 2 && opened.u8(1) == OPEN_OK) { "live hr open refused: ${opened.toHex()}" }
        val subscribed = session.request(Endpoints.HEART_RATE, Commands.SUBSCRIBE, SUBSCRIBE_TIMEOUT_MS) {
            it.u8(0) == SUBSCRIBE_REPLY
        }
        log("live hr subscribe: ${subscribed.toHex()}")
    }

    private suspend fun openStandard() {
        link.write(HelioBluetooth.HEART_RATE_CONTROL, Commands.LEGACY_START, withReply = true)
        log("live hr started via 2A39")
    }

    private suspend fun keepAlive(channel: Boolean) {
        if (channel) {
            // Zepp only logs the keep-alive's result: a failed one doesn't stop the stream.
            catching { session.send(Endpoints.OPEN_APP, Commands.KEEP_ALIVE) }.onFailure { log("live hr keep-alive failed: $it") }
        } else {
            link.write(HelioBluetooth.HEART_RATE_CONTROL, Commands.LEGACY_KEEP_ALIVE, withReply = true)
        }
    }

    private fun CoroutineScope.listenOnChannel(onReading: (HeartRateReading) -> Unit) {
        var pushes = 0
        launch(start = CoroutineStart.UNDISPATCHED) {
            session.messagesFor(Endpoints.HEART_RATE).collect { p ->
                if (pushes++ == 0) log("live hr: first push, ${p.size} bytes")
                Commands.parsePush(p)?.let { onReading(HeartRateReading(it)) }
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
    }
}
