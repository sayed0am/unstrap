package org.openstrap.core.settings

/**
 * Where a phone keeps secrets that must not be in the settings file: the Keychain on an iPhone. Android has none, and
 * keeps them in the file, which only the app can read. Called on any thread. A secret that can't be read right now, as
 * before an iPhone's first unlock after a restart, is null.
 */
interface SecretSafe {
    fun read(name: String): String?
    fun save(name: String, value: String)
    fun remove(name: String)
}
