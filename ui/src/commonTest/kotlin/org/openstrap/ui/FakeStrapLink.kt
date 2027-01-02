package org.openstrap.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.StrapInfo
import org.openstrap.core.strap.StrapLink
import org.openstrap.core.strap.SyncRecord
import org.openstrap.core.strap.SyncState

/** A strap whose link the test moves. It keeps what it was asked, and fails with [failure] when there is one. */
internal class FakeStrapLink : StrapLink {
    override val connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val sync = MutableStateFlow<SyncState>(SyncState.Idle)
    override val syncRecord = MutableStateFlow(SyncRecord())
    override val syncEnded = MutableSharedFlow<Unit>()
    override val liveHeartRate = MutableStateFlow<Int?>(null)
    override val info = MutableStateFlow<StrapInfo?>(null)
    override val findingStrap = MutableStateFlow(false)

    val asked = mutableListOf<String>()
    var failure: Exception? = null

    private fun ask(what: String) {
        asked += what
        failure?.let { throw it }
    }

    override fun connect() { asked += "connect" }
    override fun disconnect() { asked += "disconnect" }
    override fun syncNow() { asked += "sync" }
    override suspend fun checkCanRestart() = ask("can restart")
    override suspend fun restartStrap() = ask("restart")
    override suspend fun findStrap() = ask("find")
    override suspend fun stopFindingStrap() = ask("stop finding")
}
