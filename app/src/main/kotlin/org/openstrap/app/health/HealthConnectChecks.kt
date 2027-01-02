package org.openstrap.app.health

import org.openstrap.core.catching

/** What Health Connect needs before a copy or a restore. */
sealed interface HcState {
    data object Unavailable : HcState

    /** Missing or out of date, and the Play Store has it: the Health Connect page offers to install it. */
    data object Installable : HcState

    data object Granted : HcState

    data class Needs(val permissions: Set<String>) : HcState

    companion object {
        /** What stops an action before its permissions are asked for, or null when Health Connect is there. */
        fun blocked(availability: HcAvailability): HcState? = when (availability) {
            HcAvailability.AVAILABLE -> null
            HcAvailability.INSTALLABLE -> Installable
            HcAvailability.UNAVAILABLE -> Unavailable
        }
    }
}

/** What each Health Connect action needs allowed first, and whether what was asked for was granted. */
class HealthConnectChecks(private val healthConnect: HealthConnectExporter) {
    /**
     * The manual copy and auto sync write with these. Only the needed permissions decide: the optional ones are asked
     * for in the same screen when the needed ones are missing, and never again by themselves.
     */
    suspend fun write(): HcState = HcState.blocked(healthConnect.availability()) ?: when {
        healthConnect.hasPermissions() -> HcState.Granted
        else -> HcState.Needs(healthConnect.requestedPermissions)
    }

    /** Just the optional permissions, for the Health Connect page's offer to ask again. Granted when nothing is left to ask. */
    suspend fun optional(): HcState = HcState.blocked(healthConnect.availability()) ?: when {
        healthConnect.hasOptionalPermissions() -> HcState.Granted
        else -> HcState.Needs(healthConnect.optionalPermissions)
    }

    suspend fun read(): HcState = HcState.blocked(healthConnect.availability()) ?: when {
        healthConnect.hasReadPermissions() -> HcState.Granted
        else -> HcState.Needs(healthConnect.readPermissions)
    }

    /** Just reading weight, for its own switch. */
    suspend fun weight(): HcState = HcState.blocked(healthConnect.availability()) ?: when {
        healthConnect.weightSource.canRead() -> HcState.Granted
        else -> HcState.Needs(setOf(healthConnect.weightReadPermission))
    }

    fun weightGranted(result: Set<String>): Boolean = healthConnect.weightReadPermission in result

    /** The needed ones may have been granted before, outside what the permission screen returns. */
    suspend fun writeGranted(result: Set<String>): Boolean =
        result.containsAll(healthConnect.permissions) || catching { healthConnect.hasPermissions() }.getOrDefault(false)

    fun readGranted(result: Set<String>): Boolean = result.any { it in healthConnect.readPermissions }
}
