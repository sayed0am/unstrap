package org.openstrap.ui.parts

import androidx.compose.runtime.Composable

/**
 * Android's back gesture or button, or a swipe from the iPhone's left edge, calls [back] while this is on screen and
 * [enabled]. The last one on screen wins.
 */
@Composable
expect fun OnBack(enabled: Boolean = true, back: () -> Unit)
