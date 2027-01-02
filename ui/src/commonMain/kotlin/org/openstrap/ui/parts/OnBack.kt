package org.openstrap.ui.parts

import androidx.compose.runtime.Composable

/** Android's back gesture or button calls [back] while this is on screen. An iPhone has neither, so there it does nothing. */
@Composable
internal expect fun OnBack(back: () -> Unit)
