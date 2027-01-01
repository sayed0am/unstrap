package org.openstrap.ui.alarms

import androidx.lifecycle.viewModelScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.openstrap.core.phone.PhoneApps
import org.openstrap.core.settings.AppBuzz
import org.openstrap.core.settings.AppBuzzes
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore

/** Apps that buzz without a phone: the list, trying a buzz, and the phone's apps read again (#77). */
@OptIn(ExperimentalCoroutinesApi::class)
class AppBuzzViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val test = TestScope(main)
    private val alerts = FakeAlerts()
    private val phone = Phone()
    private lateinit var vm: AppBuzzViewModel

    @BeforeTest fun setUp() {
        Dispatchers.setMain(main)
        vm = AppBuzzViewModel(SettingsStore(MemoryStore()), alerts, phone)
    }

    @AfterTest fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test fun `an app is added and changed and taken off again`() = test.runTest {
        vm.add("signal").join()
        assertEquals(AppBuzzes(mapOf("signal" to AppBuzz.SAME)), vm.apps.value)
        vm.set("signal", AppBuzz.TRIPLE).join()
        vm.setOnly(true).join()
        assertEquals(AppBuzzes(mapOf("signal" to AppBuzz.TRIPLE), only = true), vm.apps.value)
        vm.remove("signal").join()
        assertEquals(AppBuzzes(), vm.apps.value)
    }

    @Test fun `trying a buzz plays it without keeping it and no buzz plays nothing`() = test.runTest {
        vm.add("signal").join()
        vm.tryOut(AppBuzz.TRIPLE).join()
        vm.tryOut(AppBuzz.NONE).join()
        assertEquals(listOf<Any>(BuzzPattern.THREE_SHORT), alerts.played)
        assertEquals(AppBuzz.SAME, vm.apps.value?.apps?.get("signal"))
    }

    @Test fun `a buzz that fails keeps the strap's reason until the sheet closes`() = test.runTest {
        alerts.fail = IllegalStateException("The strap didn't answer.")
        vm.tryOut(AppBuzz.LONG).join()
        assertEquals(BuzzFailed("The strap didn't answer."), vm.tryError.value)
        vm.clearTryError()
        assertNull(vm.tryError.value)
    }

    @Test fun `a read of the phone's apps that fails keeps the names it had`() {
        assertEquals(mapOf("signal" to "Signal"), vm.names.value)
        phone.apps = null
        vm.readNames()
        assertEquals(mapOf("signal" to "Signal"), vm.names.value)
        phone.apps = mapOf("gmail" to "Gmail")
        vm.readNames()
        assertEquals(mapOf("gmail" to "Gmail"), vm.names.value)
    }

    private class Phone : PhoneApps {
        var apps: Map<String, String>? = mapOf("signal" to "Signal")
        override suspend fun names() = apps ?: error("the phone's apps can't be read")
    }
}
