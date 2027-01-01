package org.openstrap.ui.alarms

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openstrap.core.phone.BuzzAlerts
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.CallBuzzLength

/** A phone with both accesses and a strap that plays what it is asked to, or fails with [fail]. */
internal class FakeAlerts : BuzzAlerts {
    override val callPermission = MutableStateFlow(true)
    override val notificationAccess = MutableStateFlow(true)
    override val connected = MutableStateFlow(true)
    val played = mutableListOf<Any>()
    var fail: Exception? = null
    override fun refresh() = Unit
    override fun hasCallPermission() = true
    override suspend fun preview(pattern: BuzzPattern) = play(pattern)
    override suspend fun previewCall(style: CallBuzz, length: CallBuzzLength) = play(style to length)
    private fun play(what: Any) {
        fail?.let { throw it }
        played += what
    }
}

/** A settings file kept in memory. While [readable] is false, reads wait as a cold store's first read does, and writes still land. */
internal class MemoryStore : DataStore<Preferences> {
    val readable = MutableStateFlow(true)
    private val stored = MutableStateFlow(emptyPreferences())
    private val writes = Mutex()
    override val data: Flow<Preferences> = stored.onStart { readable.first { it } }
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        writes.withLock { transform(stored.value).also { stored.value = it } }
}
