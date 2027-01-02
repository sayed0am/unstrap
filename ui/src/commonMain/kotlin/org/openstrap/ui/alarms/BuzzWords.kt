package org.openstrap.ui.alarms

import org.openstrap.ui.words.*

/** What a buzz that didn't play says: the strap's own reason, or that it couldn't be buzzed. */
fun BuzzFailed.text(strings: Strings = Strings.app): String = reason ?: strings.get(Res.string.you_strap_buzz_failed)

/** What the Strap page's Phone alerts row says: "Calls and notifications", "Calls", "Notifications" or "Off". */
fun phoneAlertsSummary(calls: Boolean, notifications: Boolean, strings: Strings = Strings.app): String = strings.get(
    when {
        calls && notifications -> Res.string.you_phone_summary_both
        calls -> Res.string.you_phone_summary_calls
        notifications -> Res.string.you_phone_summary_notifications
        else -> Res.string.you_value_off
    },
)
