package org.openstrap.app.ui.dashboard

import org.openstrap.ui.presentation.ChartPoint

fun List<ChartPoint>.avg(): Int? = if (isEmpty()) null else Math.round(map { it.y }.average()).toInt()
