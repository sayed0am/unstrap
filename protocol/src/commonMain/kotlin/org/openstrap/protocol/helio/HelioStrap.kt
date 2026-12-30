package org.openstrap.protocol.helio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transform
import org.openstrap.core.strap.Advert
import org.openstrap.core.strap.Battery
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.HrvMeasure
import org.openstrap.core.strap.LiveHeartRate
import org.openstrap.core.strap.Pairing
import org.openstrap.core.strap.Reading
import org.openstrap.core.strap.ReadingFact
import org.openstrap.core.strap.Strap
import org.openstrap.core.strap.StrapFacts
import org.openstrap.core.strap.StrapKind
import org.openstrap.core.strap.SyncCall
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.catching
import org.openstrap.protocol.hex
import org.openstrap.protocol.history.FetchCodec
import org.openstrap.protocol.history.GdspMessage
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.services.BatteryInfo
import org.openstrap.protocol.services.ConnectCodec
import org.openstrap.protocol.services.DeviceFeatures
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.sync.HelioHistory
import org.openstrap.protocol.toHex
import org.openstrap.protocol.u8

/** The Amazfit Helio Strap. */
object HelioKind : StrapKind {
    override val id = "helio"
    override val name = "Amazfit Helio Strap"
    override val pairing = Pairing.Key(bytes = 16)

    /** Names the official app accepts for it (codename "Stuttgart"). */
    private val NAMES = listOf("Amazfit Helio Strap", "Stuttgart")
    private const val MINUTE = 60

    /**
     * How often comes from the records themselves (analysis of firmware 3.20 to 3.27): heart rate each second, the
     * activity and skin temperature types a value a minute. Nobody has measured how much a reading wobbles yet.
     */
    override val facts = StrapFacts(
        readings = mapOf(
            Reading.HEART_RATE to ReadingFact(everySeconds = 1),
            Reading.STEPS to ReadingFact(everySeconds = MINUTE),
            Reading.MOVEMENT to ReadingFact(everySeconds = MINUTE),
            Reading.SKIN_TEMPERATURE to ReadingFact(everySeconds = MINUTE),
            Reading.RESTING_HEART_RATE to ReadingFact(),
            Reading.HRV to ReadingFact(),
            Reading.SLEEP to ReadingFact(),
            Reading.BLOOD_OXYGEN to ReadingFact(),
            Reading.BREATHING_RATE to ReadingFact(),
        ),
        hrv = setOf(HrvMeasure.RMSSD, HrvMeasure.SDNN),
        ownSleepStages = true,
    )

    override fun recognises(advert: Advert): Boolean = NAMES.any { advert.name?.startsWith(it) == true }

    override fun strap(link: BluetoothLink, key: ByteArray?, log: (String) -> Unit) = HelioStrap(link, key, log)
}

/**
 * One connection to a Helio Strap. Alarms, buzzing, settings, workouts and firmware updates aren't part of the strap
 * contract yet, so the app still reaches them through [session].
 */
// The contract's own functions, and the few questions only a Helio is asked.
@Suppress("TooManyFunctions")
class HelioStrap(
    private val link: BluetoothLink,
    private val key: ByteArray?,
    private val log: (String) -> Unit = {},
) : Strap {
    val channel = HelioChannelLink(link)
    val session = ChannelSession(channel, log)

    override val connected get() = link.connected

    override suspend fun open(scope: CoroutineScope) {
        channel.listen()
        session.start(scope)
    }

    override suspend fun logIn() = session.handshake(requireNotNull(key) { "The Helio Strap needs its key" })

    /** The two questions Zepp asks on every connect that the [history] and the [channel] need the answers to. */
    override suspend fun settle() {
        queryFeatures()
        queryMtu()
    }

    override fun close() = session.stop()

    /** Zepp's `yst.X0`: the module version, then the level, read once more after 2 s if that came back empty. */
    override suspend fun battery(): Battery? {
        if (session.services.has(Endpoints.BATTERY)) {
            step("battery version query") {
                val r = session.request(Endpoints.BATTERY, BatteryInfo.VERSION, VERSION_TIMEOUT_MS) {
                    it.isNotEmpty() && it.u8(0) == BatteryInfo.VERSION_REPLY
                }
                log("battery version ${r.toHex()}")
            }
        }
        val info = readBattery() ?: run { delay(BATTERY_RETRY_MS); readBattery() }
        return info?.battery()
    }

    private suspend fun readBattery(): BatteryInfo? = step("battery read") {
        if (session.services.has(Endpoints.BATTERY)) {
            BatteryInfo.parseChannel(session.request(Endpoints.BATTERY, BatteryInfo.GET) { it.u8(0) == BatteryInfo.LEVEL_REPLY })
        } else {
            BatteryInfo.parse(link.read(HelioBluetooth.BATTERY))
        }
    }

    override val batteryChanges: Flow<Battery> =
        session.messagesFor(Endpoints.BATTERY).mapNotNull { BatteryInfo.parseChannel(it)?.battery() }

    private fun BatteryInfo.battery() = Battery(level, charging)

    override suspend fun firmware(): String? = step("firmware read") {
        link.read(HelioBluetooth.SOFTWARE_REVISION).decodeToString().trimEnd('\u0000')
    }

    override val liveHeartRate: LiveHeartRate = HelioLiveHeartRate(session, link, log)

    override val history = HelioHistory(session, link, log)

    /** Its ping about every 6 hours, and its news of a type. After a workout Zepp syncs everything too. */
    override val syncCalls: Flow<SyncCall> = session.messages.transform { m ->
        if (m.endpoint == Endpoints.CONNECT && m.payload.firstOrNull() == ConnectCodec.PING[0]) emit(SyncCall(null))
        if (m.endpoint != Endpoints.HISTORY) return@transform
        val news = FetchCodec.parse(m.payload) as? GdspMessage.DataAvailable ?: return@transform
        if (news.typesToSync.isNotEmpty()) emit(SyncCall(news.typesToSync.toSet()))
        if (news.type == HistoryDataType.SPORT_SUMMARY || news.type == HistoryDataType.SPORT_DETAIL) emit(SyncCall(null))
    }

    /**
     * What the strap can do (0x0028), into the [session]: the [history] picks what to fetch by it. Asked after [logIn],
     * where Zepp does.
     */
    suspend fun queryFeatures() {
        if (!session.services.has(DeviceFeatures.ENDPOINT)) return
        step("device features query") {
            val r = session.request(DeviceFeatures.ENDPOINT, DeviceFeatures.request, QUERY_TIMEOUT_MS) {
                it.isNotEmpty() && it.u8(0) == DeviceFeatures.REPLY
            }
            val features = DeviceFeatures.parseMessage(r).also { session.features = it }
            val told = features?.let { "mask ${it.mask.hex(2)} g2 ${it.group2?.toHex()} alg ${it.algorithm}" } ?: "unparsed"
            log("device features ${r.toHex()} -> $told")
        }
    }

    /** Zepp's `nrt.Z`: 0x0015 `01` on every connect, the reply `02 n u16` sets the [channel]'s payload MTU. */
    suspend fun queryMtu() {
        if (!session.services.has(Endpoints.CONNECT)) return
        step("connect params query") {
            takeMtu(session.request(Endpoints.CONNECT, ConnectCodec.MTU_QUERY, QUERY_TIMEOUT_MS, matches = ::isMtu))
        }
    }

    /** The strap changed its payload MTU by itself. Any other message is left alone. */
    fun takeMtu(message: ByteArray) {
        if (!isMtu(message)) return
        val n = message.u8(1) or (message.u8(2) shl BYTE_BITS)
        if (n in PAYLOAD_MTU) channel.payloadMtu = n
        log("strap payload mtu=$n")
    }

    private fun isMtu(message: ByteArray) = message.size > 2 && message.u8(0) == MTU_REPLY

    /** A step that may fail without ending the connection. A failed one is logged. */
    private suspend inline fun <T> step(name: String, block: () -> T): T? =
        catching(block).onFailure { log("$name failed: $it") }.getOrNull()

    private companion object {
        const val VERSION_TIMEOUT_MS = 5_000L
        const val BATTERY_RETRY_MS = 2_000L
        const val QUERY_TIMEOUT_MS = 5_000L
        const val MTU_REPLY = 0x02
        const val BYTE_BITS = 8
        val PAYLOAD_MTU = 20..244
    }
}
