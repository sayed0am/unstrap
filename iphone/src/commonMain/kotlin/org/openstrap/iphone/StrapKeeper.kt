package org.openstrap.iphone

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.core.strap.BluetoothLink
import org.openstrap.core.strap.HistoryResult
import org.openstrap.core.strap.LinkException
import org.openstrap.core.strap.LinkLostException
import org.openstrap.core.strap.LoginRefusedException
import org.openstrap.core.strap.Strap
import org.openstrap.core.strap.StrapKind
import org.openstrap.core.strap.StrapKinds
import org.openstrap.core.strap.SyncCall

/** What the phone lends the [StrapKeeper]. */
class PhoneParts(
    val bluetooth: PhoneBluetooth,
    val saved: Saved,
    val awake: Awake,
    val log: (String) -> Unit,
    /** Seconds since 1970. */
    val now: () -> Long,
)

/**
 * Keeps one strap connected and synced, day and night. It connects again whenever the link ends, and syncs when the app
 * is opened, when the strap asks, and after a long time out of reach.
 *
 * iOS puts a waiting app to sleep and wakes it only for Bluetooth, so nothing here counts on a timer while in the
 * background: a wait there is cut short when iOS wants the app to sleep. Everything runs in [scope], which has one thread.
 */
// Each reason to sync or connect, and each step of a connection, as a small function.
@Suppress("TooManyFunctions")
class StrapKeeper(private val scope: CoroutineScope, private val kind: StrapKind, private val phone: PhoneParts) {
    private val log = phone.log
    private val saved = phone.saved
    private val notes = SyncNotes(saved)
    private val arrived = ReceivedHistory(saved)
    private val shown = MutableStateFlow(StrapState(syncs = notes.all).withReceived())
    val state: StateFlow<StrapState> = shown

    private val visible = MutableStateFlow(false)
    private var run: Job? = null

    /** Null while no strap is connected. */
    private var requests: Channel<Request>? = null

    private class Request(val why: SyncReason, val only: Set<Int>? = null)

    /** Whether a strap was paired before. */
    val paired: Boolean get() = saved[STRAP] != null

    init {
        scope.launch { phone.bluetooth.state.collect { now -> shown.update { it.copy(bluetooth = now) } } }
    }

    /** Starts keeping the strap connected. [onLogin] runs once, when it has let the app in with [key]. */
    fun start(key: ByteArray, onLogin: () -> Unit = {}) {
        val before = run
        run = scope.launch {
            // At once: iOS hands a restarted app its connection only while the app is starting.
            phone.bluetooth.begin()
            before?.cancelAndJoin()
            keep(key, onLogin)
        }
    }

    /** Ends the connection and forgets the strap and what came from it. */
    fun forget() {
        val before = run
        run = scope.launch {
            before?.cancelAndJoin()
            arrived.clear()
            notes.clear()
            for (name in listOf(STRAP, LAST_FULL, LAST_TRY)) saved[name] = null
            log("strap forgotten")
            shown.update { StrapState(bluetooth = it.bluetooth) }
        }
    }

    fun setVisible(now: Boolean) {
        scope.launch {
            if (visible.value == now) return@launch
            log(if (now) "app opened" else "app in the background")
            visible.value = now
            if (now && SyncRules.due(phone.now(), time(LAST_FULL), SyncRules.OPEN_GAP_S)) ask(SyncReason.OPENED)
        }
    }

    fun syncNow() {
        scope.launch {
            if (SyncRules.due(phone.now(), time(LAST_FULL), SyncRules.ASKED_GAP_S)) ask(SyncReason.ASKED)
            else log("sync: synced a moment ago")
        }
    }

    private fun ask(why: SyncReason, only: Set<Int>? = null) {
        requests?.trySend(Request(why, only))
    }

    // A strap that says no is the one reason to stop. Whatever else goes wrong, it tries again.
    private suspend fun keep(key: ByteArray, onLogin: () -> Unit) {
        var failures = 0
        while (true) {
            waitForBluetooth()
            var loggedInAt: Long? = null
            val ended = try {
                catching {
                    connection(failures, key) {
                        loggedInAt = phone.now()
                        onLogin()
                    }
                }.exceptionOrNull()
            } finally {
                // Also when the strap is forgotten: a link nobody uses keeps the strap from every other phone.
                withContext(NonCancellable) { phone.bluetooth.disconnect() }
                shown.update { it.copy(battery = null, charging = false, bpm = null, syncProgress = null) }
            }
            if (ended is LoginRefusedException) {
                log("the strap turned the login down: ${ended.message}")
                return stage(Stage.REFUSED)
            }
            if (ended is StrapUnknownException) saved[STRAP] = null
            val good = loggedInAt?.let { phone.now() - it >= ReconnectRules.GOOD_S } == true
            failures = if (good) 0 else failures + 1
            log("connection over: ${ended?.message ?: "the link ended"}, $failures in a row went wrong")
        }
    }

    private suspend fun waitForBluetooth() {
        val bluetooth = phone.bluetooth.state
        while (bluetooth.value != BluetoothState.ON) {
            val now = bluetooth.value
            if (now != BluetoothState.STARTING) stage(Stage.NO_BLUETOOTH)
            bluetooth.first { it != now }
        }
    }

    private suspend fun connection(failures: Int, key: ByteArray, onLogin: () -> Unit) {
        val id = saved[STRAP] ?: run {
            stage(Stage.LOOKING)
            phone.bluetooth.find(StrapKinds(kind))
        }
        stage(Stage.WAITING)
        val link = connect(id, ReconnectRules.waitSeconds(failures))
        log("connected, longest write ${link.maxWriteSize}")
        // Until the strap is logged in and its first sync has a hold of its own: a link nobody uses is no use.
        val awake = phone.awake.hold("log in")
        val strap = kind.strap(link, key, log)
        try {
            coroutineScope {
                // A drop ends all of it at once. A question the strap never answers would else keep the app waiting, and
                // iOS may put it to sleep before it has asked for the strap again.
                launch(start = CoroutineStart.UNDISPATCHED) {
                    strap.connected.first { !it }
                    throw LinkLostException()
                }
                stage(Stage.LOGGING_IN)
                strap.open(this)
                strap.logIn()
                // Only now, or a wrong key would tie the app to a strap it can't use.
                saved[STRAP] = id
                onLogin()
                stage(Stage.CONNECTED)
                loggedIn(strap)
                awake.release()
            }
        } finally {
            awake.release()
            requests = null
            strap.close()
        }
    }

    /**
     * Connects after [wait] seconds. In the background iOS gives about half a minute for that, and the strap is asked for
     * before it is over: an app that sleeps without a wish for the strap is never woken again.
     */
    private suspend fun connect(id: String, wait: Int): BluetoothLink = coroutineScope {
        val cut = CompletableDeferred<String>()
        val awake = if (wait > 0) phone.awake.hold("wait") { cut.complete("iOS gives no more time") } else null
        try {
            if (wait > 0) pause(wait, cut)
            if (phone.bluetooth.state.value != BluetoothState.ON) throw LinkException("Bluetooth went off")
            log("connecting")
            // At once, so iOS has the wish before the hold ends.
            val link = async(start = CoroutineStart.UNDISPATCHED) { phone.bluetooth.connect(id) }
            awake?.release()
            link.await()
        } finally {
            awake?.release()
        }
    }

    /** Waits [seconds], less when [cut] says why or the app is opened: someone is looking then. */
    private suspend fun pause(seconds: Int, cut: CompletableDeferred<String>) {
        log("waiting $seconds s before the next try")
        val early = withTimeoutOrNull(seconds * MS_PER_S) {
            coroutineScope {
                val opened = launch(start = CoroutineStart.UNDISPATCHED) {
                    visible.drop(1).first { it }
                    cut.complete("the app was opened")
                }
                cut.await().also { opened.cancel() }
            }
        }
        if (early != null) log("$early, so the next try is now")
    }

    private suspend fun CoroutineScope.loggedIn(strap: Strap) {
        val asked = Channel<Request>(QUEUE, BufferOverflow.DROP_OLDEST)
        launch(start = CoroutineStart.UNDISPATCHED) { strap.syncCalls.collect { called(it) } }
        launch(start = CoroutineStart.UNDISPATCHED) { strap.batteryChanges.collect { battery(it.percent, it.charging) } }
        requests = asked
        strap.settle()
        strap.battery()?.let { battery(it.percent, it.charging) }
        val firmware = strap.firmware()
        log("firmware $firmware, battery ${shown.value.battery}%")
        shown.update { it.copy(firmware = firmware) }
        connectSync()
        launch { for (request in asked) sync(strap, request) }
        launch { heartRate(strap) }
    }

    private fun battery(percent: Int, charging: Boolean?) =
        shown.update { it.copy(battery = percent, charging = charging == true) }

    private fun connectSync() {
        val now = phone.now()
        val last = time(LAST_FULL)
        when {
            visible.value -> if (SyncRules.due(now, last, SyncRules.OPEN_GAP_S)) ask(SyncReason.CONNECTED)
            SyncRules.due(now, last, SyncRules.CATCH_UP_S) && SyncRules.due(now, time(LAST_TRY), SyncRules.CATCH_UP_RETRY_S) ->
                ask(SyncReason.CATCH_UP)
        }
    }

    /**
     * The strap asks for a sync. Android waits up to a minute first, as Zepp does. Here iOS would put the app to sleep
     * meanwhile, so it goes at once.
     */
    private fun called(call: SyncCall) {
        val why = if (call.only == null) SyncReason.STRAP_PING else SyncReason.STRAP_NEWS
        log("the strap asks for a sync${call.only?.let { " of $it" }.orEmpty()}")
        // From the end of the last minute that arrived, as Android counts it.
        val synced = arrived.lastMinute?.let { it + MINUTE_S }
        if (call.only != null || SyncRules.due(phone.now(), synced, SyncRules.ASKED_GAP_S)) ask(why, call.only)
    }

    private suspend fun sync(strap: Strap, request: Request) {
        val history = strap.history ?: return
        val began = phone.now()
        val before = arrived.total
        val background = !visible.value
        log("sync: ${request.why}${if (background) " in the background" else ""}")
        if (request.only == null) saved[LAST_TRY] = began.toString()
        val awake = phone.awake.hold("sync")
        // What stays when the connection ends in the middle.
        var problem: String? = "The connection ended"
        try {
            problem = catching {
                withTimeout(SyncRules.WHOLE_SYNC_MS) {
                    history.sync(arrived, request.only) { step ->
                        shown.update { it.copy(syncProgress = (step.number - 1).toDouble() / step.of) }
                    }
                }
            }.fold(::problemOf) { it.message ?: "$it" }
        } finally {
            val now = phone.now()
            // Kept as synced only when all of it worked, so a next chance isn't passed over.
            if (problem == null && request.only == null) saved[LAST_FULL] = now.toString()
            notes.add(SyncNote(now, (now - began).toInt(), arrived.total - before, request.why, background, problem))
            log("sync: ${arrived.total - before} records in ${now - began} s, ${problem ?: "complete"}")
            shown.update { it.copy(syncs = notes.all, syncProgress = null).withReceived() }
            awake.release()
        }
    }

    private fun problemOf(result: HistoryResult): String? = when (result) {
        HistoryResult.Complete -> null
        is HistoryResult.Partial -> "Not read: ${result.failed.joinToString()}"
        HistoryResult.FastCharging -> "The strap sends nothing while it charges fast"
    }

    /** Streams while the screen is open, and tells the strap to stop when it isn't, as that costs its battery. */
    private suspend fun heartRate(strap: Strap) {
        val live = strap.liveHeartRate ?: return
        visible.collectLatest { open ->
            if (!open) return@collectLatest
            try {
                live.stream { reading -> shown.update { it.copy(bpm = reading.bpm) } }
            } finally {
                shown.update { it.copy(bpm = null) }
                withContext(NonCancellable) {
                    if (strap.connected.value) catching { live.stop() }.onFailure { log("live heart rate didn't stop: $it") }
                }
            }
        }
    }

    private fun stage(now: Stage) = shown.update { it.copy(stage = now) }

    private fun time(name: String) = saved[name]?.toLongOrNull()

    private fun StrapState.withReceived(): StrapState {
        val last = arrived.lastMinute
        val day = last?.let { arrived.minutesBetween(it - DAY_S + MINUTE_S, it + MINUTE_S) } ?: 0
        return copy(received = arrived.kinds, dayMinutes = day, lastMinute = last)
    }

    private companion object {
        const val STRAP = "strap"
        const val LAST_FULL = "lastFullSync"
        const val LAST_TRY = "lastSyncTry"
        const val QUEUE = 5
        const val DAY_S = 86_400L
        const val MINUTE_S = 60L
        const val MS_PER_S = 1_000L
    }
}

/** The last syncs, kept across restarts, so a night can be read in the morning. */
private class SyncNotes(private val saved: Saved) {
    var all: List<SyncNote> = saved[NAME]?.lines().orEmpty().mapNotNull(::read)
        private set

    fun add(note: SyncNote) {
        all = (listOf(note) + all).take(KEPT)
        saved[NAME] = all.joinToString("\n") {
            listOf(it.at, it.seconds, it.records, it.why, it.background, it.problem.orEmpty().replace("\n", " ")).joinToString(SEPARATOR)
        }
    }

    fun clear() {
        all = emptyList()
        saved[NAME] = null
    }

    // The fields in the order [add] writes them.
    @Suppress("MagicNumber")
    private fun read(line: String): SyncNote? {
        val f = line.split(SEPARATOR, limit = 6)
        val at = f[0].toLongOrNull()
        val why = SyncReason.entries.firstOrNull { it.name == f.getOrNull(3) }
        if (f.size < 6 || at == null || why == null) return null
        return SyncNote(at, f[1].toIntOrNull() ?: 0, f[2].toIntOrNull() ?: 0, why, f[4] == "true", f[5].ifEmpty { null })
    }

    private companion object {
        const val NAME = "syncs"
        const val KEPT = 30
        const val SEPARATOR = "|"
    }
}
