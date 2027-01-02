package org.openstrap.ui.phone

import androidx.compose.runtime.Composable
import platform.UIKit.UIPasteboard

@Composable
actual fun rememberCopy(): (label: String, text: String) -> Unit = { _, text -> UIPasteboard.generalPasteboard.string = text }
