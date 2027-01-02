package org.openstrap.app.export

import androidx.core.net.toUri
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.app.data.BackupRepository
import org.openstrap.app.data.BackupResult
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.phone.Backups
import org.openstrap.core.phone.Restored
import org.openstrap.core.settings.BackupEvery

/** Save a copy and Restore ([copies]) and automatic backup ([auto]), by the address Android gives a picked file or folder. */
class PhoneBackups(private val copies: BackupRepository, private val auto: AutoBackup) : Backups {
    override suspend fun saveCopy(place: String) {
        (copies.exportCsv(place.toUri()) as? BackupResult.Failed)?.let { throw it.error }
    }

    override suspend fun restoreCopy(place: String): Restored = when (val result = copies.importCsv(place.toUri())) {
        is BackupResult.Restored -> Restored(result.total, result.settings, result.skipped)
        is BackupResult.Failed -> throw result.error
        BackupResult.Saved -> error("a restore saves nothing")
    }

    override suspend fun chooseFolder(place: String): Boolean = auto.chooseFolder(place.toUri())
    override suspend fun setEvery(every: BackupEvery) = auto.setEvery(every)
    override suspend fun folder(): BackupFolder =
        auto.folderFiles().let { (names, today) -> BackupFolder(names, today.toKotlinLocalDate()) }
    override suspend fun turnOff() = auto.turnOff()
    override suspend fun backUpNow() = auto.runNow()
}
