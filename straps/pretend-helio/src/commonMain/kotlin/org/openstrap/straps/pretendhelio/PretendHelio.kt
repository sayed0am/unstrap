package org.openstrap.straps.pretendhelio

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.strap.Advert
import org.openstrap.core.strap.Battery
import org.openstrap.core.strap.BluetoothCharacteristic
import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.bytesOf
import org.openstrap.protocol.crypto.crc32
import org.openstrap.protocol.helio.HelioBluetooth
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.history.FetchCodec
import org.openstrap.protocol.history.GdspTime
import org.openstrap.protocol.services.ConnectCodec
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.u16
import org.openstrap.protocol.u8
import org.openstrap.straps.testing.PretendLink
import org.openstrap.straps.testing.StrapBench
import kotlin.time.Instant

/**
 * One connection to a pretend Helio Strap over the real Bluetooth layout: login, encrypted battery, live heart rate and
 * [history]. Like the real one it asks for a fresh login each time, so a reconnect needs a new one of these.
 */
class PretendHelio(
    private val history: PretendHistory,
    /** Whether history is asked for over the channel, as firmware 3.27 does, or over its own characteristic. */
    historyOnChannel: Boolean = true,
) : StrapBench {
    override val advert = Advert("Amazfit Helio Strap")
    override val key = KEY.hexToBytes()

    /** As [SimulatedStrap] answers. */
    override val battery = Battery(77, charging = false)
    override val firmware = "3.27.0.1"

    override val link = PretendLink(
        mapOf(
            HelioBluetooth.CHANNEL_CONTROL to null,
            HelioBluetooth.CHANNEL_DATA to null,
            HelioBluetooth.HISTORY_CONTROL to null,
            HelioBluetooth.HISTORY_DATA to null,
            HelioBluetooth.SOFTWARE_REVISION to "$firmware\u0000".encodeToByteArray(),
        ),
        maxWriteSize = LONGEST_WRITE,
    )

    /** The live heart rate endpoints beside those every simulated strap has, and the history's. */
    private val strap = SimulatedStrap(key, moreServices = "1D00 00 4800 00" + if (historyOnChannel) " 4B00 00" else "")
    private var streaming = false
    private var pending = ByteArray(0)

    /** A history request that came over the channel: its answer waits until the message itself is dealt with. */
    private var asked: ByteArray? = null

    init {
        strap.sendControl = { link.send(HelioBluetooth.CHANNEL_CONTROL, it) }
        strap.sendData = { link.send(HelioBluetooth.CHANNEL_DATA, it) }
        strap.answer = ::answer
        link.onWrite = ::written
    }

    private suspend fun written(characteristic: BluetoothCharacteristic, value: ByteArray) {
        when (characteristic) {
            HelioBluetooth.CHANNEL_CONTROL -> {
                strap.writeControl(value)
                asked?.let { request ->
                    asked = null
                    sendPending(request)
                    strap.push(Endpoints.HISTORY, historyReply(request))
                }
            }
            HelioBluetooth.CHANNEL_DATA -> strap.writeData(value)
            HelioBluetooth.HISTORY_CONTROL -> {
                sendPending(value)
                link.send(HelioBluetooth.HISTORY_CONTROL, historyReply(value))
            }
            else -> error("$characteristic isn't written to")
        }
    }

    private fun answer(endpoint: Int, payload: ByteArray): ByteArray? = when (endpoint) {
        Endpoints.CONNECT -> ByteWriter().u8(2).u16(LONGEST_WRITE).toByteArray().takeIf { payload.contentEquals(ConnectCodec.MTU_QUERY) }
        Endpoints.OPEN_APP -> "05 00".hexToBytes()
        Endpoints.HEART_RATE -> {
            streaming = payload.u8(1) == 1
            "04 01".hexToBytes()
        }
        Endpoints.HISTORY -> {
            asked = payload
            null
        }
        else -> null
    }

    override suspend fun beat(bpm: Int) {
        if (streaming) strap.push(Endpoints.HEART_RATE, byteArrayOf(LIVE_PUSH, bpm.toByte(), 0))
    }

    /** The sign of life the real strap sends about every 6 hours, which is when the app syncs. */
    suspend fun ping() = strap.ping()

    /** The strap says it has something new of [type]. */
    suspend fun newData(type: Int) = strap.push(Endpoints.HISTORY, bytesOf(FetchCodec.NOTIFY_DATA_AVAILABLE, type))

    private suspend fun sendPending(request: ByteArray) {
        if (request.u8(0) != FetchCodec.OP_TRANSFER) return
        pending.toList().chunked(PACKET).forEachIndexed { i, part ->
            link.send(HelioBluetooth.HISTORY_DATA, byteArrayOf(i.toByte()) + part.toByteArray())
        }
    }

    /** The strap's side of a history fetch (docs/protocol.md, "History"). */
    private fun historyReply(request: ByteArray): ByteArray = when (val op = request.u8(0)) {
        FetchCodec.OP_QUERY_VERSION -> reply(op).u8(1).u8(1).u16(history.types.size)
            .apply { history.types.forEach { u8(it).u8(1) } }.toByteArray()
        FetchCodec.OP_START -> start(request)
        FetchCodec.OP_TRANSFER -> reply(op).u32(crc32(pending)).toByteArray()
        else -> reply(op).toByteArray()
    }

    private fun start(request: ByteArray): ByteArray {
        val since = sinceOf(request)
        val chunk = history.records(request.u8(1), since)
        pending = chunk.fold(ByteWriter()) { all, r -> all.bytes(r.second) }.toByteArray()
        val t = Instant.fromEpochSeconds(chunk.firstOrNull()?.first ?: since).toLocalDateTime(TimeZone.UTC)
        return reply(FetchCodec.OP_START).u32(pending.size.toLong())
            .u16(t.year).u8(t.month.number).u8(t.day).u8(t.hour).u8(t.minute).u8(t.second).u8(0).u8(0).toByteArray()
    }

    /** `01 type Y(2) M D h m s tz`. */
    // The places of the fields.
    @Suppress("MagicNumber")
    private fun sinceOf(request: ByteArray) = GdspTime(
        request.u16(2), request.u8(4), request.u8(5), request.u8(6), request.u8(7), request.u8(8), request[9].toInt(),
    ).toEpochSecond()

    private fun reply(op: Int) = ByteWriter().u8(FetchCodec.RESPONSE_FLAG).u8(op).u8(1)

    companion object {
        /** Opens a pretend strap and nothing else. */
        const val KEY = "3c4a6f0e9b1d22e7a8c5f01b6d9e4a77"

        /** What one packet of history carries beside its number. */
        private const val PACKET = 19
        private const val LIVE_PUSH: Byte = 5

        /** What firmware 3.27 answers to the question of how much one write may carry. */
        private const val LONGEST_WRITE = 244
    }
}
