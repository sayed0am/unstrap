package org.openstrap.app.ui.root

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openstrap.app.AppContainer
import org.openstrap.app.device.WorkoutLocation
import org.openstrap.app.device.locationAvailable
import org.openstrap.app.export.GpxShare
import org.openstrap.core.phone.RouteRoads
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.StrapLink
import org.openstrap.ui.phone.Phone
import org.openstrap.ui.phone.PhoneLocation
import org.openstrap.ui.phone.PhoneSharing

private const val TAG = "AndroidPhone"

/** What the screens ask of an Android phone. [context] is the activity's, so what it opens comes back to the app. */
internal class AndroidPhone(context: Context, private val container: AppContainer) : Phone {
    override val strap: StrapLink get() = container.strap
    override val settings: SettingsStore get() = container.settings
    override val roads: RouteRoads get() = container.routeSnapper
    override val location: PhoneLocation = AndroidLocation(context)
    override val sharing: PhoneSharing = AndroidSharing(context)

    override fun showLiveHeartRate(key: Any, shown: Boolean) = container.strap.showLiveHeartRate(key, shown)
}

private class AndroidLocation(private val context: Context) : PhoneLocation {
    override fun allowed(): Boolean = WorkoutLocation.granted(context)
    override fun ready(): Boolean = locationAvailable(context)
    override fun openSettings() = context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    override fun listen(onAccuracy: (Float?) -> Unit): () -> Unit {
        val location = WorkoutLocation(context) { onAccuracy(it.accuracy) }
        location.start()
        return location::stop
    }
}

private class AndroidSharing(private val context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : PhoneSharing {
    override suspend fun route(start: Long, gpx: String): Boolean {
        val uri = withContext(io) { GpxShare.forSharing(context, GpxShare.fileName(start), gpx) } ?: return false
        GpxShare.send(context, uri)
        return true
    }

    override suspend fun picture(picture: ImageBitmap) {
        val uri = withContext(io) { StoryFiles.forSharing(context, picture.software()) } ?: return
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = ClipData.newRawUri(null, uri) }
        context.startActivity(Intent.createChooser(send, null))
    }

    override suspend fun savePicture(picture: ImageBitmap, name: String): Boolean =
        withContext(io) { StoryFiles.saveToGallery(context, picture.software(), name) }

    @Composable
    override fun filePicker(onPick: (String) -> Unit): () -> Unit {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onPick(uri.toString())
        }
        return { pick.launch(arrayOf("*/*")) }
    }

    @Composable
    override fun photoPicker(onPick: (String) -> Unit): () -> Unit {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onPick(uri.toString())
        }
        return { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    override suspend fun readPhoto(photo: String): ImageBitmap? = withContext(io) { decodePhoto(context, photo.toUri()) }
}

/** One that can be written out: a picture kept on the graphics chip can't. */
private fun ImageBitmap.software(): Bitmap =
    asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }

/** [uri] from the photo picker as a bitmap no bigger than the saved picture needs, upright; null when it can't be read. */
private fun decodePhoto(context: Context, uri: Uri): ImageBitmap? = runCatching {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        // Enough to cover 1080 by 1920 once cropped, never more.
        val scale = maxOf(1080f / w, 1920f / h)
        if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }.asImageBitmap()
}.onFailure { Log.w(TAG, "reading the photo failed", it) }.getOrNull()

/** Where a card's picture goes: the gallery, or a cached file another app can read for a moment. */
internal object StoryFiles {
    /** The gallery folder, under Pictures. */
    const val FOLDER = "unstrap"

    /** The FileProvider's authority after the package name, as in the manifest. */
    const val AUTHORITY_SUFFIX = ".share"

    /** Writes [bitmap] as a PNG named [name] to Pictures/OpenStrap, and true once it's there. */
    fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + FOLDER)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return false
        // A half written picture is removed, and the failure goes on to the log below.
        var done = false
        try {
            val written = resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
            check(written) { "nothing written" }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            done = true
        } finally {
            if (!done) resolver.delete(uri, null, null)
        }
        true
    }.onFailure { Log.w(TAG, "saving the card failed", it) }.getOrDefault(false)

    /** [bitmap] as a PNG in the cache, behind the app's FileProvider; null when it can't be written. */
    fun forSharing(context: Context, bitmap: Bitmap): Uri? = runCatching {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "workout.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
    }.onFailure { Log.w(TAG, "writing the card to share failed", it) }.getOrNull()
}
