package org.openstrap.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.openstrap.core.strap.Advert
import org.openstrap.core.strap.FoundStrap
import org.openstrap.core.strap.StrapKinds
import kotlin.uuid.toKotlinUuid

/** Finds straps of the given [kinds]. */
class BleScanner(private val context: Context, private val kinds: StrapKinds) {
    /** Emits straps as they're seen. Requires BLUETOOTH_SCAN (see BlePermissions). */
    @SuppressLint("MissingPermission")
    fun scan(): Flow<FoundStrap> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java).adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is off"))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name ?: return
                val services = result.scanRecord?.serviceUuids.orEmpty().mapTo(HashSet()) { it.uuid.toKotlinUuid() }
                if (kinds.find(Advert(name, services)) != null) {
                    trySend(FoundStrap(result.device.address, name, result.rssi))
                }
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Scan failed ($errorCode)"))
            }
        }
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }
}
