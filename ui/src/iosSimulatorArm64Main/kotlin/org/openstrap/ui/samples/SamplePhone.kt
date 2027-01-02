package org.openstrap.ui.samples

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openstrap.core.phone.BackgroundLink
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.phone.BackupOutcome
import org.openstrap.core.phone.Backups
import org.openstrap.core.phone.HealthStore
import org.openstrap.core.phone.Restored
import org.openstrap.core.phone.RouteRoads
import org.openstrap.core.scores.Route
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.BackupFailure
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.StrapLink
import org.openstrap.ui.device.SignInFor
import org.openstrap.ui.device.SignedIn
import org.openstrap.ui.device.StrapSetup
import org.openstrap.ui.device.ZeppSignIn
import org.openstrap.ui.phone.Phone
import org.openstrap.ui.phone.PhoneLocation
import org.openstrap.ui.phone.PhoneSharing

/** Settings kept only while the app runs. */
internal class SettingsInMemory : DataStore<Preferences> {
    private val one = Mutex()
    override val data = MutableStateFlow(emptyPreferences())

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        one.withLock { transform(data.value).also { data.value = it } }
}

/** A phone that has nothing to offer the screens: no location, no other apps, no roads. */
internal class SamplePhone(override val strap: StrapLink, override val settings: SettingsStore) : Phone {
    override val roads = object : RouteRoads {
        override suspend fun snap(route: List<Route.Point>) = RouteRoads.Outcome.Failed
    }
    override val location = object : PhoneLocation {
        override fun allowed() = false
        override fun ready() = false
        override fun openSettings() = Unit
        override fun listen(onAccuracy: (Float?) -> Unit): () -> Unit = {}
    }
    override val sharing = object : PhoneSharing {
        override suspend fun route(start: Long, gpx: String) = false
        override suspend fun picture(picture: ImageBitmap) = Unit
        override suspend fun savePicture(picture: ImageBitmap, name: String) = false

        @Composable
        override fun photoPicker(onPick: (String) -> Unit): () -> Unit = {}

        @Composable
        override fun filePicker(onPick: (String) -> Unit): () -> Unit = {}
        override suspend fun readPhoto(photo: String): ImageBitmap? = null
    }

    override fun showLiveHeartRate(key: Any, shown: Boolean) = Unit
}

/** What the Strap page asks of the phone. Nothing happens here, as the simulator has no Bluetooth. */
internal object SampleSetup : StrapSetup {
    override val strapName = "Strap"
    override val signIn = object : ZeppSignIn {
        @Composable
        override fun Show(purpose: SignInFor, server: String?, onDismiss: () -> Unit, onSignedIn: (SignedIn) -> Unit) = Unit
    }

    override fun turnOnBluetooth() = Unit
    override fun needsLocation() = false
    override fun turnOnLocation() = Unit
    override fun keepConnected(address: String) = Unit
    override fun leaveOutOfBatterySaving() = Unit
}

/** iOS keeps the app connected without being asked. */
internal object SampleBackground : BackgroundLink {
    override val supported = false
    override val linked = MutableStateFlow(true)
    override val offerHidden = MutableStateFlow(true)
    override val unrestricted = MutableStateFlow(true)
    override suspend fun check() = Unit
    override suspend fun unlink(address: String) = Unit
}

/** No files to write to or read from. */
internal object SampleBackups : Backups {
    override suspend fun saveCopy(place: String) = Unit
    override suspend fun restoreCopy(place: String) = Restored(0, settings = false, skipped = 0)
    override suspend fun chooseFolder(place: String) = false
    override suspend fun setEvery(every: BackupEvery) = Unit
    override suspend fun folder() = BackupFolder()
    override suspend fun turnOff() = Unit
    override suspend fun backUpNow(): BackupOutcome = BackupOutcome.Failed(BackupFailure.FolderGone)
}

/** No health store. */
internal object SampleHealthStore : HealthStore {
    override suspend fun restore() = 0
    override suspend fun copyNow() = 0
    override suspend fun startAutoSync() = 0
    override suspend fun checkAutoSync() = Unit
    override suspend fun startWeight() = Unit
    override suspend fun stopWeight() = Unit
}
