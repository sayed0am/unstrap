@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.openstrap.iphone

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreBluetooth.CBUUID
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy
import kotlin.uuid.Uuid

/** What a short Bluetooth ID leaves out. CoreBluetooth gives the standard ones short, such as "180D". */
private const val STANDARD = "-0000-1000-8000-00805f9b34fb"
private const val SHORT = 8

internal fun CBUUID.uuid(): Uuid =
    UUIDString.lowercase().let { Uuid.parse(if (it.length > SHORT) it else it.padStart(SHORT, '0') + STANDARD) }

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

internal fun ByteArray.data(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
