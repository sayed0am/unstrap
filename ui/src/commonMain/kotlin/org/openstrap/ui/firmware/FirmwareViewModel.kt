package org.openstrap.ui.firmware

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openstrap.core.catching
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.FirmwareUpdate
import org.openstrap.core.strap.InstallStage
import org.openstrap.core.strap.NotAnImageException
import org.openstrap.core.strap.StrapFirmware
import org.openstrap.core.strap.StrapInfo
import org.openstrap.core.strap.StrapLink
import org.openstrap.core.strap.UpdatePart

sealed interface FirmwareStep {
    data object Idle : FirmwareStep
    data object Checking : FirmwareStep

    /** The [update] that waits, or null when the strap is up to date. */
    data class Checked(val update: FirmwareUpdate?) : FirmwareStep
    data class Downloading(val part: UpdatePart, val fraction: Float) : FirmwareStep
    data class Ready(val image: FirmwareImage) : FirmwareStep
    data class Installing(val stage: InstallStage, val fraction: Float?) : FirmwareStep
    data object Installed : FirmwareStep
    data class Failed(val problem: FirmwareProblem) : FirmwareStep
}

/** Something that must be put right before installing. */
sealed interface InstallBlock {
    data object NotConnected : InstallBlock
    data object BatteryUnknown : InstallBlock

    /** The battery is at [percent], and has to be above [above]. */
    data class BatteryLow(val above: Int, val percent: Int) : InstallBlock

    /** The strap doesn't offer the service firmware is sent through. */
    data object NoService : InstallBlock
}

/** Why a step failed. The screen has the words. */
sealed interface FirmwareProblem {
    data object NoAccount : FirmwareProblem

    /** The strap hasn't said which firmware it has. */
    data object NoVersion : FirmwareProblem
    data class UnknownPart(val kind: String) : FirmwareProblem

    /** The file picked has [bytes] bytes, which no image has. */
    data class FileSize(val bytes: Int) : FirmwareProblem
    data object FileUnread : FirmwareProblem
    data class Blocked(val by: List<InstallBlock>) : FirmwareProblem

    /** Installing is switched off in this version of the app. */
    data object UpdatesOff : FirmwareProblem
    data class Check(val error: Throwable) : FirmwareProblem
    data class Download(val error: Throwable) : FirmwareProblem
    data class Install(val error: Throwable) : FirmwareProblem
}

/**
 * The Firmware and Zepp account pages: checking for, downloading and installing strap firmware, and the Zepp sign-in
 * the check needs.
 */
// One function per thing the two pages do, plus the step's own rules.
@Suppress("TooManyFunctions")
class FirmwareViewModel(
    private val strap: StrapLink,
    private val firmware: StrapFirmware,
    private val settings: SettingsStore,
    /** Keeps what went wrong for Diagnostics, as the screen only says it in plain words. */
    private val log: (String) -> Unit = {},
) : ViewModel() {
    /** The strap's link, for what the page offers. */
    val connection: StateFlow<ConnectionState> get() = strap.connection

    /** What the strap said about itself, its firmware among it, once connected. */
    val info: StateFlow<StrapInfo?> get() = strap.info

    val account: StateFlow<ZeppAccount?> =
        settings.zeppAccount.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _step = MutableStateFlow<FirmwareStep>(FirmwareStep.Idle)
    val step = _step.asStateFlow()

    fun saveAccount(token: String, userId: String, apiBase: String, china: Boolean) = viewModelScope.launch {
        settings.saveZeppAccount(
            ZeppAccount(token.trim(), userId.trim(), apiBase.trim().ifEmpty { ZeppAccount.DEFAULT_API_BASE }, china),
        )
    }

    /** Keeps the sign-in [signedIn]. [china] is where its strap is from, null without one: what was saved before stays. */
    fun saveSignIn(signedIn: ZeppAccount, china: Boolean?) = viewModelScope.launch {
        settings.saveZeppAccount(signedIn.copy(china = china ?: account.value?.china ?: false))
    }

    fun clearAccount() = viewModelScope.launch { settings.clearZeppAccount() }

    fun reset() { if (!busy) _step.value = FirmwareStep.Idle }

    private val busy get() = _step.value.isBusy()

    private fun FirmwareStep.isBusy() = this is FirmwareStep.Checking || this is FirmwareStep.Downloading || this is FirmwareStep.Installing

    /**
     * Moves to [next] only while the step is still the kind [S] this work started in. Work that outlives its step (a
     * late progress callback, a result after the page was reset) is dropped, so it can't pull the step back.
     */
    private inline fun <reified S : FirmwareStep> settle(next: FirmwareStep) {
        _step.update { if (it is S) next else it }
    }

    // Each return is a reason the check can't start.
    @Suppress("ReturnCount")
    fun check() {
        if (busy) return
        val acc = account.value ?: return fail(FirmwareProblem.NoAccount)
        if (strap.info.value?.firmware == null) return fail(FirmwareProblem.NoVersion)
        _step.value = FirmwareStep.Checking
        viewModelScope.launch {
            settle<FirmwareStep.Checking>(
                catching<FirmwareStep> { FirmwareStep.Checked(firmware.check(acc)) }
                    .getOrElse { FirmwareStep.Failed(FirmwareProblem.Check(failed("firmware check", it))) },
            )
        }
    }

    /** Downloads the first part in install order and stages it. Further parts follow after the strap restarts. */
    fun download(part: UpdatePart) {
        if (busy) return
        if (!part.known) return fail(FirmwareProblem.UnknownPart(part.kind))
        _step.value = FirmwareStep.Downloading(part, 0f)
        viewModelScope.launch {
            settle<FirmwareStep.Downloading>(
                catching<FirmwareStep> {
                    FirmwareStep.Ready(firmware.download(part) { settle<FirmwareStep.Downloading>(FirmwareStep.Downloading(part, it)) })
                }.getOrElse { FirmwareStep.Failed(FirmwareProblem.Download(failed("firmware download", it))) },
            )
        }
    }

    /** Stages the file at [place] the user picked. Only plain firmware images are accepted from files. */
    fun loadFile(place: String) = viewModelScope.launch {
        if (busy) return@launch
        val next = catching<FirmwareStep> { FirmwareStep.Ready(firmware.read(place)) }.getOrElse {
            if (it is NotAnImageException) return@getOrElse FirmwareStep.Failed(FirmwareProblem.FileSize(it.bytes))
            log("firmware: file not read: $it")
            FirmwareStep.Failed(FirmwareProblem.FileUnread)
        }
        // The read takes a while: a check, download or install that began meanwhile keeps the step.
        _step.update { if (it.isBusy()) it else next }
    }

    /** Problems that must be fixed before installing. */
    fun blockers(): List<InstallBlock> = buildList {
        val c = strap.connection.value
        if (c !is ConnectionState.Connected) add(InstallBlock.NotConnected)
        else {
            val battery = c.batteryPercent
            if (battery == null) add(InstallBlock.BatteryUnknown)
            else if (battery <= MIN_BATTERY) add(InstallBlock.BatteryLow(MIN_BATTERY, battery))
        }
        if (strap.info.value?.dfuAvailable == false) add(InstallBlock.NoService)
    }

    // Each return is a reason not to install: one running, updates off, or something blocking it.
    @Suppress("ReturnCount")
    fun install(image: FirmwareImage) {
        if (busy) return
        if (!UPDATES_ENABLED) return fail(FirmwareProblem.UpdatesOff)
        val blocking = blockers()
        if (blocking.isNotEmpty()) return fail(FirmwareProblem.Blocked(blocking))
        _step.value = FirmwareStep.Installing(InstallStage.Starting, null)
        viewModelScope.launch {
            settle<FirmwareStep.Installing>(
                catching<FirmwareStep> {
                    firmware.install(image) { stage, share -> settle<FirmwareStep.Installing>(FirmwareStep.Installing(stage, share)) }
                    FirmwareStep.Installed
                }.getOrElse { FirmwareStep.Failed(FirmwareProblem.Install(failed("firmware install", it))) },
            )
        }
    }

    private fun fail(problem: FirmwareProblem) { _step.value = FirmwareStep.Failed(problem) }

    /** The raw failure goes to Diagnostics, and comes back for the step. */
    private fun failed(what: String, e: Throwable): Throwable {
        log("$what failed: $e")
        return e
    }

    companion object {
        /** Zepp's upgrade page refuses at this level or below (07 §1.1). */
        const val MIN_BATTERY = 30

        /**
         * Off for now (since 2026-11-07). The Strap page shows the version without opening this page, and [install]
         * refuses.
         */
        const val UPDATES_ENABLED = false
    }
}
