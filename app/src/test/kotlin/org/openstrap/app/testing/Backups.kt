package org.openstrap.app.testing

import java.io.ByteArrayOutputStream
import java.io.InputStream
import okio.buffer
import okio.sink
import okio.source
import org.openstrap.app.BuildConfig
import org.openstrap.core.backup.CSV_PAGE
import org.openstrap.core.backup.CsvExporter
import org.openstrap.core.backup.CsvImporter
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.OpenStrapDatabase

/** The zip of everything in a database, as the app writes it. */
suspend fun backupOf(dao: HealthDao, from: Long = 0, to: Long = Long.MAX_VALUE / 2, settings: String? = null): ByteArray =
    ByteArrayOutputStream().also { CsvExporter(dao, BuildConfig.VERSION_NAME).exportZip(it.sink().buffer(), from, to, settings) }.toByteArray()

/** [zip] restored into [db], [batch] rows at a time. */
suspend fun restoreInto(db: OpenStrapDatabase, zip: InputStream, batch: Int = CSV_PAGE): CsvImporter.Result =
    CsvImporter(db, batch).importZip(zip.source().buffer())
