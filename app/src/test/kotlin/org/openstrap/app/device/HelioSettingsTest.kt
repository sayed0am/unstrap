package org.openstrap.app.device

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openstrap.app.ble.GattTimeoutException
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.StrapRefusal
import org.openstrap.protocol.services.Alarm
import org.openstrap.protocol.services.AlarmCapabilities
import org.openstrap.protocol.services.Setting
import org.openstrap.protocol.services.SettingsCodec
import org.openstrap.protocol.services.SettingsGroup
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED

/** The Helio Strap's alarms and health settings behind the app's own interfaces: the reasons, and the version each write names. */
class HelioSettingsTest {
    private val pushes = MutableSharedFlow<SettingsGroup>()
    private val writes = mutableListOf<Pair<Int, List<Int>>>()
    private var failure: Exception? = null
    private val health = SettingsGroup(SettingsCodec.GROUP_HEALTH, 3, listOf(high(150)).associateBy { it.key })

    private fun high(bpm: Int) = SettingsCodec.enumSetting(SettingsCodec.KEY_HIGH_HR_ALERT, bpm)

    @Suppress("UNCHECKED_CAST")
    private val strap = Proxy.newProxyInstance(
        StrapController::class.java.classLoader, arrayOf(StrapController::class.java),
        InvocationHandler { _, method, args ->
            val failed = failure
            // Through the continuation, so the proxy doesn't wrap a checked exception.
            if (failed != null) { (args.last() as Continuation<Any?>).resumeWith(Result.failure(failed)); COROUTINE_SUSPENDED } else when (method.name) {
                "getSettingsChanged" -> pushes
                "readAlarms" -> AlarmCapabilities(1, 10, titles = false, smartSupported = false) to listOf(Alarm(0, 6, 30, 0, enabled = true))
                "readHealthSettings" -> health
                "writeHealthSettings" -> { writes += args[0] as Int to (args[1] as List<Setting>).map { it.key }; Unit }
                else -> error("not asked for: ${method.name}")
            }
        },
    ) as StrapController

    private fun reason(ask: suspend () -> Unit) = runBlocking { (runCatching { ask() }.exceptionOrNull() as StrapRefusal).message }

    @Test fun `the strap's own reason and a timeout keep their words`() {
        failure = StrapCommandException("The strap isn't connected")
        assertEquals("The strap isn't connected", reason { HelioAlarms(strap).read() })
        assertEquals("The strap isn't connected", reason { HelioHealthSettings(strap).read() })
        failure = GattTimeoutException("op 0x12 timed out")
        assertEquals("The strap didn't answer. Try again.", reason { HelioAlarms(strap).read() })
    }

    @Test fun `any other failure comes through as it is`() {
        failure = IllegalStateException("broken")
        assertEquals("broken", runBlocking { runCatching { HelioAlarms(strap).read() }.exceptionOrNull() as IllegalStateException }.message)
    }

    @Test fun `a write names the version read, and a newer one the strap sent since`() = runBlocking {
        val settings = HelioHealthSettings(strap)
        assertEquals("Settings haven't loaded yet.", reason { settings.change(HealthChange.HighHeartRate(100)) })
        settings.read()
        settings.change(HealthChange.HighHeartRate(100))
        val seen = mutableListOf<Int?>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.launch { settings.changes.collect { seen += it.highHeartRate?.value } }
        pushes.emit(SettingsGroup(SettingsCodec.GROUP_HEALTH, 9, mapOf(SettingsCodec.KEY_HIGH_HR_ALERT to high(120))))
        // Another group's settings are not health settings.
        pushes.emit(SettingsGroup(SettingsCodec.GROUP_GENERAL, 55, emptyMap()))
        settings.change(HealthChange.HighHeartRate(100))
        scope.cancel()
        assertEquals(listOf<Int?>(120), seen)
        assertEquals(listOf(3, 9), writes.map { it.first })
    }
}
