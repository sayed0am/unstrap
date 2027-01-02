package org.openstrap.core.backup

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one lock for jobs that read or replace the whole database: the automatic backup, Save a copy and restore. Two of
 * them at once would copy a half restored database or restore over a running backup. A job that already holds the lock
 * and calls another (the automatic backup calling the zip writer) goes straight through instead of waiting on itself.
 */
object DataJobs {
    private val mutex = Mutex()

    /** Marks a coroutine that holds [mutex], and passes on to everything it starts in its context. */
    private object Holding : AbstractCoroutineContextElement(Key) {
        object Key : CoroutineContext.Key<Holding>
    }

    /** Runs [block] when no other data job is running; a block already inside one runs at once. */
    suspend fun <T> exclusive(block: suspend () -> T): T =
        if (currentCoroutineContext()[Holding.Key] != null) block() else mutex.withLock { withContext(Holding) { block() } }
}
