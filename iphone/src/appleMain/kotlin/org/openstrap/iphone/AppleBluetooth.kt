package org.openstrap.iphone

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import org.openstrap.core.strap.Advert
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.LinkException
import org.openstrap.core.strap.StrapKinds
import platform.CoreBluetooth.CBAdvertisementDataLocalNameKey
import platform.CoreBluetooth.CBAdvertisementDataServiceUUIDsKey
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBCentralManagerOptionRestoreIdentifierKey
import platform.CoreBluetooth.CBCentralManagerRestoredStatePeripheralsKey
import platform.CoreBluetooth.CBManagerStatePoweredOff
import platform.CoreBluetooth.CBManagerStatePoweredOn
import platform.CoreBluetooth.CBManagerStateUnauthorized
import platform.CoreBluetooth.CBManagerStateUnsupported
import platform.CoreBluetooth.CBPeripheral
import platform.CoreBluetooth.CBPeripheralStateConnected
import platform.CoreBluetooth.CBUUID
import platform.Foundation.NSError
import platform.Foundation.NSNumber
import platform.Foundation.NSUUID
import platform.darwin.NSObject
import platform.darwin.dispatch_queue_t

/**
 * Bluetooth on an iPhone or a Mac. Everything here, and the [AppleBluetoothLink] it makes, runs on [queue], the main one
 * when null, and has to be called there too.
 *
 * With a [restoreId], iOS keeps the connection or the wish for one when it ends the app, and starts the app again in the
 * background when the strap does something. The app then has to make this with the same ID as soon as it starts.
 */
class AppleBluetooth(
    private val log: (String) -> Unit,
    queue: dispatch_queue_t = null,
    restoreId: String? = null,
) : PhoneBluetooth {
    private val now = MutableStateFlow(BluetoothState.STARTING)
    override val state: StateFlow<BluetoothState> = now

    private val seen = MutableSharedFlow<CBPeripheral>(extraBufferCapacity = 16)
    private var kinds = StrapKinds()
    private var link: AppleBluetoothLink? = null
    private var connecting: CompletableDeferred<Unit>? = null

    /** By ID, as CoreBluetooth gives them up when nobody holds on to them. */
    private val peripherals = HashMap<String, CBPeripheral>()

    // Kept here, as CoreBluetooth doesn't hold on to its delegate.
    private val events = Events()
    private val central by lazy {
        CBCentralManager(events, queue, restoreId?.let { mapOf<Any?, Any>(CBCentralManagerOptionRestoreIdentifierKey to it) })
    }

    override fun begin() {
        central
    }

    override suspend fun find(kinds: StrapKinds): String {
        this.kinds = kinds
        try {
            val found = seen.onStart { central.scanForPeripheralsWithServices(null, null) }.first()
            return found.identifier.UUIDString.also { peripherals[it] = found }
        } finally {
            central.stopScan()
        }
    }

    override suspend fun connect(id: String): BluetoothLink {
        val peripheral = peripherals[id]
            ?: central.retrievePeripheralsWithIdentifiers(listOf(NSUUID(id))).firstOrNull() as? CBPeripheral
            ?: throw StrapUnknownException()
        peripherals[id] = peripheral
        val answer = CompletableDeferred<Unit>().also { connecting = it }
        val made = AppleBluetoothLink(peripheral, log).also { link = it }
        var done = false
        try {
            if (peripheral.state == CBPeripheralStateConnected) {
                log("iOS kept the connection")
                made.begun()
            } else {
                central.connectPeripheral(peripheral, null)
                answer.await()
            }
            made.discover()
            done = true
            return made
        } finally {
            connecting = null
            // Also when the caller was cancelled: a half open connection would keep the strap from everyone else.
            if (!done) end()
        }
    }

    override suspend fun disconnect() = end()

    private fun end() {
        val ended = link ?: return
        link = null
        ended.ended("Disconnected")
        // CoreBluetooth takes no orders while Bluetooth is off, and has dropped the link by itself.
        if (now.value == BluetoothState.ON) central.cancelPeripheralConnection(ended.peripheral)
    }

    private fun linkEnded(peripheral: CBPeripheral, error: NSError?) {
        val current = link?.takeIf { it.peripheral.identifier == peripheral.identifier } ?: return
        val why = error?.localizedDescription ?: "no reason given"
        log("the link ended: $why")
        link = null
        connecting?.completeExceptionally(LinkException("Couldn't connect: $why"))
        current.ended(why)
    }

    private inner class Events : NSObject(), CBCentralManagerDelegateProtocol {
        override fun centralManagerDidUpdateState(central: CBCentralManager) {
            now.value = when (central.state) {
                CBManagerStatePoweredOn -> BluetoothState.ON
                CBManagerStatePoweredOff -> BluetoothState.OFF
                CBManagerStateUnauthorized -> BluetoothState.NOT_ALLOWED
                CBManagerStateUnsupported -> BluetoothState.UNSUPPORTED
                else -> BluetoothState.STARTING
            }
            log("Bluetooth: ${now.value}")
            if (now.value != BluetoothState.ON) {
                // iOS drops every connection and wish then, also the one [connect] waits for.
                connecting?.completeExceptionally(LinkException("Bluetooth went off"))
                link?.ended("Bluetooth went off")
                link = null
            }
        }

        /** iOS started the app again for the strap. It hands over what it kept, before it says that Bluetooth is on. */
        override fun centralManager(central: CBCentralManager, willRestoreState: Map<Any?, *>) {
            val kept = (willRestoreState[CBCentralManagerRestoredStatePeripheralsKey] as? List<*>).orEmpty()
                .filterIsInstance<CBPeripheral>()
            log("iOS brought the app back with ${kept.size} strap${if (kept.size == 1) "" else "s"}")
            kept.forEach { peripherals[it.identifier.UUIDString] = it }
        }

        override fun centralManager(
            central: CBCentralManager, didDiscoverPeripheral: CBPeripheral, advertisementData: Map<Any?, *>, RSSI: NSNumber,
        ) {
            val name = advertisementData[CBAdvertisementDataLocalNameKey] as? String ?: didDiscoverPeripheral.name
            val services = (advertisementData[CBAdvertisementDataServiceUUIDsKey] as? List<*>).orEmpty()
            // Other people's devices are never written down.
            if (kinds.find(Advert(name, services.filterIsInstance<CBUUID>().mapTo(HashSet()) { it.uuid() })) != null) {
                seen.tryEmit(didDiscoverPeripheral)
            }
        }

        override fun centralManager(central: CBCentralManager, didConnectPeripheral: CBPeripheral) {
            if (link?.peripheral?.identifier != didConnectPeripheral.identifier) return
            link?.begun()
            connecting?.complete(Unit)
        }

        @kotlinx.cinterop.ObjCSignatureOverride
        override fun centralManager(central: CBCentralManager, didFailToConnectPeripheral: CBPeripheral, error: NSError?) =
            linkEnded(didFailToConnectPeripheral, error)

        @kotlinx.cinterop.ObjCSignatureOverride
        override fun centralManager(central: CBCentralManager, didDisconnectPeripheral: CBPeripheral, error: NSError?) =
            linkEnded(didDisconnectPeripheral, error)
    }
}
