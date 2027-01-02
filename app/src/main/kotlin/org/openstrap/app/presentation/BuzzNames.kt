package org.openstrap.app.presentation

import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.CallBuzzLength
import org.openstrap.ui.words.*

val BuzzPattern.label: String
    get() = Strings.app.get(
        when (this) {
            BuzzPattern.ONE_SHORT -> Res.string.core_settings_buzz_single
            BuzzPattern.TWO_SHORT -> Res.string.core_settings_buzz_double
            BuzzPattern.THREE_SHORT -> Res.string.core_settings_buzz_triple
            BuzzPattern.ONE_LONG -> Res.string.core_settings_buzz_long
        },
    )

val CallBuzz.label: String
    get() = Strings.app.get(
        when (this) {
            CallBuzz.STEADY -> Res.string.core_settings_call_steady
            CallBuzz.PULSED -> Res.string.core_settings_call_pulsed
            CallBuzz.GENTLE -> Res.string.core_settings_call_gentle
        },
    )

/** "3 s", or "Until answered". */
val CallBuzzLength.label: String
    get() = seconds?.let { Strings.app.format(Res.string.core_unit_seconds, it.toString()) }
        ?: Strings.app.get(Res.string.core_settings_call_until_answered)
