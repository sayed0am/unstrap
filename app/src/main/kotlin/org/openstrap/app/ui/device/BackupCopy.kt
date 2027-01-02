package org.openstrap.app.ui.device

import org.openstrap.core.scores.phoneZone
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import org.openstrap.core.phone.BackupOutcome
import org.openstrap.app.presentation.Stamp
import org.openstrap.app.presentation.Units
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.BackupFailure
import org.openstrap.core.settings.BackupKeep
import org.openstrap.core.settings.BackupState
import kotlinx.datetime.TimeZone
import org.openstrap.ui.words.*

/** The words of backup on the You and Backup pages and in its messages. The text is in res/values/strings_you_data.xml. */
object BackupCopy {
    /** The Automatic backup row's value: off, waiting for the first one, the last one, or why the last one failed. */
    fun status(
        state: BackupState,
        now: Long,
        zone: TimeZone = phoneZone(),
        locale: PhoneLocale = phoneLocale(),
        strings: Strings = Strings.app,
    ): String {
        if (!state.on) return strings.get(Res.string.you_backup_status_off)
        if (state.failed != null) return strings.get(Res.string.you_backup_summary_failed)
        val done = state.lastDone ?: return strings.get(
            if (state.every == BackupEvery.SYNC) Res.string.you_backup_status_waiting_sync else Res.string.you_backup_status_waiting,
        )
        return strings.format(Res.string.you_backup_last, whenDone(done, now, zone, locale))
    }

    /** The You page's Backup row: off, waiting for the first one, the last one, or that it failed (the page says why). */
    fun summary(
        state: BackupState,
        now: Long,
        zone: TimeZone = phoneZone(),
        locale: PhoneLocale = phoneLocale(),
        strings: Strings = Strings.app,
    ): String {
        if (!state.on) return strings.get(Res.string.you_value_off)
        if (state.failed != null) return strings.get(Res.string.you_backup_summary_failed)
        val done = state.lastDone ?: return strings.get(Res.string.you_backup_summary_waiting)
        return strings.format(Res.string.you_backup_last, whenDone(done, now, zone, locale))
    }

    /** Why a backup failed, said once. */
    fun failure(f: BackupFailure, strings: Strings = Strings.app): String = strings.get(
        when (f) {
            BackupFailure.FolderGone -> Res.string.you_backup_failure_folder_gone
            BackupFailure.PermissionLost -> Res.string.you_backup_failure_permission
            BackupFailure.NoSpace -> Res.string.you_backup_failure_no_space
            BackupFailure.CantWrite -> Res.string.you_backup_failure_cant_write
            BackupFailure.Other -> Res.string.you_backup_failure_other
        },
    )

    /** The banner's reason, as a phrase with no stop. */
    fun failureShort(f: BackupFailure, strings: Strings = Strings.app): String = strings.get(
        when (f) {
            BackupFailure.FolderGone -> Res.string.you_backup_failed_folder_gone
            BackupFailure.PermissionLost -> Res.string.you_backup_failed_permission
            BackupFailure.NoSpace -> Res.string.you_backup_failed_no_space
            BackupFailure.CantWrite -> Res.string.you_backup_failed_cant_write
            BackupFailure.Other -> Res.string.you_backup_failed_other
        },
    )

    /** "03:12", "Yesterday 03:12", "Tue 10 Nov, 03:12": [Stamp.of], on the phone's clock. */
    fun whenDone(epochSeconds: Long, now: Long, zone: TimeZone, locale: PhoneLocale = phoneLocale()): String =
        Stamp.of(epochSeconds, now, zone, locale = locale)

    /**
     * Where the folder picker opens when backup is first turned on. The top of the phone's storage can't be chosen
     * ("Can't use this folder"), Documents can, and a folder made inside it too.
     */
    val DOCUMENTS: android.net.Uri
        get() = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

    /**
     * What a restore says, short enough for a toast: what came back, and rows that couldn't be read. Records already on
     * this phone aren't counted, since restoring only fills gaps.
     */
    fun restored(
        records: Int, settings: Boolean, skipped: Int, locale: PhoneLocale = phoneLocale(), strings: Strings = Strings.app,
    ): String {
        val count = Units.count(records.toLong(), locale)
        val what = when {
            records > 0 && settings -> strings.plural(Res.plurals.you_backup_restored_records_settings, records, count)
            records > 0 -> strings.plural(Res.plurals.you_backup_restored_records, records, count)
            settings -> strings.get(Res.string.you_backup_restored_settings)
            else -> strings.get(Res.string.you_backup_restored_nothing)
        }
        if (skipped <= 0) return what
        val rows = strings.plural(Res.plurals.you_backup_restored_skipped, skipped, Units.count(skipped.toLong(), locale))
        return strings.format(Res.string.you_backup_restored_with_skipped, what, rows)
    }

    fun every(every: BackupEvery, strings: Strings = Strings.app): String = strings.get(
        when (every) {
            BackupEvery.SYNC -> Res.string.you_backup_every_sync
            BackupEvery.DAY -> Res.string.you_backup_every_day
            BackupEvery.WEEK -> Res.string.you_backup_every_week
        },
    )

    fun keep(keep: BackupKeep, strings: Strings = Strings.app): String =
        keep.count?.let { strings.format(Res.string.you_backup_keep_last, it) } ?: strings.get(Res.string.you_backup_keep_all)

    /** The Backup folder row's value. */
    fun folder(state: BackupState, strings: Strings = Strings.app): String =
        state.folderName ?: strings.get(Res.string.you_backup_folder_unknown)

    /** What Back up now says when it's done. */
    fun outcome(o: BackupOutcome, strings: Strings = Strings.app): String = when (o) {
        is BackupOutcome.Done -> strings.format(Res.string.you_backup_outcome_done, o.name)
        BackupOutcome.Recording -> strings.get(Res.string.you_backup_outcome_recording)
        BackupOutcome.Off -> strings.get(Res.string.you_backup_outcome_off)
        is BackupOutcome.Failed -> strings.format(Res.string.you_backup_outcome_failed, failure(o.failure, strings))
    }
}
