package org.openstrap.ui.drawing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.openstrap.ui.presentation.DOT_GROUP_SPACE

/*
 * The big numbers as plain digits, for whoever turns "Plain numbers" on: Funnel Display Light, tabular, in the box the
 * dots would take, so no layout moves. The app and the widgets both draw them from here.
 */

/** Whether the big numbers are drawn as plain digits rather than dots, in the app and in a widget. */
// A setting every big number reads, many layers down in both Compose and Glance.
@Suppress("CompositionLocalAllowlist", "ComposeCompositionLocalUsage")
val LocalPlainNumbers = staticCompositionLocalOf { false }

/** How far a Funnel Display digit reaches over the baseline, and a round one under it, as shares of the text size. */
internal const val DIGIT_TOP_EM = 0.685f
internal const val OVERSHOOT_EM = 0.01f

/** The digits' weight: Light. */
internal const val PLAIN_WEIGHT = 300

/** Every digit as wide as the next. */
internal const val TABULAR = "tnum"

/**
 * [text] as plain digits draw it: Funnel has no thin space, and the phone's stand-in all but closes the gap that groups
 * thousands, so Funnel's own space takes its place.
 */
fun plainText(text: String): String = text.replace(DOT_GROUP_SPACE, ' ')

/** [text] as plain digits in [box]'s height and at most its width ([LocalPlainNumbers]). */
@Composable
internal expect fun PlainNumber(text: String, box: DotLayout, color: Color, modifier: Modifier = Modifier)
