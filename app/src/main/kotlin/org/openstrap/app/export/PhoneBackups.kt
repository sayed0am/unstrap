package org.openstrap.app.export

import android.content.ContentResolver
import androidx.core.net.toUri
import java.io.FileNotFoundException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.toKotlinLocalDate
import okio.buffer
import okio.sink
import okio.source
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.phone.Backups
import org.openstrap.core.phone.Restored
import org.openstrap.core.repositories.BackupRepository
import org.openstrap.core.settings.BackupEvery

/** Save a copy and Restore ([copies]) and automatic backup ([auto]), by the address Android gives a picked file or folder. */
class PhoneBackups(
    private val files: ContentResolver,
    private val copies: BackupRepository,
    private val auto: AutoBackup,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : Backups {
    override suspend fun saveCopy(place: String) = withContext(io) {
        val out = files.openOutputStream(place.toUri()) ?: throw FileNotFoundException("no output stream for $place")
        out.use { copies.write(it.sink().buffer()) }
    }

    override suspend fun restoreCopy(place: String): Restored = withContext(io) {
        val zip = files.openInputStream(place.toUri()) ?: throw FileNotFoundException("no input stream for $place")
        zip.use { copies.restore(it.source().buffer()) }
    }

    override suspend fun chooseFolder(place: String): Boolean = auto.chooseFolder(place.toUri())
    override suspend fun setEvery(every: BackupEvery) = auto.setEvery(every)
    override suspend fun folder(): BackupFolder =
        auto.folderFiles().let { (names, today) -> BackupFolder(names, today.toKotlinLocalDate()) }
    override suspend fun turnOff() = auto.turnOff()
    override suspend fun backUpNow() = auto.runNow()
}
