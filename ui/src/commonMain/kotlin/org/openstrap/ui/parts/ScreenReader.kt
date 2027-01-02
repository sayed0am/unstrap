package org.openstrap.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/** Whether a screen reader that moves through the page by touch is on now: TalkBack, or the iPhone's VoiceOver. */
@Composable
@ReadOnlyComposable
expect fun screenReaderOn(): Boolean
