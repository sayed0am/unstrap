package org.openstrap.core.backup

import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.Deflater
import okio.DeflaterSink
import okio.EOFException
import okio.IOException
import okio.Sink
import okio.Source
import okio.Timeout
import okio.buffer
import platform.zlib.Z_DEFAULT_COMPRESSION

internal actual fun zipWriter(to: BufferedSink): ZipWriter = AppleZipWriter(to)

internal actual fun zipReader(from: BufferedSource): ZipReader = AppleZipReader(from)

/**
 * Writes a zip as Java does, so either phone reads what the other wrote: each file deflated, with its checksum and sizes
 * after it, and the list of files at the end. No file may pass 4 GB, where a zip needs another layout.
 */
private class AppleZipWriter(private val to: BufferedSink) : ZipWriter {
    private class Entry(val name: ByteArray, val time: Int, val start: Long, val crc: Int, val packed: Long, val size: Long)

    private val entries = mutableListOf<Entry>()
    private var written = 0L

    /** Writes what [write] makes, counting it. */
    private fun put(write: Buffer.() -> Unit) {
        val bytes = Buffer().apply(write)
        written += bytes.size
        to.write(bytes, bytes.size)
    }

    override suspend fun file(name: String, fill: suspend (BufferedSink) -> Unit) {
        val start = written
        val bytes = name.encodeToByteArray()
        val time = dosTime()
        put {
            writeIntLe(LOCAL)
            header(bytes, time, crc = 0, packed = 0, size = 0)
            write(bytes)
        }
        val packed = Counted { buffer, count -> to.write(buffer, count) }
        var crc = 0u
        val deflated = DeflaterSink(packed, Deflater(Z_DEFAULT_COMPRESSION, nowrap = true)).buffer()
        val plain = Counted { buffer, count ->
            val part = buffer.readByteArray(count)
            crc = crc32(crc, part)
            deflated.write(part)
        }
        try {
            plain.buffer().also { fill(it) }.flush()
        } finally {
            // Ends the deflated data too, and frees what zlib holds.
            deflated.close()
        }
        written += packed.count
        entries += Entry(bytes, time, start, crc.toInt(), packed.count, plain.count)
        put {
            writeIntLe(DESCRIPTOR)
            writeIntLe(crc.toInt())
            writeIntLe(small(packed.count))
            writeIntLe(small(plain.count))
        }
    }

    override fun close() {
        try {
            val start = written
            for (e in entries) put {
                writeIntLe(CENTRAL)
                writeShortLe(VERSION)
                header(e.name, e.time, e.crc, e.packed, e.size)
                // No comment, first disk, no attributes.
                write(ByteArray(CENTRAL_BLANKS))
                writeIntLe(small(e.start))
                write(e.name)
            }
            val size = written - start
            put {
                writeIntLe(END)
                writeIntLe(0)
                repeat(2) { writeShortLe(entries.size) }
                writeIntLe(small(size))
                writeIntLe(small(start))
                writeShortLe(0)
            }
        } finally {
            to.close()
        }
    }

    /** What a file's own header and its line in the list at the end share. */
    private fun Buffer.header(name: ByteArray, time: Int, crc: Int, packed: Long, size: Long) {
        writeShortLe(VERSION)
        writeShortLe(AFTER or UTF8)
        writeShortLe(DEFLATED)
        writeIntLe(time)
        writeIntLe(crc)
        writeIntLe(small(packed))
        writeIntLe(small(size))
        writeShortLe(name.size)
        writeShortLe(0)
    }

    private fun small(size: Long): Int {
        if (size > MOST) throw IOException("too big for a zip: $size")
        return size.toInt()
    }
}

/** Hands on what it is given and counts it. It never closes or flushes what is behind it. */
private class Counted(private val write: (Buffer, Long) -> Unit) : Sink {
    var count = 0L
        private set

    override fun write(source: Buffer, byteCount: Long) {
        write.invoke(source, byteCount)
        count += byteCount
    }

    override fun flush() = Unit
    override fun timeout(): Timeout = Timeout.NONE
    override fun close() = Unit
}

/**
 * Reads a zip from its start, as Java's ZipInputStream does, so a file needs no size in its header and the list at the
 * end isn't needed. Each file is checked against its checksum and size.
 */
private class AppleZipReader(private val zip: BufferedSource) : ZipReader {
    private var file: ZipFile? = null
    override var contents: BufferedSource = Buffer()
        private set

    override fun next(): String? {
        file?.finish()
        file = null
        contents = Buffer()
        if (!zip.request(HEADER) || zip.peek().readIntLe() != LOCAL) return null
        zip.skip(Int.SIZE_BYTES + Short.SIZE_BYTES.toLong())
        val flags = zip.readShortLe().toInt()
        val method = zip.readShortLe().toInt()
        zip.skip(Int.SIZE_BYTES.toLong())
        val crc = zip.readIntLe()
        var packed = zip.readIntLe().toUInt().toLong()
        var size = zip.readIntLe().toUInt().toLong()
        val nameSize = zip.readShortLe().toUShort().toLong()
        val extraSize = zip.readShortLe().toUShort().toLong()
        val name = zip.readUtf8(nameSize)
        val big = sizes64(Buffer().apply { zip.readFully(this, extraSize) })
        if (big != null) {
            if (size == MOST) size = big.readLongLe()
            if (packed == MOST) packed = big.readLongLe()
        }
        if (flags and ENCRYPTED != 0) throw IOException("$name is encrypted")
        val after = flags and AFTER != 0
        val data = when {
            method == DEFLATED -> Inflated(zip, name)
            method == STORED && !after -> Stored(zip, packed, name)
            else -> throw IOException("$name is packed in a way unstrap can't read: $method")
        }
        val end = if (after) null else ZipFile.End(crc, packed, size)
        file = ZipFile(zip, name, data, end, big != null).also { contents = it.buffer() }
        return name
    }

    /** The sizes of a file over 4 GB, or of one that could have been, from its header's [extra]. */
    private fun sizes64(extra: Buffer): Buffer? {
        while (extra.size >= Int.SIZE_BYTES) {
            val id = extra.readShortLe().toInt()
            val size = extra.readShortLe().toUShort().toLong()
            val field = Buffer().apply { extra.readFully(this, minOf(size, extra.size)) }
            if (id == ZIP64) return field
        }
        return null
    }

    override fun close() {
        file?.close()
        zip.close()
    }
}

/** The data of a file in a zip, as [count] bytes of the zip. Gives -1 where the file ends. */
internal interface ZipData : Source {
    val count: Long
}

/** One file of a zip: what [data] gives, checked at its end against [end], or what follows the data when that is null. */
private class ZipFile(
    private val zip: BufferedSource, private val name: String, private val data: ZipData,
    private var end: End?, private val big: Boolean,
) : Source {
    class End(val crc: Int, val packed: Long, val size: Long)

    private var crc = 0u
    private var size = 0L
    private var ended = false
    private val part = Buffer()

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (ended) return -1
        val n = data.read(part, byteCount)
        if (n == -1L) {
            check(end ?: after())
        } else {
            val bytes = part.readByteArray()
            crc = crc32(crc, bytes)
            size += n
            sink.write(bytes)
        }
        return n
    }

    /** What is written after the data of a file whose header came before its sizes were known. */
    private fun after(): End {
        if (zip.request(Int.SIZE_BYTES.toLong()) && zip.peek().readIntLe() == DESCRIPTOR) zip.skip(Int.SIZE_BYTES.toLong())
        fun size() = if (big) zip.readLongLe() else zip.readIntLe().toUInt().toLong()
        return End(zip.readIntLe(), size(), size())
    }

    private fun check(end: End) {
        ended = true
        data.close()
        if (end.crc != crc.toInt() || end.size != size || end.packed != data.count) throw IOException("$name is damaged")
    }

    /** Reads what is left, so the file is checked and the zip stands at the next one. */
    fun finish() {
        val rest = Buffer()
        while (read(rest, PART) != -1L) rest.clear()
    }

    override fun timeout(): Timeout = Timeout.NONE
    override fun close() = data.close()
}

/** A file that isn't packed. */
private class Stored(private val zip: BufferedSource, private val size: Long, private val name: String) : ZipData {
    override var count = 0L
        private set

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (count == size) return -1
        val n = zip.read(sink, minOf(byteCount, size - count))
        if (n == -1L) throw EOFException("the zip ends inside $name")
        count += n
        return n
    }

    override fun timeout(): Timeout = Timeout.NONE
    override fun close() = Unit
}

private const val LOCAL = 0x04034b50
private const val CENTRAL = 0x02014b50
private const val END = 0x06054b50
private const val DESCRIPTOR = 0x08074b50

/** A local header without its name. */
private const val HEADER = 30L

/** The comment's size, the disk, and two kinds of attributes in the list at the end. */
private const val CENTRAL_BLANKS = 10

/** Zip 2.0, the first with deflate. */
private const val VERSION = 20
private const val STORED = 0
private const val DEFLATED = 8

// Flags: encrypted, the checksum and sizes come after the data, and the name is UTF-8.
private const val ENCRYPTED = 1
private const val AFTER = 8
private const val UTF8 = 0x800

/** The extra field that holds sizes over 4 GB. */
private const val ZIP64 = 1

/** The most a size of four bytes says, which also means the size is in [ZIP64]. */
private const val MOST = 0xFFFFFFFFL

/** Read at a time. */
private const val PART = 8192L
