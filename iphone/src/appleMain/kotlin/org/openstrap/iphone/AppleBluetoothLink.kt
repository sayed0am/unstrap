package org.openstrap.iphone

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.core.strap.BluetoothCharacteristic
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.BluetoothValue
import org.openstrap.core.strap.LinkException
import org.openstrap.core.strap.LinkLostException
import platform.CoreBluetooth.CBCharacteristic
import platform.CoreBluetooth.CBCharacteristicWriteWithResponse
import platform.CoreBluetooth.CBCharacteristicWriteWithoutResponse
import platform.CoreBluetooth.CBPeripheral
import platform.CoreBluetooth.CBPeripheralDelegateProtocol
import platform.CoreBluetooth.CBService
import platform.Foundation.NSError
import platform.darwin.NSObject
import kotlin.uuid.Uuid

/** Apple's [BluetoothLink]: any strap's code over a connected [CBPeripheral]. Made by [AppleBluetooth.connect]. */
// The link's own functions, and the few steps they share.
@Suppress("TooManyFunctions")
class AppleBluetoothLink internal constructor(
    internal val peripheral: CBPeripheral,
    private val log: (String) -> Unit,
) : BluetoothLink {
    private val up = MutableStateFlow(false)
    override val connected: StateFlow<Boolean> = up

    /** Big enough for a whole history chunk to arrive while the code reading it is busy. */
    private val sent = MutableSharedFlow<BluetoothValue>(extraBufferCapacity = 4096)
    override val values: Flow<BluetoothValue> = sent

    override val maxWriteSize: Int
        get() = peripheral.maximumWriteValueLengthForType(CBCharacteristicWriteWithoutResponse).toInt()

    private val offers = HashMap<BluetoothCharacteristic, CBCharacteristic>()

    private enum class Step { SERVICES, CHARACTERISTICS, READ, WRITE, LISTEN, ROOM }

    /** The step waiting for its answer. An answer of another kind, or about something else, isn't its own. */
    private class Pending(val step: Step, val about: Uuid?) {
        val answer = CompletableDeferred<ByteArray>()
    }

    private val lock = Mutex()
    private var pending: Pending? = null

    // Kept here, as CoreBluetooth doesn't hold on to its delegate.
    private val events = Events()

    internal fun begun() {
        peripheral.delegate = events
        up.value = true
    }

    internal fun ended(why: String) {
        up.value = false
        pending?.answer?.completeExceptionally(LinkLostException("The link dropped: $why"))
    }

    internal suspend fun discover() {
        step(Step.SERVICES, null) { peripheral.discoverServices(null) }
        for (service in peripheral.services.orEmpty().filterIsInstance<CBService>()) {
            val id = service.UUID.uuid()
            step(Step.CHARACTERISTICS, id) { peripheral.discoverCharacteristics(null, service) }
            for (c in service.characteristics.orEmpty().filterIsInstance<CBCharacteristic>()) {
                offers[BluetoothCharacteristic(id, c.UUID.uuid())] = c
            }
        }
    }

    /** Runs [start] and waits for what the strap answers, one step after another. */
    private suspend fun step(step: Step, about: Uuid?, timeoutMs: Long = ANSWER_MS, start: () -> Unit): ByteArray = lock.withLock {
        if (!connected.value) throw LinkLostException()
        val mine = Pending(step, about).also { pending = it }
        try {
            start()
            withTimeoutOrNull(timeoutMs) { mine.answer.await() } ?: throw LinkException("No answer to $step ${about ?: ""}")
        } finally {
            pending = null
        }
    }

    private fun answer(step: Step, about: Uuid?, error: NSError?, value: ByteArray = ByteArray(0)): Boolean {
        val waiting = pending?.takeIf { it.step == step && it.about == about } ?: return false
        return if (error == null) {
            waiting.answer.complete(value)
        } else {
            waiting.answer.completeExceptionally(LinkException("$step ${about ?: ""} failed: ${error.localizedDescription}"))
        }
    }

    private fun offered(characteristic: BluetoothCharacteristic): CBCharacteristic =
        offers[characteristic] ?: throw LinkException("Characteristic ${characteristic.id} not found")

    override fun has(characteristic: BluetoothCharacteristic) = characteristic in offers

    override suspend fun read(characteristic: BluetoothCharacteristic): ByteArray {
        val c = offered(characteristic)
        return step(Step.READ, characteristic.id) { peripheral.readValueForCharacteristic(c) }
    }

    override suspend fun write(characteristic: BluetoothCharacteristic, value: ByteArray, withReply: Boolean) {
        val c = offered(characteristic)
        if (withReply) {
            step(Step.WRITE, characteristic.id) { peripheral.writeValue(value.data(), c, CBCharacteristicWriteWithResponse) }
            return
        }
        // CoreBluetooth throws a write away when its queue is full, and says when there is room again.
        if (!peripheral.canSendWriteWithoutResponse) {
            step(Step.ROOM, null) { if (peripheral.canSendWriteWithoutResponse) answer(Step.ROOM, null, null) }
        }
        lock.withLock {
            if (!connected.value) throw LinkLostException()
            peripheral.writeValue(value.data(), c, CBCharacteristicWriteWithoutResponse)
        }
    }

    override suspend fun listen(characteristic: BluetoothCharacteristic) = notify(characteristic, on = true)

    override suspend fun stopListening(characteristic: BluetoothCharacteristic) = notify(characteristic, on = false)

    private suspend fun notify(characteristic: BluetoothCharacteristic, on: Boolean) {
        val c = offered(characteristic)
        // CoreBluetooth needn't answer when nothing changes.
        if (c.isNotifying == on && connected.value) return
        step(Step.LISTEN, characteristic.id) { peripheral.setNotifyValue(on, c) }
    }

    private inner class Events : NSObject(), CBPeripheralDelegateProtocol {
        override fun peripheral(peripheral: CBPeripheral, didDiscoverServices: NSError?) {
            answer(Step.SERVICES, null, didDiscoverServices)
        }

        override fun peripheral(peripheral: CBPeripheral, didDiscoverCharacteristicsForService: CBService, error: NSError?) {
            answer(Step.CHARACTERISTICS, didDiscoverCharacteristicsForService.UUID.uuid(), error)
        }

        /** Both the answer to a read and what the strap sends by itself come here. */
        @kotlinx.cinterop.ObjCSignatureOverride
        override fun peripheral(peripheral: CBPeripheral, didUpdateValueForCharacteristic: CBCharacteristic, error: NSError?) {
            val id = didUpdateValueForCharacteristic.UUID.uuid()
            val value = didUpdateValueForCharacteristic.value?.toByteArray() ?: ByteArray(0)
            if (answer(Step.READ, id, error, value) || error != null) return
            if (!sent.tryEmit(BluetoothValue(id, value))) log("a value from $id was dropped, nobody read it in time")
        }

        @kotlinx.cinterop.ObjCSignatureOverride
        override fun peripheral(peripheral: CBPeripheral, didWriteValueForCharacteristic: CBCharacteristic, error: NSError?) {
            answer(Step.WRITE, didWriteValueForCharacteristic.UUID.uuid(), error)
        }

        @kotlinx.cinterop.ObjCSignatureOverride
        override fun peripheral(
            peripheral: CBPeripheral, didUpdateNotificationStateForCharacteristic: CBCharacteristic, error: NSError?,
        ) {
            answer(Step.LISTEN, didUpdateNotificationStateForCharacteristic.UUID.uuid(), error)
        }

        override fun peripheralIsReadyToSendWriteWithoutResponse(peripheral: CBPeripheral) {
            answer(Step.ROOM, null, null)
        }
    }

    private companion object {
        const val ANSWER_MS = 10_000L
    }
}
