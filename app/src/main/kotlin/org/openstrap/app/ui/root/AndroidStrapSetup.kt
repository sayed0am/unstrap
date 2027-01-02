package org.openstrap.app.ui.root

import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentSender
import android.location.LocationManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import org.jetbrains.compose.resources.stringResource
import org.openstrap.app.device.BlePermissions
import org.openstrap.app.device.CompanionLink
import org.openstrap.app.ui.zepp.ZeppSignInDialog
import org.openstrap.app.zepp.HELIO_STRAP_NAME
import org.openstrap.ui.device.SignInFor
import org.openstrap.ui.device.SignedIn
import org.openstrap.ui.device.StrapSetup
import org.openstrap.ui.device.ZeppSignIn
import org.openstrap.ui.words.*

/** What the Strap page asks of Android. The answer to its prompt to stay connected goes back to [companion]. */
@Composable
internal fun rememberStrapSetup(companion: CompanionLink): StrapSetup {
    val context = LocalContext.current
    val notLinked = stringResource(Res.string.you_strap_not_linked)
    val batteryFailed = stringResource(Res.string.you_strap_battery_settings_failed)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        // Backed out of, the offer hides for now and the page says what else keeps the strap connected.
        if (!companion.onResult(result.resultCode)) context.say(notLinked)
    }
    return remember(context, companion, launcher, batteryFailed) {
        AndroidStrapSetup(context, companion, batteryFailed) { launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }
}

private class AndroidStrapSetup(
    private val context: Context,
    private val companion: CompanionLink,
    private val batteryFailed: String,
    private val launch: (IntentSender) -> Unit,
) : StrapSetup {
    override val strapName = HELIO_STRAP_NAME
    override val signIn = ZeppWebSignIn

    /** Android shows its own dialog. Where that can't be asked (no permission yet, or a phone that refuses), the settings open. */
    // Without the permission the start throws, which is caught.
    @SuppressLint("MissingPermission")
    override fun turnOnBluetooth() {
        runCatching { context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } }
    }

    /** Android 11 only reports Bluetooth scan results while Location is on. */
    override fun needsLocation() = BlePermissions.scanNeedsLocationOn &&
        context.getSystemService(LocationManager::class.java)?.isLocationEnabled == false

    override fun turnOnLocation() = context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    override fun keepConnected(address: String) {
        val activity = context.findActivity() ?: return
        companion.associate(activity, address, launch = launch, onError = context::say)
    }

    override fun leaveOutOfBatterySaving() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData("package:${context.packageName}".toUri()),
            )
        }.onFailure { context.say(batteryFailed) }
    }
}

/** Zepp's own page in a WebView. */
internal object ZeppWebSignIn : ZeppSignIn {
    @Composable
    override fun Show(purpose: SignInFor, server: String?, onDismiss: () -> Unit, onSignedIn: (SignedIn) -> Unit) {
        val pairing = purpose == SignInFor.Pairing
        ZeppSignInDialog(
            preferredApiBase = server,
            confirmLabel = stringResource(if (pairing) Res.string.you_pair_confirm else Res.string.you_zepp_save_sign_in),
            requireKey = pairing,
            onDismiss = onDismiss,
            onConfirm = { listing, strap -> onSignedIn(SignedIn(listing.account(strap), strap?.toPair, strap?.china)) },
        )
    }
}

private fun Context.say(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
