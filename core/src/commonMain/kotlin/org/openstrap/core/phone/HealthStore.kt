package org.openstrap.core.phone

/** The phone's own health store, such as Health Connect, once the user allowed the app in. Each throws what went wrong. */
interface HealthStore {
    /** Brings back what this app wrote there before, filling gaps only. Gives how many records came back. */
    suspend fun restore(): Int

    /** Writes the last 30 days. Gives how many records it wrote. */
    suspend fun copyNow(): Int

    /** Turns auto sync on and writes the last 30 days at once, as [copyNow]. */
    suspend fun startAutoSync(): Int

    /** Turns auto sync off, saying why, if the store or its permissions went away. */
    suspend fun checkAutoSync()

    /** Starts reading weigh-ins, and reads the last 30 days at once. */
    suspend fun startWeight()
    suspend fun stopWeight()
}
