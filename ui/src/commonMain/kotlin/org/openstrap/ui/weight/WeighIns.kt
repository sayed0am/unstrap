package org.openstrap.ui.weight

import kotlinx.datetime.LocalDate
import org.openstrap.core.db.WeighIn

/** The weight log as a screen shows it: the [entries], newest first, in kilos or pounds, seen from [today]. */
data class WeighIns(val entries: List<WeighIn>, val imperial: Boolean, val today: LocalDate)
