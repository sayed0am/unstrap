package org.openstrap.core.phone

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.CallBuzzLength

/** What the pages for buzzing on calls and notifications need from the phone: the two accesses and the buzz previews. */
interface BuzzAlerts {
    val callPermission: StateFlow<Boolean>
    val notificationAccess: StateFlow<Boolean>
    /** Whether the strap is there to try a buzz on. */
    val connected: Flow<Boolean>
    /** Reads both accesses again, after the user may have granted one. */
    fun refresh()
    fun hasCallPermission(): Boolean
    /** Plays [pattern] once, so the pattern picker can be felt. */
    suspend fun preview(pattern: BuzzPattern)
    /** Plays the call buzz [style] for [length] as a call would. */
    suspend fun previewCall(style: CallBuzz, length: CallBuzzLength)
}
