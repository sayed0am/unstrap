package org.openstrap.app.device

import org.openstrap.app.R
import org.openstrap.app.ble.GattException
import org.openstrap.app.ble.GattTimeoutException
import org.openstrap.app.ble.GattUnusableException
import org.openstrap.app.i18n.PhoneStrings
import org.openstrap.protocol.ProtocolException
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.core.strap.LoginRefusedException
import org.openstrap.protocol.auth.AuthException

/**
 * Turns a failed connect into what the Device page says. The raw exception text ("Disconnected (status 133)") goes to
 * the log only (audit E6).
 */
object ConnectErrors {
    fun reason(e: Throwable, strings: PhoneStrings = PhoneStrings.app): String = strings.get(
        when {
            e.isPermission() -> R.string.system_connect_permission
            e is GattUnusableException -> R.string.system_connect_bad_address
            e is GattTimeoutException || e is ProtocolTimeoutException -> R.string.system_connect_timeout
            e is GattException -> R.string.system_connect_link_dropped
            e is ProtocolException -> R.string.system_connect_protocol
            else -> R.string.system_connect_failed
        },
    )

    /**
     * True when trying again can't help until the user acts (grants the permission, pairs again), so no reconnect is
     * scheduled (audit E4) and background triggers stop trying.
     */
    fun isFinal(e: Throwable): Boolean =
        when (e) {
            is GattUnusableException -> true
            is AuthException -> PairingErrors.keyRejected(e.status)
            is LoginRefusedException -> true
            else -> e.isPermission()
        }

    private fun Throwable.isPermission(): Boolean = generateSequence(this) { it.cause }.any { it is SecurityException }
}
