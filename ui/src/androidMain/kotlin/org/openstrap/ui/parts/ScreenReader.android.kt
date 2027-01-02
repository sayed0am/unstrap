package org.openstrap.ui.parts

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

@Composable
@ReadOnlyComposable
actual fun screenReaderOn(): Boolean =
    LocalContext.current.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
