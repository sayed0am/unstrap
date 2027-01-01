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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.CallBuzzLength
import org.openstrap.core.settings.QuietHours
import org.openstrap.core.settings.SettingsStore

/** The Phone alerts page writes through its view model, and quiet hours change from what is stored (audit A2). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneAlertsViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val test = TestScope(main)
    private val store = MemoryStore()
    private val settings = SettingsStore(store)
    private val alerts = FakeAlerts()
    private val vms = mutableListOf<PhoneAlertsViewModel>()

    @BeforeTest fun setUp() = Dispatchers.setMain(main)

    @AfterTest fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun vm() = PhoneAlertsViewModel(settings, alerts).also { vms += it }

    private val stored = QuietHours(on = true, from = 21 * 60 + 30, to = 6 * 60, calls = false)

    @Test fun `a quiet hours tap before the settings load keeps the user's hours`() = test.runTest {
        settings.setQuietHours(stored)
        store.readable.value = false
        val vm = vm()
        // The page still shows the defaults: the store hasn't answered the view model yet.
        val tap = vm.updateQuietHours { it.copy(calls = true) }
        assertEquals(QuietHours(), vm.quiet.value)
        store.readable.value = true
        tap.join()
        assertEquals(stored.copy(calls = true), settings.quietHours.first())
    }

    @Test fun `two quick changes to quiet hours both count`() = test.runTest {
        settings.setQuietHours(stored)
        val vm = vm()
        val first = vm.updateQuietHours { it.copy(from = 23 * 60) }
        val second = vm.updateQuietHours { it.copy(to = 5 * 60) }
        first.join()
        second.join()
        assertEquals(stored.copy(from = 23 * 60, to = 5 * 60), settings.quietHours.first())
    }

    @Test fun `quiet hours leave calls as they were while notifications buzz`() = test.runTest {
        val vm = vm()
        vm.setQuietHours(on = true, notifications = true).join()
        assertEquals(QuietHours(on = true, calls = false), settings.quietHours.first())
        vm.setQuietHours(on = false, notifications = false).join()
        assertEquals(QuietHours(on = false, calls = false), settings.quietHours.first())
        vm.setQuietHours(on = true, notifications = false).join()
        assertEquals(QuietHours(on = true, calls = true), settings.quietHours.first())
    }

    @Test fun `picking a pattern keeps it and plays it and a failed buzz is said until the page closes`() = test.runTest {
        val vm = vm()
        vm.pickPattern(BuzzPattern.entries.last()).join()
        assertEquals(BuzzPattern.entries.last(), settings.notificationPattern.first())
        assertEquals(listOf<Any>(BuzzPattern.entries.last()), alerts.played)
        assertNull(vm.previewError.value)

        alerts.fail = IllegalStateException("The strap didn't answer.")
        vm.pickCallBuzz(CallBuzz.PULSED).join()
        assertEquals(CallBuzz.PULSED, settings.callBuzzStyle.first())
        assertEquals(BuzzFailed("The strap didn't answer."), vm.callPreviewError.value)
        vm.clearPreviewErrors()
        assertNull(vm.callPreviewError.value)
    }

    @Test fun `the call length is 10 s by default and picking one keeps it and plays the chosen buzz for it`() = test.runTest {
        val vm = vm()
        assertEquals(CallBuzzLength(10), settings.callBuzzLength.first())
        vm.pickCallBuzz(CallBuzz.GENTLE).join()
        vm.pickCallLength(CallBuzzLength(3)).join()
        assertEquals(CallBuzzLength(3), settings.callBuzzLength.first())
        assertEquals(listOf<Any>(CallBuzz.GENTLE to CallBuzzLength(10), CallBuzz.GENTLE to CallBuzzLength(3)), alerts.played)
    }

    @Test fun `the switches write the settings`() = test.runTest {
        val vm = vm()
        vm.setBuzzOnCalls(true).join()
        vm.setBuzzOnNotifications(true).join()
        assertEquals(true, settings.buzzOnCalls.first())
        assertEquals(true, settings.buzzOnNotifications.first())
    }
}
