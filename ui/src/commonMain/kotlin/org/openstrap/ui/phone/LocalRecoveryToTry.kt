package org.openstrap.ui.phone

import androidx.compose.runtime.compositionLocalOf

/**
 * A Recovery score the detail shows in place of the real one, so the arc gauge can be checked on a phone whose Recovery
 * is still learning. Only a debug build gives one.
 */
val LocalRecoveryToTry = compositionLocalOf<Int?> { null }
