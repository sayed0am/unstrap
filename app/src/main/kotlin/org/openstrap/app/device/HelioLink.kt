package org.openstrap.app.device

import org.openstrap.core.strap.StrapLink

/** The app's link to the Helio Strap as the pages use it. It says why in words when the strap refuses or doesn't answer. */
class HelioLink(private val strap: StrapController) : StrapLink by strap {
    override suspend fun restartStrap() = asked { strap.restartStrap() }
    override suspend fun findStrap() = asked { strap.findStrap() }
    override suspend fun stopFindingStrap() = asked { strap.stopFindingStrap() }
}
