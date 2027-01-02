package org.openstrap.app.health

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openstrap.core.phone.HealthStore

/** Health Connect, as the phone's health store. */
class HealthConnectStore(
    private val exporter: HealthConnectExporter,
    private val auto: HealthConnectAutoSync,
    private val weight: HealthConnectWeight,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : HealthStore {
    override suspend fun restore(): Int = withContext(io) { exporter.import() }
    override suspend fun copyNow(): Int = auto.copyNow()
    override suspend fun startAutoSync(): Int = auto.turnOn()
    override suspend fun checkAutoSync() { auto.check() }
    override suspend fun startWeight() = weight.turnOn()
    override suspend fun stopWeight() { weight.turnOff() }
}
