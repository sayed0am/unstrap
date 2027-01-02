package org.openstrap.app.ui.root

import org.openstrap.ui.phone.rememberNotice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow
import org.openstrap.core.strap.SyncSkip
import org.openstrap.ui.words.*

/** Says why a sync the user asked for, from a pull or a Sync now button, sent nothing. Once for the whole app. */
@Composable
internal fun SyncSkippedToast(skipped: Flow<SyncSkip>) {
    val say = rememberNotice()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(skipped, lifecycle, say) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            skipped.collect {
                val text = when (it) {
                    SyncSkip.UpToDate -> Res.string.day_pull_up_to_date
                    SyncSkip.JustTried -> Res.string.day_pull_just_tried
                }
                say(Strings.app.get(text))
            }
        }
    }
}
