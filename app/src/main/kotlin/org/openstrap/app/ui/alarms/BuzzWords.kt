package org.openstrap.app.ui.alarms

import org.openstrap.ui.alarms.BuzzFailed
import org.openstrap.ui.words.*

/** What a buzz that didn't play says: the strap's own reason, or that it couldn't be buzzed. */
internal fun BuzzFailed.text(strings: Strings = Strings.app): String = reason ?: strings.get(Res.string.you_strap_buzz_failed)
