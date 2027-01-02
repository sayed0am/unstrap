package org.openstrap.core.strap

import org.openstrap.core.settings.ZeppAccount

/** One downloadable part of an update. */
data class UpdatePart(
    /** What it is, as the strap's own update service names it: the firmware itself, a font and so on. */
    val kind: String,
    val version: String,
    /** Its size in bytes. */
    val length: Long,
    /** False for a kind the app doesn't know how to install. */
    val known: Boolean,
    /** What the strap's own code needs to fetch it. */
    val own: Any? = null,
)

/** An update that waits. [parts] are all of it, [toInstall] the ones the app can install, in order. */
data class FirmwareUpdate(val required: Boolean, val changes: String?, val parts: List<UpdatePart>, val toInstall: List<UpdatePart>)

/** Something the user must read before installing an image. */
sealed interface ImageWarning {
    /** It came from a file, not from the strap's maker. */
    data object FromFile : ImageWarning

    /** It doesn't say what it is for. */
    data object Unsigned : ImageWarning

    /** It is for the product [product], and the strap is [expected]. */
    data class WrongProduct(val product: Int, val expected: Int) : ImageWarning

    /** It says it is [says] bytes long, which is more than it has. */
    data class WrongSize(val says: Long) : ImageWarning
}

/** The product an image says it is for. */
data class ImageProduct(val id: Int, val version: Int)

/** A firmware image that has been fetched and checked, waiting for the user to confirm the install. */
class FirmwareImage(
    val bytes: ByteArray,
    /** The part of an update it is, or null when it came from a file. */
    val part: UpdatePart?,
    val product: ImageProduct?,
    /** Empty for an update that matches the strap. */
    val warnings: List<ImageWarning>,
    /** What the strap's own code needs to install it. */
    val own: Any? = null,
)

/** Where an install is. */
enum class InstallStage { Starting, Sending, Validating, Applying, Restarting }

/** A picked file of [bytes] bytes, too small or too big to be an image for this strap. */
class NotAnImageException(val bytes: Int) : Exception("$bytes bytes is no firmware image")

/** A strap's firmware: looking for an update, fetching it and installing it. Each throws what went wrong. */
interface StrapFirmware {
    /** The update that waits for the connected strap, or null when it's up to date. Asked with [account]. */
    suspend fun check(account: ZeppAccount): FirmwareUpdate?

    /** Fetches [part]. [onProgress] gets the share done, 0 to 1. */
    suspend fun download(part: UpdatePart, onProgress: (Float) -> Unit): FirmwareImage

    /** Reads the file at [place], the phone's address for one the user picked. Throws [NotAnImageException] for a wrong size. */
    suspend fun read(place: String): FirmwareImage

    /** Sends [image] to the strap and applies it. [onProgress] gets the stage, and the share done where it's known. */
    suspend fun install(image: FirmwareImage, onProgress: (InstallStage, Float?) -> Unit)
}
