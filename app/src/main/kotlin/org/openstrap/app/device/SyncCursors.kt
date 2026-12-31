package org.openstrap.app.device

import org.openstrap.core.settings.SettingsStore

/** Where [HistorySync] keeps how far each kind of data got, in epoch seconds, by the strap's key (`gdsp_<code>`). */
internal interface SyncCursors {
    suspend fun get(key: String): Long?

    suspend fun set(key: String, epochSeconds: Long)
}

internal fun SettingsStore.asSyncCursors(): SyncCursors = object : SyncCursors {
    override suspend fun get(key: String) = lastSync(key)

    override suspend fun set(key: String, epochSeconds: Long) = setLastSync(key, epochSeconds)
}
