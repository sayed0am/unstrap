package org.openstrap.core.scores

actual fun logWarning(message: String) = System.err.println("unstrap: $message")
