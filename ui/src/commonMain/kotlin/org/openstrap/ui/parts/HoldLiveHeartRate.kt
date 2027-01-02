package org.openstrap.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import org.openstrap.ui.phone.LocalPhone

/**
 * Holds the strap's live heart rate while this is composed and [active], for a screen that shows it. As in Zepp, live
 * HR streams only while a screen uses it (and the app is in front) or a workout records. Previews hold nothing.
 */
@Composable
fun HoldLiveHeartRate(active: Boolean = true) {
    val phone = LocalPhone.current ?: return
    val key = remember { Any() }
    DisposableEffect(phone, active) {
        phone.showLiveHeartRate(key, active)
        onDispose { phone.showLiveHeartRate(key, false) }
    }
}
