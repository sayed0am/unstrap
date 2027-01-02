package org.openstrap.ui.parts

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.openstrap.ui.theme.Greys
import org.openstrap.ui.theme.Ink

/**
 * The platform's switch (Material 3), in the app's colours: a white track with a black knob when on, [Greys.Control]
 * with a grey knob when off. Never a colour: a switch track is white when on, not a sport's (workout rules section 5,
 * guarded by HaloRulesTest).
 */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Switch(
        checked, onCheckedChange, modifier, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.Black, checkedTrackColor = Color.White, checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Ink.Tertiary, uncheckedTrackColor = Greys.Control, uncheckedBorderColor = Color.Transparent,
        ),
    )
}
