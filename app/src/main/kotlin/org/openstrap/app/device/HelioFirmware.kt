package org.openstrap.app.device

import android.net.Uri
import androidx.core.net.toUri
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openstrap.app.firmware.FirmwareCloud
import org.openstrap.app.firmware.FirmwareCloudException
import org.openstrap.app.firmware.FirmwarePart
import org.openstrap.app.firmware.StrapIdentity
import org.openstrap.app.firmware.StrapResources
import org.openstrap.app.zepp.ZeppCloud
import org.openstrap.core.catching
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.FirmwareUpdate
import org.openstrap.core.strap.ImageProduct
import org.openstrap.core.strap.ImageWarning
import org.openstrap.core.strap.InstallStage
import org.openstrap.core.strap.NotAnImageException
import org.openstrap.core.strap.StrapFirmware
import org.openstrap.core.strap.UpdatePart
import org.openstrap.protocol.firmware.DfuProgress
import org.openstrap.protocol.firmware.FirmwareType
import org.openstrap.protocol.firmware.HmfwTrailer

/**
 * The Helio Strap's firmware, from Zepp's update service or from a file. [openFile] reads a file the user picked, and a
 * renewed app token is saved in [settings].
 */
class HelioFirmware(
    private val strap: StrapController,
    private val cloud: FirmwareCloud,
    private val settings: SettingsStore,
    private val log: (String) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val openFile: (Uri) -> InputStream?,
) : StrapFirmware {
    override suspend fun check(account: ZeppAccount): FirmwareUpdate? {
        val info = checkNotNull(strap.info.value) { "the strap hasn't said what it is" }
        val identity = StrapIdentity(
            firmwareVersion = checkNotNull(info.firmware) { "the strap hasn't said its firmware" },
            hardwareVersion = info.hardware,
            serial = info.serial,
            deviceSource = if (account.china) StrapIdentity.DEVICE_SOURCE_CHINA else StrapIdentity.DEVICE_SOURCE_GLOBAL,
            resources = StrapResources.from(info.deviceInformation),
        )
        var current = renewed(account, rejected = false)
        val result = try {
            cloud.check(current.apiBase, current.appToken, current.userId, identity)
        } catch (e: FirmwareCloudException) {
            if (!e.rejected || !ZeppCloud.needsAppTokenRefresh(current, System.currentTimeMillis(), rejected = true)) throw e
            current = renewed(current, rejected = true)
            cloud.check(current.apiBase, current.appToken, current.userId, identity)
        }
        return if (result.upToDate) null
        else FirmwareUpdate(result.forced, result.changeLog, result.parts.map { it.plain() }, result.installOrder.map { it.plain() })
    }

    /**
     * [acc] with a fresh app token when Zepp would renew it (A3, codemap 08 §1.4), saved for next time. A renewal
     * the server [rejected] the old token for must succeed; an early one that fails keeps the old token.
     */
    private suspend fun renewed(acc: ZeppAccount, rejected: Boolean): ZeppAccount {
        val fresh = when {
            !ZeppCloud.needsAppTokenRefresh(acc, System.currentTimeMillis(), rejected) -> null
            rejected -> ZeppCloud.refreshAppToken(acc)
            else -> catching { ZeppCloud.refreshAppToken(acc) }
                .onFailure { log("firmware: early token renewal failed, keeping the old one: $it") }
                .getOrNull()
        }
        fresh?.let { settings.saveZeppAccount(it) }
        return fresh ?: acc
    }

    override suspend fun download(part: UpdatePart, onProgress: (Float) -> Unit): FirmwareImage {
        val own = part.own as FirmwarePart
        val type = checkNotNull(own.type) { "unknown part ${part.kind}" }
        val bytes = cloud.download(own) { done, total -> if (total > 0) onProgress(done.toFloat() / total) }
        val trailer = HmfwTrailer.read(bytes)
        return FirmwareImage(bytes, part, trailer?.product(), trailerWarnings(bytes, trailer, type), type)
    }

    override suspend fun read(place: String): FirmwareImage {
        val bytes = withContext(io) {
            val input = openFile(place.toUri()) ?: throw FileNotFoundException("no input stream for $place")
            input.use { it.readBytes() }
        }
        if (bytes.size !in SMALLEST..LARGEST) throw NotAnImageException(bytes.size)
        val trailer = HmfwTrailer.read(bytes)
        val warnings = buildList {
            add(ImageWarning.FromFile)
            if (trailer == null) add(ImageWarning.Unsigned)
            addAll(trailerWarnings(bytes, trailer, FirmwareType.FIRMWARE))
        }
        return FirmwareImage(bytes, null, trailer?.product(), warnings, FirmwareType.FIRMWARE)
    }

    override suspend fun install(image: FirmwareImage, onProgress: (InstallStage, Float?) -> Unit) =
        strap.installFirmware(image.bytes, image.own as Int) { p ->
            when (p) {
                is DfuProgress.Transferring -> onProgress(InstallStage.Sending, p.sent.toFloat() / p.total)
                DfuProgress.Validating -> onProgress(InstallStage.Validating, null)
                DfuProgress.Applying -> onProgress(InstallStage.Applying, null)
                DfuProgress.Done -> onProgress(InstallStage.Restarting, 1f)
            }
        }

    /** Problems that make an image look wrong for this strap (advisory). */
    private fun trailerWarnings(bytes: ByteArray, trailer: HmfwTrailer?, type: Int): List<ImageWarning> = buildList {
        if (trailer == null || type != FirmwareType.FIRMWARE) return@buildList
        if (trailer.pnpId != StrapIdentity.PRODUCT_ID) add(ImageWarning.WrongProduct(trailer.pnpId, StrapIdentity.PRODUCT_ID))
        if (trailer.fwSize > bytes.size) add(ImageWarning.WrongSize(trailer.fwSize))
    }

    private companion object {
        const val SMALLEST = 1024
        const val LARGEST = 16 * 1024 * 1024
    }
}

private fun HmfwTrailer.product() = ImageProduct(pnpId, pnpVersion)

internal fun FirmwarePart.plain() = UpdatePart(prefix, version, length, known = type != null, own = this)
