package org.openstrap.app.ui.alarms

import org.openstrap.ui.alarms.StrapProblem
import org.openstrap.ui.words.*

/** What the alarm and health pages say when the strap couldn't be asked: its own reason, or that it couldn't be read. */
internal fun StrapProblem.text(strings: Strings = Strings.app): String = when (this) {
    is StrapProblem.Refused -> reason ?: strings.get(Res.string.you_alarms_read_failed)
    StrapProblem.NotLoaded -> strings.get(Res.string.you_alarms_not_loaded)
    StrapProblem.SettingNotTaken -> strings.get(Res.string.you_strap_setting_not_taken)
}
