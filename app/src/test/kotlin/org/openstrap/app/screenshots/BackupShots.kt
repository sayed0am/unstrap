package org.openstrap.app.screenshots

import kotlinx.datetime.LocalTime
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.openstrap.app.export.BackupFiles
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.app.ui.device.BackupPage
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.BackupKeep
import org.openstrap.core.settings.BackupState
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDateTime

/** Pins the Backup page with How often and Keep, and their sheets (#95). */
class BackupShots : ScreenshotTest() {
    private val done = LocalDateTime(today(), LocalTime(0, 0)).epochSeconds(phoneZone())
    private val state = BackupState("content://tree", "Documents/unstrap", done, null, null, BackupEvery.SYNC, BackupKeep.LAST_30)
    private val names = (1L..30).map { BackupFiles.name(today().minusDays(it)) }

    private fun page(name: String, open: String? = null, pick: String? = null) {
        val host = GlassHost()
        shoot(
            "backup", name,
            prepare = {
                if (open != null) compose.onNodeWithText(open).performClick()
                if (pick != null) {
                    // The sheet's layer is composed a frame after the tap, and laid out on the one after.
                    repeat(2) {
                        Snapshot.sendApplyNotifications()
                        compose.mainClock.advanceTimeBy(SETTLE_MS)
                    }
                    compose.onNodeWithText(pick).performSemanticsAction(SemanticsActions.OnClick)
                }
            },
        ) {
            CompositionLocalProvider(LocalGlassHost provides host) {
                Box(Modifier.fillMaxWidth().height(914.dp)) {
                    BackupPage(state, false, BackupFolder(names, today()), PaddingValues(), {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                    host.layers.forEach { layer -> key(layer) { layer.content.value() } }
                }
            }
        }
    }

    @Test fun backup() = page("backup")

    @Test @Config(qualifiers = "+es") fun spanishBackup() = page("backup_es")

    @Test fun howOften() = page("backup_often", open = "How often")

    @Test @Config(qualifiers = "+es") fun spanishHowOften() = page("backup_often_es", open = "Con qué frecuencia")

    @Test fun keep() = page("backup_keep", open = "Keep", pick = "Last 7")

}
