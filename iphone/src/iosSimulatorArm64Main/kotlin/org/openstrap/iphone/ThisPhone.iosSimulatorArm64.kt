package org.openstrap.iphone

import kotlinx.coroutines.CoroutineScope
import platform.darwin.dispatch_queue_t

internal actual fun thisPhone(scope: CoroutineScope, queue: dispatch_queue_t, log: (String) -> Unit) =
    PretendBluetooth(scope, log).let { ThisPhone(it, it) }
