package org.openstrap.ui.drawing

/** A stretch of sleep on a [GlowHypnogram]: start and end as fractions of the night, and its row. */
data class StageStretch(val from: Float, val to: Float, val row: Int)
