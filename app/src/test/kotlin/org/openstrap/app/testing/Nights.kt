package org.openstrap.app.testing

import java.time.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.core.db.SleepSession
import org.openstrap.core.repositories.SleepNight

/** [SleepNight] of a java.time [date], as the tests have their dates. */
fun sleepNight(
    date: LocalDate, session: SleepSession?, hrv: Float? = null, skinTemperature: Float? = null, spo2: Float? = null, breathing: Float? = null,
) = SleepNight(date.toKotlinLocalDate(), session, hrv, skinTemperature, spo2, breathing)
