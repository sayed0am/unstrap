package org.openstrap.iphone

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.StrapKinds
import org.openstrap.straps.pretendhelio.PretendHelio
import org.openstrap.straps.pretendhelio.WornHistory
import org.openstrap.ui.samples.sampleScreens
import kotlin.time.Clock

/** Bluetooth with one pretend Helio Strap near it, worn for two days when the app starts. */
internal class PretendBluetooth(
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
    private val now: () -> Long = { Clock.System.now().epochSeconds },
) : PhoneBluetooth, PretendControls {
    override val state = MutableStateFlow(BluetoothState.ON)
    override val key = PretendHelio.KEY

    /** When each [connect] was asked for. */
    val asked = mutableListOf<Long>()

    private val near = MutableStateFlow(true)
    private val history = WornHistory(now() - WORN_S, now)
    private var strap: PretendHelio? = null
    private var beats: Job? = null

    override fun begin() = Unit

    override suspend fun find(kinds: StrapKinds): String {
        near.first { it }
        delay(FIND_MS)
        return ID
    }

    override suspend fun connect(id: String): BluetoothLink {
        asked += now()
        near.first { it }
        delay(CONNECT_MS)
        val made = PretendHelio(history).also { strap = it }
        beats = scope.launch {
            while (true) {
                delay(MS_PER_S)
                made.beat(BPM + (now() % WAVE).toInt())
            }
        }
        return made.link
    }

    override suspend fun disconnect() = drop()

    private fun drop() {
        beats?.cancel()
        strap?.link?.drop()
        strap = null
    }

    override fun ping() {
        scope.launch { strap?.ping() ?: log("pretend strap: not connected, so its ping goes nowhere") }
    }

    override fun move(near: Boolean) {
        scope.launch {
            log("pretend strap: ${if (near) "back" else "out of reach"}")
            this@PretendBluetooth.near.value = near
            if (!near) drop()
        }
    }

    override fun screens() = sampleScreens()

    private companion object {
        const val ID = "PRETEND"
        const val WORN_S = 2 * 86_400L
        const val FIND_MS = 1_500L
        const val CONNECT_MS = 1_000L
        const val MS_PER_S = 1_000L
        const val BPM = 60
        const val WAVE = 9
    }
}
