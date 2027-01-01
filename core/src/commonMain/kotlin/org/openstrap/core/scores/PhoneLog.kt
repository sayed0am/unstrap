package org.openstrap.core.scores

/** Writes [message] to the phone's own log: something that was left as it was because it couldn't be worked out. */
internal expect fun logWarning(message: String)
