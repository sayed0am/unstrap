package org.openstrap.iphone

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_queue_t
import kotlin.coroutines.CoroutineContext

/**
 * The one queue all of the strap's work runs on: CoreBluetooth calls back on it, and coroutines run on it. One thing at
 * a time, and never on the main thread, where drawing the screen would slow the strap down.
 */
class StrapQueue : CoroutineDispatcher() {
    val queue: dispatch_queue_t = dispatch_queue_create("unstrap.strap", null)

    override fun dispatch(context: CoroutineContext, block: Runnable) = dispatch_async(queue) { block.run() }
}
