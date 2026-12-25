package org.openstrap.app.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.openstrap.app.data.settings.CallBuzzLength
import org.openstrap.app.ui.alarms.BuzzLengthSheet
import org.openstrap.app.ui.components.GlassHost
import org.openstrap.app.ui.components.LocalGlassHost
import org.openstrap.app.ui.device.WeightSheet
import org.robolectric.annotation.Config

/** Pins the sheets a number is scrolled to in: the weight and its tenths, and how long a call buzzes. */
class NumberSheetShots : ScreenshotTest() {
    private fun sheet(name: String, content: @Composable () -> Unit) {
        val host = GlassHost()
        shoot("sheets", name) {
            CompositionLocalProvider(LocalGlassHost provides host) {
                Box(Modifier.fillMaxWidth().height(640.dp)) {
                    content()
                    host.layers.forEach { layer -> key(layer) { layer.content.value() } }
                }
            }
        }
    }

    @Test fun kilos() = sheet("weight_kg") { WeightSheet(78.4f, false, {}, {}, {}) }

    @Test fun pounds() = sheet("weight_lb") { WeightSheet(78.4f, true, {}, {}, {}) }

    /** The tenths come after a comma in Spanish. */
    @Test @Config(qualifiers = "+es") fun spanishKilos() = sheet("weight_kg_es") { WeightSheet(78.4f, false, {}, {}, {}) }

    @Test fun seconds() = sheet("buzz_length") { BuzzLengthSheet(CallBuzzLength(3), {}, {}) }

    @Test fun untilAnswered() = sheet("buzz_length_until") { BuzzLengthSheet(CallBuzzLength.UNTIL_ANSWERED, {}, {}) }

    @Test @Config(qualifiers = "+es") fun spanishSeconds() = sheet("buzz_length_es") { BuzzLengthSheet(CallBuzzLength(3), {}, {}) }

    @Test @Config(qualifiers = "+zh-rCN") fun chineseSeconds() = sheet("buzz_length_zh") { BuzzLengthSheet(CallBuzzLength(3), {}, {}) }
}
