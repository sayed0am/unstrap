package org.openstrap.iphone

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException

/** [runCatching] that lets a cancelled coroutine end, as `catching` in the protocol module does. */
// Catching everything is the point: it is runCatching with cancellation kept.
@Suppress("TooGenericExceptionCaught")
internal suspend inline fun <T> catching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        if (!currentCoroutineContext().isActive) throw e
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(e)
    }
