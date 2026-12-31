package org.openstrap.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The settings in a real file, on the JVM and as an iPhone keeps them. :app's tests cover each setting. */
class SettingsStoreTest {
    private val file: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "unstrap-${Random.nextLong().toULong()}.preferences_pb"
    private val strap = PairedDevice("strap-1", "00ff00ff", "Mine")

    private class Safe : SecretSafe {
        val kept = mutableMapOf<String, String>()
        override fun read(name: String) = kept[name]
        override fun save(name: String, value: String) { kept[name] = value }
        override fun remove(name: String) { kept.remove(name) }
    }

    @AfterTest fun delete() = FileSystem.SYSTEM.delete(file, mustExist = false)

    /** Opens the file, as an app start does, and closes it after. */
    private suspend fun <T> open(use: suspend (DataStore<Preferences>) -> T): T {
        val job = Job()
        val store = PreferenceDataStoreFactory.createWithPath(scope = CoroutineScope(Dispatchers.Default + job)) { file }
        return try { use(store) } finally { job.cancelAndJoin() }
    }

    @Test fun settingsAreThereAfterARestart() = runTest {
        val profile = UserProfile(birthYear = 1990, sex = UserProfile.Sex.Female, imperial = true)
        open {
            val settings = SettingsStore(it)
            settings.savePairedDevice(strap)
            settings.saveProfile(profile)
            settings.setHabitAgeSeen(LocalDate(2026, 11, 1))
            settings.setLastSync("gdsp_1", 50)
        }
        open {
            val settings = SettingsStore(it)
            assertEquals(strap, settings.pairedDevice.first())
            assertEquals(profile, settings.profile.first())
            assertEquals(LocalDate(2026, 11, 1), settings.habitAgeSeenAsOf.first())
            assertEquals(50, settings.lastSync("gdsp_1"))
            assertEquals(Goals(), settings.goals.first())
        }
    }

    @Test fun withASafeNoSecretIsInTheFile() = runTest {
        val safe = Safe()
        val account = ZeppAccount("app-token", "user", "https://example.org/", china = false, loginToken = "login-token")
        open {
            val settings = SettingsStore(it, safe = safe)
            settings.savePairedDevice(strap)
            settings.saveZeppAccount(account)
            assertEquals(strap, settings.pairedDevice.first())
            assertEquals(account, settings.zeppAccount.first())
        }
        val bytes = FileSystem.SYSTEM.read(file) { readByteString() }.utf8()
        assertTrue("strap-1" in bytes)
        for (secret in listOf("00ff00ff", "app-token", "login-token")) assertFalse(secret in bytes, "$secret is in the file")
        assertEquals(setOf("00ff00ff", "app-token", "login-token"), safe.kept.values.toSet())
    }

    @Test fun aNewKeyForTheSameStrapIsReadAndForgettingEmptiesTheSafe() = runTest {
        val safe = Safe()
        open {
            val settings = SettingsStore(it, safe = safe)
            settings.savePairedDevice(strap)
            settings.savePairedDevice(strap.copy(authKeyHex = "1234"))
            assertEquals("1234", settings.pairedDevice.first()?.authKeyHex)
            settings.forgetDevice()
            assertNull(settings.pairedDevice.first())
        }
        assertEquals(emptyMap(), safe.kept)
    }
}
