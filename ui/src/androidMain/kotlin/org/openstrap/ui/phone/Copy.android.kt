package org.openstrap.ui.phone

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberCopy(): (label: String, text: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { label: String, text: String ->
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }
}
