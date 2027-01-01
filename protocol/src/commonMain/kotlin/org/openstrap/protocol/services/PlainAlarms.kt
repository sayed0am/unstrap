package org.openstrap.protocol.services

import org.openstrap.core.strap.StrapAlarm

/** This alarm as the app knows it, with the rest of it kept to send back. */
fun Alarm.plain(): StrapAlarm = StrapAlarm(index, hour, minute, days, enabled, own = this)

/** This alarm as the strap takes it, with what it had before in the parts the app doesn't know. */
fun StrapAlarm.toAlarm(): Alarm =
    (own as? Alarm)?.copy(index = slot, hour = hour, minute = minute, days = days, enabled = enabled)
        ?: Alarm(slot, hour, minute, days, enabled)
