package org.openstrap.core.backup

import okio.BufferedSource

/**
 * Reads CSV records one at a time from [source], as [CsvExporter] writes them: commas separate cells, double quotes
 * wrap a cell, "" inside one is a quote, and a quoted cell may hold commas and line breaks. Records end at \n, \r\n
 * or \r outside quotes. Blank lines are skipped. It never closes [source], so it can read one file of a zip and stop.
 * Every character it looks for is one byte in UTF-8 and never part of another, so it goes by bytes.
 */
class CsvReader(private val source: BufferedSource) {
    private val chunk = ByteArray(CHUNK)
    private var at = 0
    private var end = 0
    private val cell = Cell()

    /** The next byte, or [END]. */
    private fun read(): Int {
        if (at == end) {
            at = 0
            end = source.read(chunk).coerceAtLeast(0)
            if (end == 0) return END
        }
        return chunk[at++].toInt() and BYTE
    }

    /** The next record's cells, or null at the end. */
    fun next(): List<String>? {
        while (true) {
            val cells = record() ?: return null
            if (cells.size > 1 || cells[0].isNotEmpty()) return cells
        }
    }

    /** Every record left. */
    fun all(): List<List<String>> = generateSequence { next() }.toList()

    /** Reads the next byte if it is [wanted] and says so, else leaves it to be read next. */
    private fun take(wanted: Int): Boolean {
        val next = read()
        if (next != wanted && next != END) at--
        return next == wanted
    }

    private fun record(): List<String>? {
        var c = read()
        if (c == END) return null
        val cells = mutableListOf<String>()
        var quoted = false
        while (c != END) {
            when {
                quoted && c == QUOTE -> if (take(QUOTE)) cell.add(QUOTE) else quoted = false
                quoted -> cell.add(c)
                c == QUOTE -> quoted = true
                c == COMMA -> cells += cell.text()
                c == LF || c == CR -> {
                    // A \r ends the record alone or with the \n after it.
                    if (c == CR) take(LF)
                    break
                }
                else -> cell.add(c)
            }
            c = read()
        }
        cells += cell.text()
        return cells
    }

    /** The bytes of the cell being read. */
    private class Cell {
        private var bytes = ByteArray(FIRST)
        private var size = 0

        fun add(byte: Int) {
            if (size == bytes.size) bytes = bytes.copyOf(size * 2)
            bytes[size++] = byte.toByte()
        }

        /** What was added, and starts the next cell. */
        fun text(): String = bytes.decodeToString(0, size).also { size = 0 }
    }

    private companion object {
        /** What [read] gives when there is nothing more. */
        const val END = -1
        /** A byte as a number from 0, which [END] never is. */
        const val BYTE = 0xFF
        const val QUOTE = '"'.code
        const val COMMA = ','.code
        const val LF = '\n'.code
        const val CR = '\r'.code

        /** Bytes read at a time, and room for most cells. */
        const val CHUNK = 8192
        const val FIRST = 64
    }
}
