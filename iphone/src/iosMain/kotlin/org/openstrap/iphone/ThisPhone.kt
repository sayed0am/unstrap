package org.openstrap.iphone

import kotlinx.coroutines.CoroutineScope
import platform.UIKit.UIViewController
import platform.darwin.dispatch_queue_t

/** Moves the strap in the simulator, which has no Bluetooth. */
interface PretendControls {
    /** What pairs with the pretend strap. */
    val key: String

    /** The strap's sign of life, which makes the app sync. */
    fun ping()

    /** Out of reach, or back. */
    fun move(near: Boolean)

    /** The app's real screens, with made up readings. */
    fun screens(): UIViewController
}

/** The Bluetooth of the phone the app runs on, with [pretend] only in the simulator. */
internal class ThisPhone(val bluetooth: PhoneBluetooth, val pretend: PretendControls? = null)

/** [queue] is the one [scope] runs on. */
internal expect fun thisPhone(scope: CoroutineScope, queue: dispatch_queue_t, log: (String) -> Unit): ThisPhone
