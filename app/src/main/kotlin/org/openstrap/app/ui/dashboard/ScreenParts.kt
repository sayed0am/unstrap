package org.openstrap.app.ui.dashboard

import org.openstrap.core.scores.rounded
import org.openstrap.ui.presentation.ChartPoint

fun List<ChartPoint>.avg(): Int? = if (isEmpty()) null else rounded(map { it.y }.average()).toInt()
