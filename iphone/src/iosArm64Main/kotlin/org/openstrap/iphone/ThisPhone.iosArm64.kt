package org.openstrap.iphone

import kotlinx.coroutines.CoroutineScope
import platform.darwin.dispatch_queue_t

/** Never changes, or iOS doesn't know what to bring back. */
private const val RESTORE_ID = "unstrap.strap"

internal actual fun thisPhone(scope: CoroutineScope, queue: dispatch_queue_t, log: (String) -> Unit) =
    ThisPhone(AppleBluetooth(log, queue, RESTORE_ID))
