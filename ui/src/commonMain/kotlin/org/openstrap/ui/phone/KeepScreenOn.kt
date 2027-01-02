package org.openstrap.ui.phone

import androidx.compose.runtime.Composable

/** Keeps the screen lit while [on] and this is shown. */
@Composable
expect fun KeepScreenOn(on: Boolean)
