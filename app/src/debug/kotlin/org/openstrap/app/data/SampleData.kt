package org.openstrap.app.data

import org.openstrap.core.db.HealthDao
import org.openstrap.core.samples.SampleDays

/** Debug builds only: two made up weeks, so the app can be looked at without a strap. */
object SampleData {
    const val AVAILABLE = true
    suspend fun load(dao: HealthDao) = SampleDays.load(dao)
}
