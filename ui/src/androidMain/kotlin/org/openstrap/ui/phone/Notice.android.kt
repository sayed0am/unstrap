package org.openstrap.ui.phone

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberNotice(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) { { text: String -> Toast.makeText(context, text, Toast.LENGTH_SHORT).show() } }
}
