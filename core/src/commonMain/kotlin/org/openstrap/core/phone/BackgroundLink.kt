package org.openstrap.core.phone

import kotlinx.coroutines.flow.StateFlow

/** What lets the app stay connected to the strap in the background, where the phone has to allow it. */
interface BackgroundLink {
    /** The phone can link the app to the strap. */
    val supported: Boolean

    /** The paired strap is linked. */
    val linked: StateFlow<Boolean>

    /** The user backed out of the phone's prompt: the offer is hidden until the app starts again. */
    val offerHidden: StateFlow<Boolean>

    /** The phone doesn't hold the app back to save battery, whichever way that came about. */
    val unrestricted: StateFlow<Boolean>

    /** Reads it all from the phone again. The user can change it there at any time. */
    suspend fun check()

    /** Removes the link to the strap at [address], when there is one. */
    suspend fun unlink(address: String)
}
