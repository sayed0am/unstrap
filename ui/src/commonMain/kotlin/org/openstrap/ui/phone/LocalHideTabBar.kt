package org.openstrap.ui.phone

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Hides the app's tab bar while it's given true: the share screen covers the whole screen, even from a page that sits
 * over the tabs (the weekly recap).
 */
val LocalHideTabBar = staticCompositionLocalOf<(Boolean) -> Unit> { {} }
