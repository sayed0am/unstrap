package org.openstrap.app.ui.device

import kotlinx.datetime.TimeZone
import org.openstrap.app.health.HcAvailability
import org.openstrap.core.settings.HealthConnectAuto
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.Stamp
import org.openstrap.ui.presentation.phoneLocale
import org.openstrap.ui.words.*

/**
 * The auto sync row's value: on and when it last wrote, by [Stamp.of] ("On, last copied 10:42", "Yesterday 10:42",
 * "Tue 10 Nov, 10:42"), off, or stopped by itself and why. [now] in epoch seconds. Stopped with
 * Health Connect gone says to install it where the Play Store has it ([availability]).
 */
fun healthConnectLine(
    auto: HealthConnectAuto,
    now: Long,
    zone: TimeZone,
    locale: PhoneLocale = phoneLocale(),
    availability: HcAvailability = HcAvailability.AVAILABLE,
    strings: Strings = Strings.app,
): String {
    if (!auto.on) return strings.get(
        when (auto.stopped) {
            HealthConnectAuto.Stopped.PERMISSIONS -> Res.string.you_hc_line_stopped_permissions
            HealthConnectAuto.Stopped.UNAVAILABLE ->
                if (availability == HcAvailability.INSTALLABLE) Res.string.you_hc_line_stopped_install
                else Res.string.you_hc_line_stopped_unavailable
            null -> Res.string.you_hc_line_off
        },
    )
    val last = auto.lastSynced ?: return strings.get(Res.string.you_hc_line_on)
    return strings.format(Res.string.you_hc_line_last, Stamp.of(last, now, zone, locale = locale))
}

/** The You page's Health Connect row: on and when it last wrote, off, or stopped and why, in a few words. */
fun healthConnectSummary(
    auto: HealthConnectAuto,
    now: Long,
    zone: TimeZone,
    locale: PhoneLocale = phoneLocale(),
    availability: HcAvailability = HcAvailability.AVAILABLE,
    strings: Strings = Strings.app,
): String =
    when {
        auto.on && auto.lastSynced != null -> healthConnectLine(auto, now, zone, locale, strings = strings)
        auto.on -> strings.get(Res.string.you_value_on)
        auto.stopped == HealthConnectAuto.Stopped.PERMISSIONS -> strings.get(Res.string.you_hc_summary_stopped_permissions)
        auto.stopped == HealthConnectAuto.Stopped.UNAVAILABLE -> strings.get(
            if (availability == HcAvailability.INSTALLABLE) Res.string.you_hc_summary_stopped_install
            else Res.string.you_hc_summary_stopped_unavailable,
        )
        else -> strings.get(Res.string.you_value_off)
    }
