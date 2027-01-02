package org.openstrap.ui.weight

/** What the Weight page does to the log. */
class WeightActions(
    val onAdd: (time: Long, kg: Float) -> Unit,
    val onEdit: (id: String, time: Long, kg: Float) -> Unit,
    val onDelete: (id: String) -> Unit,
)
