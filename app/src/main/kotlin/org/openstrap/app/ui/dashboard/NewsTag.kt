package org.openstrap.app.ui.dashboard

import androidx.compose.runtime.Immutable

/** A tag's words and whether it's about a goal (true) or a value off your normal. */
@Immutable
data class NewsTag(val text: String, val goal: Boolean)
