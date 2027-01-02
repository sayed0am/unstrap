package org.openstrap.app.ui.firmware

import org.openstrap.app.ui.device.ErrorCopy
import org.openstrap.ui.firmware.FirmwareProblem
import org.openstrap.ui.firmware.text
import org.openstrap.ui.words.*

/** What a firmware check, download or install that went wrong says. */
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
