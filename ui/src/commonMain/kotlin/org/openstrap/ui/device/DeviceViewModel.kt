package org.openstrap.ui.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openstrap.core.catching
import org.openstrap.core.phone.BackgroundLink
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.phone.BackupOutcome
import org.openstrap.core.phone.Backups
import org.openstrap.core.phone.HealthStore
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.BackupKeep
import org.openstrap.core.settings.BackupState
import org.openstrap.core.settings.HealthConnectAuto
import org.openstrap.core.settings.PairedDevice
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.UserProfile
import org.openstrap.core.settings.WeightRead
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.FoundStrap
import org.openstrap.core.strap.StrapInfo
import org.openstrap.core.strap.StrapLink
import org.openstrap.core.strap.StrapRefusal
import org.openstrap.core.strap.SyncRecord
import org.openstrap.core.strap.SyncState

data class ScanUiState(
    val scanning: Boolean = false,
    val found: List<FoundStrap> = emptyList(),
    val error: String? = null,
)

/**
 * The Strap page and the You page's data rows: pairing, the strap's commands, its phone settings, backup and the health
 * store. The screens only read state and call functions here, so nothing they start dies with the composition
 * (audit A2), and the strap itself stays private.
 */
// Each parameter is one area of the two pages, and there is one function per thing they do.
@Suppress("LongParameterList", "TooManyFunctions")
class DeviceViewModel(
    private val settings: SettingsStore,
    private val strap: StrapLink,
    private val background: BackgroundLink,
    private val scanStraps: () -> Flow<FoundStrap>,
    private val backups: Backups,
    private val healthStore: HealthStore,
    private val sampleData: suspend () -> Unit,
    /** Keeps what went wrong for Diagnostics, as the screen only says it in plain words. */
    private val log: (String) -> Unit = {},
) : ViewModel() {
    /** Restart shows only when the strap reports it: asked by the Device screen as it opens, once per connection. */
    fun checkCanRestart() = viewModelScope.launch { strap.checkCanRestart() }

    val paired: StateFlow<PairedDevice?> =
        settings.pairedDevice.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<UserProfile> =
        settings.profile.stateIn(viewModelScope, SharingStarted.Eagerly, UserProfile())

    fun saveProfile(p: UserProfile) = viewModelScope.launch { settings.saveProfile(p) }

    val connection: StateFlow<ConnectionState> get() = strap.connection
    val sync: StateFlow<SyncState> get() = strap.sync
    val syncRecord: StateFlow<SyncRecord> get() = strap.syncRecord
    val info: StateFlow<StrapInfo?> get() = strap.info
    val findingStrap: StateFlow<Boolean> get() = strap.findingStrap

    fun connect() = strap.connect()
    fun disconnect() = strap.disconnect()
    fun syncNow() = strap.syncNow()

    /** The strap's settings kept on the phone, as the Strap page's rows show them. */
    val buzzOnCalls: StateFlow<Boolean> = settings.buzzOnCalls.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val buzzOnNotifications: StateFlow<Boolean> = settings.buzzOnNotifications.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val wearReminder: StateFlow<Boolean> = settings.wearReminder.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setWearReminder(on: Boolean) = viewModelScope.launch { settings.setWearReminder(on) }

    private val _scan = MutableStateFlow(ScanUiState())
    val scan = _scan.asStateFlow()

    private val _message = MutableStateFlow<DeviceMessage?>(null)

    /** What the last thing asked for came to, for the app to say once. */
    val message = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    private var scanJob: Job? = null

    fun startScan() {
        scanJob?.cancel()
        _scan.value = ScanUiState(scanning = true)
        scanJob = viewModelScope.launch {
            scanStraps()
                .catch { e -> _scan.update { it.copy(scanning = false, error = e.message) } }
                .collect { d ->
                    _scan.update { s ->
                        s.copy(found = (s.found.filter { it.address != d.address } + d).sortedByDescending { it.rssi })
                    }
                }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _scan.update { it.copy(scanning = false) }
    }

    fun pair(address: String, name: String, authKey: String) {
        val key = normalizeAuthKey(authKey)
        if (key == null) {
            val n = authKey.trim().removePrefix("0x").removePrefix("0X").count { it.isLetterOrDigit() }
            _message.value = DeviceMessage.KeyInvalid(n)
            return
        }
        // Trimmed once, as the sheet's own check does, so a pasted address with a trailing space pairs (audit E7).
        val mac = pairAddress(address)
        if (mac == null) {
            _message.value = DeviceMessage.AddressInvalid
            return
        }
        stopScan()
        viewModelScope.launch {
            settings.savePairedDevice(PairedDevice(mac, key, name))
            strap.connect()
            background.check()
            if (background.supported && !background.linked.value) _offerBackground.value = true
        }
    }

    /** Keeps the Zepp sign-in for firmware checks and pairs with [found] straight away; null when Zepp sent no key for a strap. */
    fun signInAndPair(account: ZeppAccount, found: PairedDevice?) = viewModelScope.launch {
        settings.saveZeppAccount(account)
        if (found != null) pair(found.address, found.name, found.authKeyHex) else _message.value = DeviceMessage.NoKey
    }

    fun loadSampleData() = viewModelScope.launch {
        sampleData()
        _message.value = DeviceMessage.SampleLoaded
    }

    /** Set at the end of pairing: the strap page then offers to link the strap in the background, once. */
    private val _offerBackground = MutableStateFlow(false)
    val offerBackground = _offerBackground.asStateFlow()
    fun backgroundOffered() { _offerBackground.value = false }

    val companionDeclined: StateFlow<Boolean> =
        settings.companionDeclined.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The prompt was backed out of: the offer is hidden until the app starts again, and the battery setting shows meanwhile. */
    val backgroundOfferHidden: StateFlow<Boolean> get() = background.offerHidden

    /** "Stay connected in background": whether the phone can link the strap, and whether it is, or saves no battery on the app. */
    val backgroundSupported: Boolean get() = background.supported
    val backgroundLinked: StateFlow<Boolean> get() = background.linked
    val backgroundUnrestricted: StateFlow<Boolean> get() = background.unrestricted

    /** Find strap: buzzes it until stopped or its own time is up. */
    fun findStrap() = viewModelScope.launch {
        catching { strap.findStrap() }.onFailure { _message.value = DeviceMessage.FindFailed(refused("find strap", it)) }
    }

    fun stopFindingStrap() = viewModelScope.launch {
        catching { strap.stopFindingStrap() }
            .onFailure { _message.value = DeviceMessage.StopFindFailed(refused("stop finding strap", it)) }
    }

    /** Restarts the strap; the link drops and the usual reconnect brings it back. */
    fun restartStrap() = viewModelScope.launch {
        _message.value = catching<DeviceMessage> {
            strap.restartStrap()
            DeviceMessage.Restarting
        }.getOrElse { DeviceMessage.RestartFailed(refused("restart strap", it)) }
    }

    fun forget() = viewModelScope.launch {
        strap.disconnect()
        paired.value?.let { background.unlink(it.address) }
        settings.forgetDevice()
    }

    /** Saves everything to [place], the phone's address for a file the user picked. */
    fun saveCopy(place: String) = viewModelScope.launch {
        _message.value = catching<DeviceMessage> {
            backups.saveCopy(place)
            DeviceMessage.CopySaved
        }.getOrElse { DeviceMessage.CopyNotSaved(failed("save a copy", it)) }
    }

    /**
     * Restores a copy from [saveCopy] or automatic backup into what this phone is missing, and the settings in it that
     * this phone hasn't set. Safe to run twice.
     */
    fun restoreCopy(place: String) = viewModelScope.launch {
        _message.value = catching<DeviceMessage> { DeviceMessage.CopyRestored(backups.restoreCopy(place)) }
            .getOrElse { DeviceMessage.CopyNotRestored(failed("restore a copy", it)) }
    }

    val backup: StateFlow<BackupState> = settings.backup
        .stateIn(viewModelScope, SharingStarted.Eagerly, BackupState(null, null, null, null, null))

    /** True while Back up now runs. */
    private val _backingUp = MutableStateFlow(false)
    val backingUp = _backingUp.asStateFlow()

    /**
     * Automatic backup into the folder at [place] the user just picked: keeps the right to write there across restarts,
     * lets go of the folder before, schedules the backup and makes the first one now.
     */
    fun chooseBackupFolder(place: String) = viewModelScope.launch {
        if (!backups.chooseFolder(place)) {
            _message.value = DeviceMessage.FolderRefused
            return@launch
        }
        backUpNow(quiet = true)
    }

    fun setBackupEvery(every: BackupEvery) = viewModelScope.launch { backups.setEvery(every) }

    fun setBackupKeep(keep: BackupKeep) = viewModelScope.launch { settings.setBackupKeep(keep) }

    /** What's in the backup folder, read as the Keep sheet opens. */
    private val _backupFolder = MutableStateFlow(BackupFolder())
    val backupFolder = _backupFolder.asStateFlow()

    fun readBackupFolder() = viewModelScope.launch { _backupFolder.value = backups.folder() }

    /** Stops automatic backup and lets go of its folder. The backups already there stay. */
    fun turnOffBackup() = viewModelScope.launch { backups.turnOff() }

    /** One backup now, the automatic one's way. During a workout it waits for the end instead. [quiet] says only a failure. */
    fun backUpNow(quiet: Boolean = false) = viewModelScope.launch {
        if (_backingUp.value) return@launch
        _backingUp.value = true
        try {
            val outcome = backups.backUpNow()
            if (!quiet || outcome !is BackupOutcome.Done) _message.value = DeviceMessage.BackedUp(outcome)
        } finally {
            _backingUp.value = false
        }
    }

    /** Brings back what the app wrote to the phone's health store, filling gaps only. */
    fun importHealthConnect() = viewModelScope.launch {
        _message.value = catching<DeviceMessage> { DeviceMessage.HealthRestored(healthStore.restore()) }
            .getOrElse { DeviceMessage.HealthNotRestored(failed("health connect import", it)) }
    }

    fun exportHealthConnect() = viewModelScope.launch {
        _message.value = catching<DeviceMessage> { DeviceMessage.HealthCopied(healthStore.copyNow()) }
            .getOrElse { DeviceMessage.HealthNotCopied(failed("health connect export", it)) }
    }

    /** Auto sync to Health Connect, for the You page's row. */
    val healthConnectAuto: StateFlow<HealthConnectAuto> =
        settings.healthConnectAuto.stateIn(viewModelScope, SharingStarted.Eagerly, HealthConnectAuto())

    /** The auto sync switch. On is called once the write permissions are granted, and writes the last 30 days at once. */
    fun setAutoHealthConnect(on: Boolean) = viewModelScope.launch {
        if (!on) { settings.setHealthConnectAuto(false); return@launch }
        _message.value = catching<DeviceMessage> { DeviceMessage.HealthAutoOn(healthStore.startAutoSync()) }
            .getOrElse { DeviceMessage.HealthAutoFailed(failed("health connect auto sync", it)) }
    }

    /** Reading weigh-ins from Health Connect, for its switch. */
    val weightRead: StateFlow<WeightRead> =
        settings.weightRead.stateIn(viewModelScope, SharingStarted.Eagerly, WeightRead())

    /** The weight switch. On is called once the permission is granted, and reads the last 30 days at once. */
    fun setWeightRead(on: Boolean) = viewModelScope.launch {
        if (!on) { healthStore.stopWeight(); return@launch }
        catching { healthStore.startWeight() }.onFailure {
            _message.value = DeviceMessage.WeightNotRead(failed("health connect weight", it))
        }
    }

    /** The You page opened: auto sync turns off, saying why, if the health store or its permissions went away. */
    fun checkAutoHealthConnect() = viewModelScope.launch {
        catching { healthStore.checkAutoSync() }.onFailure { log("health connect: auto sync check failed: $it") }
    }

    /** The raw failure goes to Diagnostics, and comes back for the message. */
    private fun failed(what: String, e: Throwable): Throwable {
        log("$what failed: ${(e as? StrapRefusal)?.cause ?: e}")
        return e
    }

    /** The strap's own reason, or null when it gave none. */
    private fun refused(what: String, e: Throwable): String? = (failed(what, e) as? StrapRefusal)?.message

    companion object {
        private const val KEY_LENGTH = 32
        private val MAC = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")

        fun isAddress(input: String) = pairAddress(input) != null

        /** [input] as the address to pair with, trimmed and upper case, or null when it isn't a Bluetooth address. */
        fun pairAddress(input: String): String? = input.trim().uppercase().takeIf { MAC.matches(it) }

        /** Accepts "0x…", spaces or colons; returns 32 lowercase hex chars or null. */
        fun normalizeAuthKey(input: String): String? {
            val hex = input.trim().removePrefix("0x").removePrefix("0X").filter { it.isLetterOrDigit() }.lowercase()
            return hex.takeIf { it.length == KEY_LENGTH && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
        }
    }
}
