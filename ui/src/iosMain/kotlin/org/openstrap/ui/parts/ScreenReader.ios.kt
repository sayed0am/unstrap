package org.openstrap.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import platform.UIKit.UIAccessibilityIsVoiceOverRunning

@Composable
@ReadOnlyComposable
actual fun screenReaderOn(): Boolean = UIAccessibilityIsVoiceOverRunning()
