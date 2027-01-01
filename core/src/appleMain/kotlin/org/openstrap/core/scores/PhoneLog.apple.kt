package org.openstrap.core.scores

import platform.Foundation.NSLog

/** As %s: a Kotlin text reaches this C function as plain characters, which %@ would read as an object and crash on. */
internal actual fun logWarning(message: String) = NSLog("%s", "unstrap: $message")
