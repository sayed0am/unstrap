package org.openstrap.ui.alarms

import org.openstrap.ui.words.*

/** What a buzz that didn't play says: the strap's own reason, or that it couldn't be buzzed. */
fun BuzzFailed.text(strings: Strings = Strings.app): String = reason ?: strings.get(Res.string.you_strap_buzz_failed)
