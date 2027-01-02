package org.openstrap.ui.device

import androidx.compose.runtime.Composable
import org.openstrap.core.settings.PairedDevice
import org.openstrap.core.settings.ZeppAccount

/** What the Strap page asks of the phone it runs on. */
interface StrapSetup {
    /** What a strap paired by its address is called until it says its own name. */
    val strapName: String

    /** The sign-in to Zepp, which has the strap's key. */
    val signIn: ZeppSignIn

    /** Turns Bluetooth on, or opens the page where that's done. */
    fun turnOnBluetooth()

    /** A strap can't be found until the phone's Location is on, and it's off (Android 11). */
    fun needsLocation(): Boolean

    /** Opens the page where Location is turned on. */
    fun turnOnLocation()

    /** Asks the phone to keep the strap at [address] connected in the background. */
    fun keepConnected(address: String)

    /** Opens the phone's question about leaving the app out of battery saving. */
    fun leaveOutOfBatterySaving()
}

/** What a sign-in to Zepp is for: pairing needs the strap's key, and the account page only the sign-in. */
enum class SignInFor { Pairing, Account }

/** A finished sign-in: the [account] to keep, the [strap] found in it with its key, and whether that is a strap from China. */
class SignedIn(val account: ZeppAccount, val strap: PairedDevice?, val china: Boolean?)

/** The phone's sign-in to Zepp, over the page that asked for it. */
interface ZeppSignIn {
    /** [server] is the one the account was on before, tried first. */
    @Composable
    fun Show(purpose: SignInFor, server: String?, onDismiss: () -> Unit, onSignedIn: (SignedIn) -> Unit)
}

/**
 * The app's own updates on the Strap page: the row's [summary], and the version that's [ready] with its [note] for the
 * banner, null without one. [onOpen] opens the Updates page.
 */
class AppUpdateLine(val summary: String, val ready: String?, val note: String?, val onOpen: () -> Unit)
