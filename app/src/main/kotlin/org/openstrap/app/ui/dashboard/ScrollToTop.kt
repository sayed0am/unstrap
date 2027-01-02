package org.openstrap.app.ui.dashboard

import androidx.compose.runtime.compositionLocalOf

/** Counts taps on the tab that's showing; each new count scrolls the lists on that tab to the top. */
// The tab bar sits above every list and can't hand each one a count.
@Suppress("CompositionLocalAllowlist", "ComposeCompositionLocalUsage")
val LocalScrollToTop = compositionLocalOf { 0 }
