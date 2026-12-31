package org.openstrap.protocol.helio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import org.openstrap.core.strap.BluetoothCharacteristic
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.StandardBluetooth
import org.openstrap.protocol.StrapLink
import org.openstrap.protocol.hex
import kotlin.concurrent.Volatile
import kotlin.uuid.Uuid

/** The Helio Strap's Bluetooth layout (docs/protocol.md, "Bluetooth layout"). */
object HelioBluetooth {
    private const val DIGITS = 4

    /** The maker's own characteristics. */
    fun huami(id: Int): Uuid = Uuid.parse("0000${id.hex(DIGITS)}-0000-3512-2118-0009af100700")

    val MAIN_SERVICE: Uuid = StandardBluetooth.uuid(0xFEE0)
    val CHANNEL_CONTROL = BluetoothCharacteristic(MAIN_SERVICE, huami(0x0016))
    val CHANNEL_DATA = BluetoothCharacteristic(MAIN_SERVICE, huami(0x0017))
    val HISTORY_CONTROL = BluetoothCharacteristic(MAIN_SERVICE, huami(0x0004))
    val HISTORY_DATA = BluetoothCharacteristic(MAIN_SERVICE, huami(0x0005))
    val BATTERY = BluetoothCharacteristic(MAIN_SERVICE, huami(0x0006))
    val CURRENT_TIME = BluetoothCharacteristic(MAIN_SERVICE, StandardBluetooth.uuid(0x2A2B))

    val SOFTWARE_REVISION = BluetoothCharacteristic(StandardBluetooth.DEVICE_INFORMATION, StandardBluetooth.uuid(0x2A28))
    val HARDWARE_REVISION = BluetoothCharacteristic(StandardBluetooth.DEVICE_INFORMATION, StandardBluetooth.uuid(0x2A27))
    val SERIAL_NUMBER = BluetoothCharacteristic(StandardBluetooth.DEVICE_INFORMATION, StandardBluetooth.uuid(0x2A25))

    val HEART_RATE_CONTROL = BluetoothCharacteristic(StandardBluetooth.HEART_RATE_SERVICE, StandardBluetooth.uuid(0x2A39))
}

/** The channel the Helio's messages run on, over any phone's [BluetoothLink]. */
class HelioChannelLink(private val link: BluetoothLink) : StrapLink {
    @Volatile override var payloadMtu: Int = SMALLEST_MTU

    override suspend fun writeControl(data: ByteArray) = link.write(HelioBluetooth.CHANNEL_CONTROL, data)

    override suspend fun writeData(data: ByteArray) = link.write(HelioBluetooth.CHANNEL_DATA, data)

    override val controlNotifications: Flow<ByteArray> = link.valuesOf(HelioBluetooth.CHANNEL_CONTROL)

    override val dataNotifications: Flow<ByteArray> = link.valuesOf(HelioBluetooth.CHANNEL_DATA)

    internal suspend fun listen() {
        link.listen(HelioBluetooth.CHANNEL_CONTROL)
        link.listen(HelioBluetooth.CHANNEL_DATA)
    }

    private companion object {
        /** Until the strap reports a larger one. */
        const val SMALLEST_MTU = 20
    }
}

/** What [characteristic] sends by itself. */
internal fun BluetoothLink.valuesOf(characteristic: BluetoothCharacteristic): Flow<ByteArray> =
    values.filter { it.characteristic == characteristic.id }.map { it.value }
