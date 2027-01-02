package org.openstrap.app.ui.firmware

import org.openstrap.app.ui.device.ErrorCopy
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.ImageWarning
import org.openstrap.core.strap.InstallStage
import org.openstrap.core.strap.UpdatePart
import org.openstrap.ui.firmware.FirmwareProblem
import org.openstrap.ui.firmware.InstallBlock
import org.openstrap.ui.words.*

// What the Firmware page says. The text is in res/values/strings_you_firmware.xml.

/** The part's name, or what the update service calls it for a kind the app doesn't know. */
internal fun UpdatePart.label(strings: Strings = Strings.app): String = when (kind) {
    "firmware" -> strings.get(Res.string.core_firmware_part_firmware)
    "resource" -> strings.get(Res.string.core_firmware_part_resources)
    "baseResource" -> strings.get(Res.string.core_firmware_part_base_resources)
    "extResource" -> strings.get(Res.string.core_firmware_part_extra_resources)
    "font" -> strings.get(Res.string.core_firmware_part_font)
    "gps" -> strings.get(Res.string.core_firmware_part_gps)
    else -> kind
}

internal fun FirmwareImage.title(strings: Strings = Strings.app): String =
    part?.let { strings.format(Res.string.you_firmware_part_title, it.label(strings), it.version) }
        ?: strings.get(Res.string.you_firmware_file_title)

internal fun ImageWarning.text(strings: Strings = Strings.app): String = when (this) {
    ImageWarning.FromFile -> strings.get(Res.string.you_firmware_file_untrusted)
    ImageWarning.Unsigned -> strings.get(Res.string.you_firmware_file_unsigned)
    is ImageWarning.WrongProduct -> strings.format(Res.string.you_firmware_wrong_product, product, expected)
    // The plural only needs the count's form, and a size past Int's range reads as many.
    is ImageWarning.WrongSize -> strings.plural(
        Res.plurals.you_firmware_wrong_size, says.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), strings.number(says.toDouble(), 0),
    )
}

internal fun InstallBlock.text(strings: Strings = Strings.app): String = when (this) {
    InstallBlock.NotConnected -> strings.get(Res.string.you_firmware_block_connect)
    InstallBlock.BatteryUnknown -> strings.get(Res.string.you_firmware_block_battery_unknown)
    is InstallBlock.BatteryLow -> strings.format(Res.string.you_firmware_block_battery, above, percent)
    InstallBlock.NoService -> strings.get(Res.string.system_firmware_no_service)
}

internal fun InstallStage.text(strings: Strings = Strings.app): String = strings.get(
    when (this) {
        InstallStage.Starting -> Res.string.you_firmware_step_starting
        InstallStage.Sending -> Res.string.you_firmware_step_sending
        InstallStage.Validating -> Res.string.you_firmware_step_validating
        InstallStage.Applying -> Res.string.you_firmware_step_applying
        InstallStage.Restarting -> Res.string.you_firmware_step_restarting
    },
)

internal fun FirmwareProblem.text(strings: Strings = Strings.app): String = when (this) {
    FirmwareProblem.NoAccount -> strings.get(Res.string.you_firmware_no_account)
    FirmwareProblem.NoVersion -> strings.get(Res.string.you_firmware_no_version)
    is FirmwareProblem.UnknownPart -> strings.format(Res.string.you_firmware_unknown_part, kind)
    is FirmwareProblem.FileSize -> strings.plural(Res.plurals.you_firmware_file_size, bytes, strings.number(bytes.toDouble(), 0))
    FirmwareProblem.FileUnread -> strings.get(Res.string.you_firmware_file_unread)
    is FirmwareProblem.Blocked -> by.joinToString(" ") { it.text(strings) }
    FirmwareProblem.UpdatesOff -> strings.get(Res.string.you_firmware_install_failed)
    is FirmwareProblem.Check -> ErrorCopy.firmware(error, strings.get(Res.string.you_firmware_check_failed), strings)
    is FirmwareProblem.Download -> ErrorCopy.firmware(error, strings.get(Res.string.you_firmware_download_failed), strings)
    is FirmwareProblem.Install -> ErrorCopy.firmware(error, strings.get(Res.string.you_firmware_install_failed), strings)
}
