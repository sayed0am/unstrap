package org.openstrap.ui.phone

import androidx.compose.runtime.Composable

/** Puts text on the phone's clipboard. Android also keeps what it is, the label. */
@Composable
expect fun rememberCopy(): (label: String, text: String) -> Unit
