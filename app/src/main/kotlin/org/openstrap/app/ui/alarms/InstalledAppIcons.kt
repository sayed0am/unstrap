package org.openstrap.app.ui.alarms

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import org.openstrap.app.device.InstalledApps

/** The phone's app icons for Apps that buzz, kept as long as its view model, so one that scrolls back isn't read again. */
class InstalledAppIcons(private val installed: InstalledApps) : ViewModel() {
    private val icons = LruCache<Pair<String, Int>, ImageBitmap>(ICONS_KEPT)

    suspend fun icon(app: String, px: Int): ImageBitmap? =
        icons[app to px] ?: installed.icon(app, px)?.asImageBitmap()?.also { icons.put(app to px, it) }

    private companion object {
        /** About 8 MB of icons on a sharp screen. */
        const val ICONS_KEPT = 150
    }
}
