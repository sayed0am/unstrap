package org.openstrap.iphone

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.seekToEndOfFile
import platform.Foundation.writeData

/** Small things in the app's own settings, which iOS can read while the phone is locked. */
internal class SavedInDefaults(private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults) : Saved {
    override fun get(name: String): String? = defaults.stringForKey(name)

    override fun set(name: String, value: String?) =
        if (value == null) defaults.removeObjectForKey(name) else defaults.setObject(value, name)
}

/**
 * What happened, a line each with its time, kept across restarts: after a night it says when iOS woke the app and what
 * the strap sent. It never holds the key or a reading. Written on one thread.
 */
internal class LogFile(val path: String, private val onLine: (String) -> Unit) {
    private val time = NSDateFormatter().apply {
        locale = NSLocale("en_US_POSIX")
        dateFormat = "yyyy-MM-dd HH:mm:ss.SSS"
    }
    private val file: NSFileHandle?

    init {
        val files = NSFileManager.defaultManager
        val size = NSFileHandle.fileHandleForWritingAtPath(path)?.let { f -> f.seekToEndOfFile().also { f.closeFile() } }
        // A new one when there is none, or when it grew too long to send.
        if (size == null || size > MOST_BYTES) files.createFileAtPath(path, null, null)
        file = NSFileHandle.fileHandleForWritingAtPath(path)?.apply { seekToEndOfFile() }
    }

    fun add(text: String) {
        val line = "${time.stringFromDate(NSDate())} $text"
        file?.writeData("$line\n".encodeToByteArray().data())
        onLine(line)
    }

    private companion object {
        const val MOST_BYTES = 5_000_000uL
    }
}
