package org.openstrap.core.backup

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.Buffer
import okio.BufferedSink
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.OpenStrapDatabase

/**
 * Writes each table of user data ([CSV_TABLES]) as a CSV file inside one zip. Timestamps are ISO-8601 UTC plus raw epoch seconds.
 * [app] is the version of the app that writes it. [CsvImporter] reads the zip back.
 */
class CsvExporter(private val dao: HealthDao, private val app: String) {

    /** The zip, into [out], which is closed. [settings], when given, goes in beside the tables as [SettingsBackup.FILE]. */
    suspend fun exportZip(out: BufferedSink, from: Long = 0, to: Long = Long.MAX_VALUE / 2, settings: String? = null) {
        zipWriter(out).use { zip ->
            val rows = CSV_TABLES.associateWith { table ->
                var written = 0
                zip.file(table.file) { written = table.writeTo(it, from, to) }
                written
            }
            if (settings != null) zip.file(SettingsBackup.FILE) { it.writeUtf8(settings) }
            zip.file(MANIFEST) { it.writeUtf8(manifest(rows)) }
        }
    }

    /** What the zip holds, for anything reading it (docs/backup-format.md). Restore doesn't need it. */
    private fun manifest(tables: Map<CsvTable<*>, Int>): String = buildJsonObject {
        put("format", FORMAT)
        put("app", app)
        put("database", OpenStrapDatabase.VERSION)
        put("made", iso(Clock.System.now().epochSeconds))
        put("tables", JsonArray(tables.map { (table, rows) ->
            buildJsonObject {
                put("file", table.file)
                put("columns", JsonArray(table.header.split(',').map(::JsonPrimitive)))
                put("rows", rows)
            }
        }))
    }.pretty()

    /** The table's file, written a page at a time as the rows are read ([CsvTable.forEachPage]). */
    private suspend fun <T> CsvTable<T>.writeTo(to: BufferedSink, from: Long, until: Long): Int {
        var rows = 0
        to.writeUtf8(header + "\n")
        forEachPage(dao, from, until) { page -> rows += page.size; to.writeRows(page.map(row)) }
        return rows
    }

    companion object {
        const val MANIFEST = "manifest.json"

        /** Goes up when a column or a file goes away (docs/backup-format.md). */
        const val FORMAT = 1

        fun iso(epochSeconds: Long): String = Instant.fromEpochSeconds(epochSeconds).toString()

        fun stageName(stage: Int) = when (stage) {
            0 -> "awake"; 1 -> "light"; 2 -> "deep"; 3 -> "rem"; else -> "unknown"
        }

        private fun BufferedSink.writeRows(rows: List<List<Any?>>) {
            for (row in rows) writeUtf8(row.joinToString(",", postfix = "\n") { v -> v?.toString()?.let(::escape).orEmpty() })
        }

        /** [rows] under their [header], as a table's file has them. */
        fun csv(header: String, rows: List<List<Any?>>): String = Buffer().apply {
            writeUtf8(header + "\n")
            writeRows(rows)
        }.readUtf8()

        /** Quotes a cell that holds a comma, a quote or a line break, as [CsvReader] reads it back. */
        private fun escape(s: String): String =
            if (s.any { it in SPECIAL }) "\"" + s.replace("\"", "\"\"") + "\"" else s

        /** The characters that make a cell need quotes. */
        private const val SPECIAL = ",\"\n\r"
    }
}
