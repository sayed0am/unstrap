package org.openstrap.protocol.helio

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.openstrap.core.strap.Advert
import org.openstrap.core.strap.BluetoothCharacteristic
import org.openstrap.core.strap.MinuteState
import org.openstrap.core.strap.StandardBluetooth
import org.openstrap.core.strap.SyncCall
import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.history.ActivityMode
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.straps.pretendhelio.PretendHelio
import org.openstrap.straps.pretendhelio.PretendHistory
import org.openstrap.straps.pretendhelio.WornHistory
import org.openstrap.straps.testing.StrapBench
import org.openstrap.straps.testing.StrapContractTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock

/** Four minutes of activity and three of heart rate variability. */
private class ShortHistory : PretendHistory {
    /** Ten hours ago, on a whole minute: inside the two days a first sync goes back. */
    private val base = Clock.System.now().epochSeconds / 60 * 60 - 10 * 3600

    /** By type, each record's time and bytes. */
    private val all: Map<Int, List<Pair<Long, ByteArray>>> = mapOf(
        HistoryDataType.ACTIVITY.code to List(4) { base + it * 60 to byteArrayOf(0x71, 20, 90, 84, 0, 0, 0, 0) },
        HistoryDataType.HRV_RMSSD.code to List(3) { (base + it * 300).let { at -> at to ByteWriter().u32(at).u8(16).u8(41 + it).toByteArray() } },
    )

    override val types = all.keys
    override fun records(type: Int, since: Long) = all[type].orEmpty().filter { it.first >= since }
}

/** The promises again with history over the channel, as firmware 3.27 sends it, from a strap worn for a day and a half. */
class HelioOnChannelTest : StrapContractTest() {
    override val kind = HelioKind
    private fun now() = Clock.System.now().epochSeconds
    override fun bench(): StrapBench = PretendHelio(WornHistory(now() - 36 * 3600, ::now))

    /** Its sign of life means "sync everything"; news of a type means that type, and a workout both. */
    @Test
    fun saysWhenItIsTimeToSync() = runTest {
        val bench = PretendHelio(ShortHistory())
        val strap = kind.strap(bench.link, bench.key)
        strap.open(backgroundScope)
        strap.logIn()
        val calls = mutableListOf<SyncCall>()
        backgroundScope.launch { strap.syncCalls.collect { calls += it } }
        testScheduler.runCurrent()
        bench.ping()
        for (type in listOf(70, 5, 73)) bench.newData(type)
        testScheduler.runCurrent()
        assertEquals(listOf(SyncCall(null), SyncCall(setOf(70)), SyncCall(setOf(5, 6, 79)), SyncCall(null)), calls)
    }
}

class HelioStrapTest : StrapContractTest() {
    override val kind = HelioKind
    override fun bench(): StrapBench = PretendHelio(ShortHistory(), historyOnChannel = false)

    /** Written out in full, as a wrong digit here would only show on a real strap. */
    @Test
    fun theBluetoothLayoutIsTheStraps() {
        fun BluetoothCharacteristic.text() = "$service $id"
        val fee0 = "0000fee0-0000-1000-8000-00805f9b34fb"
        assertEquals("$fee0 00000016-0000-3512-2118-0009af100700", HelioBluetooth.CHANNEL_CONTROL.text())
        assertEquals("$fee0 00000017-0000-3512-2118-0009af100700", HelioBluetooth.CHANNEL_DATA.text())
        assertEquals("$fee0 00000004-0000-3512-2118-0009af100700", HelioBluetooth.HISTORY_CONTROL.text())
        assertEquals("$fee0 00000005-0000-3512-2118-0009af100700", HelioBluetooth.HISTORY_DATA.text())
        assertEquals("$fee0 00000006-0000-3512-2118-0009af100700", HelioBluetooth.BATTERY.text())
        assertEquals("$fee0 00002a2b-0000-1000-8000-00805f9b34fb", HelioBluetooth.CURRENT_TIME.text())
        val info = "0000180a-0000-1000-8000-00805f9b34fb"
        assertEquals("$info 00002a28-0000-1000-8000-00805f9b34fb", HelioBluetooth.SOFTWARE_REVISION.text())
        assertEquals("$info 00002a27-0000-1000-8000-00805f9b34fb", HelioBluetooth.HARDWARE_REVISION.text())
        assertEquals("$info 00002a25-0000-1000-8000-00805f9b34fb", HelioBluetooth.SERIAL_NUMBER.text())
        val heart = "0000180d-0000-1000-8000-00805f9b34fb"
        assertEquals("$heart 00002a37-0000-1000-8000-00805f9b34fb", StandardBluetooth.HEART_RATE.text())
        assertEquals("$heart 00002a39-0000-1000-8000-00805f9b34fb", HelioBluetooth.HEART_RATE_CONTROL.text())
        assertEquals("00001530-0000-3512-2118-0009af100700", HelioBluetooth.huami(0x1530).toString())
    }

    /** The Helio's minute numbers go to the app as they are, so both lists have to say the same. */
    @Test
    fun theMinuteStatesAreTheStraps() {
        assertEquals(
            listOf(MinuteState.STILL, MinuteState.WALKING, MinuteState.RUNNING, MinuteState.NOT_WORN),
            listOf(ActivityMode.SILENT, ActivityMode.WALKING, ActivityMode.RUNNING, ActivityMode.NOT_WORN),
        )
        assertEquals(
            listOf(MinuteState.REM_SLEEP, MinuteState.OTHER_SLEEP, MinuteState.CHARGING, MinuteState.IN_BED),
            listOf(ActivityMode.REM, ActivityMode.NREM, ActivityMode.CHARGING, ActivityMode.ON_BED),
        )
    }

    @Test
    fun bothNamesOfTheStrapAreKnown() {
        assertEquals(listOf(true, true, false), listOf("Amazfit Helio Strap 2", "Stuttgart", "Amazfit Band 7").map { kind.recognises(Advert(it)) })
    }

    /** The strap's own number goes into the channel, unless it is one no Bluetooth link can carry. */
    @Test
    fun theStrapSetsTheLengthOfAWrite() {
        val strap = HelioStrap(bench().link, key = null)
        assertEquals(20, strap.channel.payloadMtu)
        strap.takeMtu("02 f4 00".hexToBytes())
        assertEquals(244, strap.channel.payloadMtu)
        for (other in listOf("02 00 04", "02 05 00", "03", "02 40", "04 40 00")) strap.takeMtu(other.hexToBytes())
        assertEquals(244, strap.channel.payloadMtu)
    }
}
