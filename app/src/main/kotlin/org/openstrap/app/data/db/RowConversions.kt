package org.openstrap.app.data.db

import java.time.LocalDate
import kotlinx.datetime.toJavaLocalDate
import org.openstrap.core.db.SleepSession
import org.openstrap.core.scores.strapDate as sharedStrapDate

// What the row types in :core can't hold themselves, because it uses types that are still in the app.

/** The strap's day for this sleep, null for a row from before v2. */
val SleepSession.strapDate: LocalDate? get() = sharedStrapDate?.toJavaLocalDate()
