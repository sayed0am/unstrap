package org.openstrap.iphone

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.openstrap.protocol.helio.HelioKind
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import kotlin.time.Clock

/** Where the strap's key is kept: the iPhone's Keychain, in Swift. Called on any thread. */
interface KeySafe {
    fun read(): String?
    fun save(key: String)
    fun remove()
}

/** The screen, in Swift. Called on the main thread. */
interface Screen {
    fun show(state: StrapState)
    fun add(line: String)
}

/**
 * All of the app behind the screen. Made on the main thread, as soon as the app starts, also when iOS starts it in the background for the
 * strap: that is what brings the connection back.
 */
class UnstrapApp(private val keys: KeySafe, private val screen: Screen) {
    private val strapQueue = StrapQueue()
    private val scope = CoroutineScope(SupervisorJob() + strapQueue)
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val file = LogFile(logPath) { line -> main.launch { screen.add(line) } }
    private val phone = thisPhone(scope, strapQueue.queue, ::log)
    private val keeper = StrapKeeper(
        scope, HelioKind,
        PhoneParts(phone.bluetooth, SavedInDefaults(), ExtraTime(scope, ::log), ::log) { Clock.System.now().epochSeconds },
    )

    /** Only in the simulator. */
    val pretend: PretendControls? get() = phone.pretend

    init {
        remove(firstLogPath)
        log("== app started")
        main.launch { keeper.state.collect(screen::show) }
        if (keeper.paired) {
            val key = keys.read()?.let(::keyBytes)
            if (key == null) log("a strap is paired, but its key can't be read") else keeper.start(key)
        }
    }

    /** From any thread, and in order. */
    private fun log(text: String) {
        scope.launch { file.add(text) }
    }

    /** Whether [key] looks like a strap's key: 32 hex digits, with or without `0x` in front. */
    fun isKey(key: String): Boolean = keyBytes(key) != null

    /** Looks for a strap and logs in with [key], which is kept once the strap has taken it. */
    fun pair(key: String) {
        val bytes = keyBytes(key) ?: return
        keeper.start(bytes) { keys.save(key.trim().removePrefix("0x")) }
    }

    fun forget() {
        keys.remove()
        keeper.forget()
    }

    fun syncNow() = keeper.syncNow()

    fun setVisible(visible: Boolean) = keeper.setVisible(visible)

    private fun keyBytes(key: String): ByteArray? {
        val digits = key.trim().removePrefix("0x")
        return if (KEY.matches(digits)) digits.hexToByteArray() else null
    }

    companion object {
        private val KEY = Regex("[0-9a-fA-F]{32}")

        private val documents: String
            get() = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first().toString()

        val logPath: String get() = "$documents/unstrap-log-2.txt"

        /** The first version's log. It held bytes of health readings, so it doesn't stay on the phone. */
        private val firstLogPath: String get() = "$documents/unstrap-log.txt"
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun remove(path: String) {
    NSFileManager.defaultManager.removeItemAtPath(path, null)
}

/** iOS's extra time for work begun in the background. */
private class ExtraTime(private val scope: CoroutineScope, private val log: (String) -> Unit) : Awake {
    // Taken on the main thread, where the app is made. Asking for time works on any.
    private val app = UIApplication.sharedApplication

    override fun hold(why: String, onEnd: () -> Unit): Awake.Hold {
        var task = UIBackgroundTaskInvalid
        fun end() {
            if (task == UIBackgroundTaskInvalid) return
            app.endBackgroundTask(task)
            task = UIBackgroundTaskInvalid
        }
        task = app.beginBackgroundTaskWithName(why) {
            log("iOS ends the extra time to $why")
            onEnd()
            // After what [onEnd] set off, which runs there too. iOS ends an app that keeps the time.
            scope.launch { end() }
        }
        if (task == UIBackgroundTaskInvalid) onEnd()
        return Awake.Hold(::end)
    }
}
