package org.openstrap.app.data.settings

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import org.openstrap.core.settings.SettingsStore

private val Context.dataStore by preferencesDataStore(name = "settings")

/** The app's settings, in its private storage. */
fun openSettings(context: Context): SettingsStore = SettingsStore(context.dataStore, strapName = "Helio Strap")
