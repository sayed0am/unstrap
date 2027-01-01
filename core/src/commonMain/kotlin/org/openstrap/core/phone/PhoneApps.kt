package org.openstrap.core.phone

/** The phone's apps, for choosing how each buzzes (issue #77). */
interface PhoneApps {
    /** The apps' names by package name, without unstrap, which never buzzes for itself. */
    suspend fun names(): Map<String, String>
}
