package org.openstrap.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.platform.LoadedFont
import kotlin.test.Test
import kotlin.test.assertTrue

/** The iPhone finds the two font files that Android keeps among its own resources. */
class FunnelFontTest {
    @OptIn(ExperimentalTextApi::class)
    @Test
    fun theIphoneReadsBothFonts() = FunnelFace.entries.forEach { face ->
        val font = funnelFont(face, 600) as LoadedFont
        assertTrue(font.data.size > SMALLEST, "$face is ${font.data.size} bytes")
    }

    private companion object {
        const val SMALLEST = 10_000
    }
}
