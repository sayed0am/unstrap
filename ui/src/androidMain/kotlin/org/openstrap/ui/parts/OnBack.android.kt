package org.openstrap.ui.parts

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun OnBack(enabled: Boolean, back: () -> Unit) = BackHandler(enabled, back)
