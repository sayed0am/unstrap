package org.openstrap.ui.phone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIAccessibilityAnnouncementNotification
import platform.UIKit.UIAccessibilityPostNotification
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UIView
import platform.UIKit.UIViewAnimationOptionCurveEaseIn

@Composable
actual fun rememberNotice(): (String) -> Unit {
    val page = LocalUIViewController.current
    return remember(page) { { text: String -> page.view.window?.let { say(it, text) } } }
}

/** A dark pill with [text] near the foot of [over], gone again after [SHOWN_S]. VoiceOver reads it out. */
@OptIn(ExperimentalForeignApi::class)
private fun say(over: UIView, text: String) {
    val (width, height) = over.bounds.useContents { size.width to size.height }
    val label = UILabel().apply {
        this.text = text
        numberOfLines = 0
        textAlignment = NSTextAlignmentCenter
        textColor = UIColor.whiteColor
        backgroundColor = UIColor(white = PILL_GREY, alpha = 1.0)
        font = UIFont.systemFontOfSize(TEXT_PT)
        userInteractionEnabled = false
        clipsToBounds = true
    }
    val room = CGSizeMake(width - 2 * (SIDE_PT + PAD_PT), height)
    val (textWidth, textHeight) = label.sizeThatFits(room).useContents { this.width to this.height }
    val w = textWidth + 2 * PAD_PT
    val h = textHeight + PAD_PT
    label.setFrame(CGRectMake((width - w) / 2, height - FOOT_PT - h, w, h))
    label.layer.cornerRadius = minOf(h / 2, PAD_PT)
    over.addSubview(label)
    UIAccessibilityPostNotification(UIAccessibilityAnnouncementNotification, text)
    UIView.animateWithDuration(
        FADE_S, SHOWN_S, UIViewAnimationOptionCurveEaseIn, { label.alpha = 0.0 }, { label.removeFromSuperview() },
    )
}

private const val SHOWN_S = 2.0
private const val FADE_S = 0.3
private const val TEXT_PT = 14.0
private const val PAD_PT = 20.0
private const val SIDE_PT = 24.0

/** Clear of the floating tab bar. */
private const val FOOT_PT = 120.0
private const val PILL_GREY = 0.18
