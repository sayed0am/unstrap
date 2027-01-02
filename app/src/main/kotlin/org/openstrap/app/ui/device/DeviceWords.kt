package org.openstrap.app.ui.device

import org.openstrap.ui.device.BackupCopy
import org.openstrap.ui.presentation.Units
import org.openstrap.ui.device.DeviceMessage
import org.openstrap.ui.words.*

/** What the Strap and You pages say about something asked for. The text is in res/values/strings_you_*.xml. */
// One line for each message.
@Suppress("CyclomaticComplexMethod")
internal fun DeviceMessage.text(strings: Strings = Strings.app): String = when (this) {
    is DeviceMessage.KeyInvalid -> strings.format(Res.string.you_pair_key_invalid, entered)
    DeviceMessage.AddressInvalid -> strings.get(Res.string.you_pair_address_invalid)
    DeviceMessage.NoKey -> strings.get(Res.string.you_pair_no_key)
    DeviceMessage.SampleLoaded -> strings.get(Res.string.you_strap_sample_loaded)
    is DeviceMessage.FindFailed -> reason ?: strings.get(Res.string.you_strap_buzz_failed)
    is DeviceMessage.StopFindFailed -> reason ?: strings.get(Res.string.you_strap_stop_buzz_failed)
    DeviceMessage.Restarting -> strings.get(Res.string.you_strap_restarting)
    is DeviceMessage.RestartFailed -> reason ?: strings.get(Res.string.you_strap_restart_failed)
    DeviceMessage.CopySaved -> strings.get(Res.string.you_backup_saved_copy)
    is DeviceMessage.CopyNotSaved -> ErrorCopy.saveCopy(error, strings)
    is DeviceMessage.CopyRestored -> restored.run { BackupCopy.restored(records, settings, skipped, strings = strings) }
    is DeviceMessage.CopyNotRestored -> ErrorCopy.restoreCopy(error, strings)
    DeviceMessage.FolderRefused -> strings.get(Res.string.you_backup_folder_refused)
    is DeviceMessage.BackedUp -> BackupCopy.outcome(outcome, strings)
    is DeviceMessage.HealthRestored ->
        if (records == 0) strings.get(Res.string.you_hc_restored_none)
        else strings.plural(Res.plurals.you_hc_restored, records, Units.count(records.toLong()))
    is DeviceMessage.HealthNotRestored -> ErrorCopy.healthConnect(strings.get(Res.string.you_hc_restore_failed), error, strings)
    is DeviceMessage.HealthCopied -> strings.plural(Res.plurals.you_hc_wrote, records, strings.number(records.toDouble(), 0))
    is DeviceMessage.HealthNotCopied -> ErrorCopy.healthConnect(strings.get(Res.string.you_hc_write_failed), error, strings)
    is DeviceMessage.HealthAutoOn -> strings.plural(Res.plurals.you_hc_auto_wrote, records, strings.number(records.toDouble(), 0))
    is DeviceMessage.HealthAutoFailed -> ErrorCopy.healthConnect(strings.get(Res.string.you_hc_auto_failed), error, strings)
    is DeviceMessage.WeightNotRead -> ErrorCopy.healthConnect(strings.get(Res.string.you_hc_weight_failed), error, strings)
}
