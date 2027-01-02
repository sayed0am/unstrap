package org.openstrap.app.ui.previews

import org.openstrap.ui.parts.CardTone
import org.openstrap.ui.parts.DotMatrixText
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.theme.CardGrid
import org.openstrap.ui.theme.AppType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.openstrap.ui.drawing.DotSize
import org.openstrap.ui.drawing.GlowStyle
import org.openstrap.app.widget.WidgetSamples

/**
 * [GlowCard] as the hero and as a softer second card. The light is blurred off the main thread, so a static preview
 * may show the slab before the glow: use the interactive mode to see it settle.
 */
@LeafPreviews
@Composable
internal fun GlowCardPreview() {
    val recovery = WidgetSamples.recovery(PreviewDay, previewLocale())
    PreviewPage {
        HaloCard(Modifier.fillMaxWidth().height(CardGrid.UnitHeight), tone = CardTone.lit(GlowStyle.Ember.copy(lightLevel = 0.78f))) {
            Column(Modifier.fillMaxSize()) {
                Text(recovery.title, color = Color.White, style = AppType.cardTitle)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(CardGrid.Gap)) {
                    recovery.score?.let { DotMatrixText(it, dot = DotSize.Edge) }
                    recovery.word?.let { Text(it, color = Color.White, style = AppType.secondary) }
                }
            }
        }
        Spacer(Modifier.height(CardGrid.Gap))
        HaloCard(
            Modifier.fillMaxWidth().height(CardGrid.UnitHeight),
            tone = CardTone.lit(GlowStyle.Ember.copy(lightLevel = 0.62f, second = true)),
        ) {
            Text(say("Energy", "الطاقة"), color = Color.White, style = AppType.cardTitle)
        }
    }
}
