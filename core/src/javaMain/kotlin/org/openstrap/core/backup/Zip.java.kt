package org.openstrap.core.backup

import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.buffer
import okio.sink
import okio.source

internal actual fun zipWriter(to: BufferedSink): ZipWriter = object : ZipWriter {
    private val zip = ZipOutputStream(to.outputStream())

    override suspend fun file(name: String, fill: suspend (BufferedSink) -> Unit) {
        zip.putNextEntry(ZipEntry(name))
        // Not closed, which would close the zip.
        zip.sink().buffer().also { fill(it) }.flush()
        zip.closeEntry()
    }

    override fun close() = zip.close()
}

internal actual fun zipReader(from: BufferedSource): ZipReader = object : ZipReader {
    private val zip = ZipInputStream(from.inputStream())
    override var contents: BufferedSource = Buffer()
        private set

    override fun next(): String? = zip.nextEntry?.name?.also { contents = zip.source().buffer() }
    override fun close() = zip.close()
}
