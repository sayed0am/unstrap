package org.openstrap.iphone

/** When a sync is due, with the Android app's gaps (`SyncPolicy`). In seconds. */
internal object SyncRules {
    /** Opening the app, or a connect with it open. */
    const val OPEN_GAP_S = 15 * 60L

    /** The person asked for it, or the strap did. */
    const val ASKED_GAP_S = 120L

    /** A connect in the background: a strap that was out of reach when it wanted to be synced. */
    const val CATCH_UP_S = 6 * 3_600L

    /** After a background try, so a connection that keeps dropping doesn't start a sync each time. */
    const val CATCH_UP_RETRY_S = 3_600L

    const val WHOLE_SYNC_MS = 30 * 60_000L

    /** More than [gap] since [last], or nothing yet. A time still to come is from before the clock was put back. */
    fun due(now: Long, last: Long?, gap: Long) = last == null || last > now || now - last > gap
}

/**
 * How long to wait before the next connect, by how many in a row went wrong. One that just ended is wanted back at once.
 *
 * The app does the waiting. iOS has an option for it, but an iPhone 17 Pro on iOS 27.2 connected long before it was over.
 */
internal object ReconnectRules {
    private val WAITS_S = listOf(0, 5, 15, 60, 300)

    /** A connection that held this long was a good one. */
    const val GOOD_S = 60L

    fun waitSeconds(failures: Int) = WAITS_S[minOf(failures, WAITS_S.lastIndex)]
}
