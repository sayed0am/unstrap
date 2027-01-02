package org.openstrap.core.backup

import okio.BufferedSink
import okio.BufferedSource

// The zip a backup is. Android has zips in Java; on Apple's systems the zip is read and written here, with their zlib.

/** Writes a zip, one file after another. [close] finishes it and closes what it is written to. */
internal interface ZipWriter : AutoCloseable {
    /** Adds the file [name], which [fill] writes. */
    suspend fun file(name: String, fill: suspend (BufferedSink) -> Unit)
}

/** Reads a zip from its start, one file after another. [close] closes what it is read from. */
internal interface ZipReader : AutoCloseable {
    /**
     * The name of the next file, or null when there are no more, which something that isn't a zip has none of. Throws
     * when the file before it was damaged.
     */
    fun next(): String?

    /** What the file [next] gave holds. It ends where the file does. */
    val contents: BufferedSource
}

internal expect fun zipWriter(to: BufferedSink): ZipWriter

internal expect fun zipReader(from: BufferedSource): ZipReader
