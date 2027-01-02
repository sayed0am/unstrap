package org.openstrap.ui.phone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import org.openstrap.core.phone.RouteRoads
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.StrapLink

/**
 * What the screens ask of the phone they run on, beyond what their view models give them. The app that shows them
 * provides it as [LocalPhone].
 */
interface Phone {
    val strap: StrapLink
    val settings: SettingsStore
    val roads: RouteRoads
    val location: PhoneLocation
    val sharing: PhoneSharing

    /** Keeps the strap's live heart rate coming while [shown], for the screen that [key] stands for. */
    fun showLiveHeartRate(key: Any, shown: Boolean)
}

/** The phone the screens run on, or null where there's no app around them: a preview or a test. */
val LocalPhone = staticCompositionLocalOf<Phone?> { null }

/** The phone's own location, for a workout outdoors. */
interface PhoneLocation {
    /** The app may use it. */
    fun allowed(): Boolean

    /** It can be used now: allowed, and turned on. */
    fun ready(): Boolean

    /** Opens the phone's own page to turn it on. */
    fun openSettings()

    /** Listens until the returned function is called, telling how many metres off each fix may be. */
    fun listen(onAccuracy: (Float?) -> Unit): () -> Unit
}

/** Files and pictures going to other apps and coming from them. */
interface PhoneSharing {
    /** Offers [gpx], the route of the workout that started at [start], to another app. False when it can't be written. */
    suspend fun route(start: Long, gpx: String): Boolean

    /** Offers [picture] to another app. */
    suspend fun picture(picture: ImageBitmap)

    /** Keeps [picture] with the phone's photos as [name], and true once it's there. */
    suspend fun savePicture(picture: ImageBitmap, name: String): Boolean

    /** Opens the phone's photo picker when called; [onPick] gets the photo's name for [readPhoto]. */
    @Composable
    fun photoPicker(onPick: (String) -> Unit): () -> Unit

    /** Opens the phone's file picker when called; [onPick] gets the file's name for whoever reads it. */
    @Composable
    fun filePicker(onPick: (String) -> Unit): () -> Unit

    /** The picked photo, no bigger than a shared picture needs, or null when it can't be read. */
    suspend fun readPhoto(photo: String): ImageBitmap?
}
