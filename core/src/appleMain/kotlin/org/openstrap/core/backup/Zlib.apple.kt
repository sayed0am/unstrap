@file:OptIn(ExperimentalForeignApi::class)

package org.openstrap.core.backup

import kotlin.time.Clock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.free
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import okio.BufferedSource
import okio.EOFException
import okio.IOException
import okio.Timeout
import org.openstrap.core.scores.phoneZone
import platform.zlib.MAX_WBITS
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream
import platform.zlib.crc32 as zlibCrc32

/** The checksum [so] of what came before, with [bytes] after it. */
internal fun crc32(so: UInt, bytes: ByteArray): UInt =
    if (bytes.isEmpty()) so
    else bytes.usePinned { zlibCrc32(so.convert(), it.addressOf(0).reinterpret(), bytes.size.convert()).toUInt() }

/** Now, as a zip writes it: two shorts with the local date and time, to two seconds. */
@Suppress("MagicNumber") // Where each part of the time sits.
internal fun dosTime(): Int = Clock.System.now().toLocalDateTime(phoneZone()).run {
    val date = (year - 1980).coerceAtLeast(0) shl 9 or (month.number shl 5) or day
    date shl 16 or (hour shl 11) or (minute shl 5) or (second / 2)
}

/** The file [name] as it was before it was deflated. It takes from [zip] no more than the file's own bytes. */
internal class Inflated(private val zip: BufferedSource, private val name: String) : ZipData {
    private val stream = nativeHeap.alloc<z_stream>()
    private val output = ByteArray(OUTPUT)
    private var ended = false
    private var closed = false
    override var count = 0L
        private set

    init {
        // Minus: a zip has the deflated data alone, without zlib's own header.
        check(inflateInit2(stream.ptr, -MAX_WBITS) == Z_OK) { "zlib didn't start" }
    }

    override fun read(sink: Buffer, byteCount: Long): Long {
        check(!closed) { "$name is closed" }
        while (!ended) {
            val n = step(minOf(byteCount, OUTPUT.toLong()).toInt())
            if (n > 0) {
                sink.write(output, 0, n)
                return n.toLong()
            }
        }
        return -1
    }

    /** Inflates the next bytes into [output], at most [room] of them, and says how many came. */
    private fun step(room: Int): Int {
        if (!zip.request(1)) throw EOFException("the zip ends inside $name")
        // Looked at, not taken: only zlib knows where the data ends.
        val input = zip.peek().run { readByteArray(minOf(zip.buffer.size, INPUT)) }
        val result = input.usePinned { from ->
            output.usePinned { to ->
                stream.next_in = from.addressOf(0).reinterpret()
                stream.avail_in = input.size.convert()
                stream.next_out = to.addressOf(0).reinterpret()
                stream.avail_out = room.convert()
                inflate(stream.ptr, Z_NO_FLUSH)
            }
        }
        if (result != Z_OK && result != Z_STREAM_END && result != Z_BUF_ERROR) throw IOException("$name is damaged")
        val used = input.size - stream.avail_in.toInt()
        zip.skip(used.toLong())
        count += used
        ended = result == Z_STREAM_END
        return room - stream.avail_out.toInt()
    }

    override fun timeout(): Timeout = Timeout.NONE

    override fun close() {
        if (closed) return
        closed = true
        inflateEnd(stream.ptr)
        nativeHeap.free(stream)
    }

    private companion object {
        const val INPUT = 8192L
        const val OUTPUT = 32_768
    }
}
