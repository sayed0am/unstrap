@file:Suppress("MatchingDeclarationName")

package org.openstrap.ui.theme

import androidx.compose.ui.text.font.Font

/** The two Funnel files. Each holds every weight. */
internal enum class FunnelFace { Display, Sans }

/**
 * [face] at [weight]. Both phones read the same two files, in src/androidMain/res/font. Compose's own shared fonts can
 * only be made while a screen is drawn, and the app's text styles are plain values.
 */
internal expect fun funnelFont(face: FunnelFace, weight: Int): Font
