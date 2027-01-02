package org.openstrap.ui.parts

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
internal actual fun OnBack(back: () -> Unit) = BackHandler(onBack = back)
