package org.openstrap.ui.phone

import androidx.compose.runtime.Composable

/** Says a line over whatever is on screen for a moment: Android's toast, and one that looks like it on the iPhone. */
@Composable
expect fun rememberNotice(): (String) -> Unit
