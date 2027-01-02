package org.openstrap.core.strap

/** Why a sync the user asked for sent nothing. */
enum class SyncSkip {
    /** The last good sync was under 2 minutes ago. */
    UpToDate,
    /** The last sync started under a minute ago and didn't end well. */
    JustTried,
}
