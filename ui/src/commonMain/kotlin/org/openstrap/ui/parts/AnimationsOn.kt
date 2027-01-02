package org.openstrap.ui.parts

import androidx.compose.runtime.Composable

/**
 * False while the phone is set to show no motion (Android's animator duration scale at 0, the iPhone's Reduce Motion):
 * screens then jump to their end state. Follows the setting while the app is open.
 */
@Composable
expect fun rememberAnimationsOn(): Boolean
