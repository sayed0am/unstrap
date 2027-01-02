package org.openstrap.app.device

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import org.openstrap.app.OpenStrapApp
import org.openstrap.core.catching
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.settings.BedtimeBuzzSettings
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.today.BedtimePlan
import org.openstrap.core.today.BedtimeRule
import org.openstrap.core.today.NextBuzz

/**
 * The bedtime buzz (issue #87): the phone sets an alarm for it and sends the strap one pattern. One a night, and one
 * that's skipped isn't sent later. The strap's own alarms aren't used, as they take one of its ten places and buzz
 * until they're stopped.
 *
 * The alarm is set again whenever what it's worked out from may have moved: the settings, a sync or a sleep edit (the
 * usual bedtime), the clock or the time zone, and each start of the app, as alarms don't outlive a restart.
 */
class BedtimeBuzz(
    private val app: Application,
    private val scope: CoroutineScope,
    private val settings: SettingsStore,
    private val strap: StrapController,
    private val health: HealthRepository,
    private val recording: () -> Boolean,
) {
    private val _plan = MutableStateFlow<BedtimePlan?>(null)
    /** What's planned, null until it is first worked out. */
    val plan: StateFlow<BedtimePlan?> = _plan.asStateFlow()

    private val scheduling = Mutex()

    /** Starts watching. Called once, as the app starts. [clockChanges]: the phone's time, date or zone was changed. */
    fun start(clockChanges: Flow<Unit>) {
        scope.launch {
            merge(settings.bedtimeBuzz.map { }, strap.syncEnded, health.sleepEdits().map { }, clockChanges).conflate()
                .collect { schedule() }
        }
    }

    /** Works the next buzz out from what is stored and sets its alarm, or clears it. */
    suspend fun schedule() = scheduling.withLock {
        catching {
            val now = Clock.System.now()
            val zone = phoneZone()
            val chosen = settings.bedtimeBuzz.first()
            // The one Today counts down to, not the Sleep tab's average of the week.
            val usual = health.usualBedtime(now.toLocalDateTime(zone).date)?.let { it.hour * MINUTES_AN_HOUR + it.minute }
            val bedtime = chosen.time ?: usual
            val next = if (chosen.on && bedtime != null) {
                BedtimeRule.next(now, zone, bedtime, chosen.before, settings.bedtimeHandled.first(), settings.bedtimePlanned.first())
            } else null
            settings.setBedtimePlanned(next?.at)
            _plan.value = BedtimePlan(usual, next)
            setAlarm(next)
        }.onFailure { log("bedtime buzz not set: $it") }
        Unit
    }

    /** The alarm for the buzz of [night], due [at]: sets the next night's, then buzzes or leaves this one. */
    suspend fun due(night: LocalDate, at: Instant) {
        val chosen = settings.bedtimeBuzz.first()
        // Kept first, so a second alarm or a restart half way through can't buzz twice.
        val play = scheduling.withLock {
            (chosen.on && settings.bedtimeHandled.first() != night).also { if (it) settings.setBedtimeHandled(night) }
        }
        // Before the buzz, which can wait on the strap for longer than Android gives the broadcast.
        schedule()
        if (play) catching { buzz(chosen, at) }.onFailure { log("bedtime buzz not played: ${it.message}") }
    }

    private suspend fun buzz(chosen: BedtimeBuzzSettings, at: Instant) {
        // The alarm may be what started the app, with the strap still on its way.
        if (strap.connection.value !is ConnectionState.Connected && BlePermissions.granted(app)) {
            strap.backgroundConnect()
            withTimeoutOrNull(CONNECT_WAIT_MS) { strap.connection.first { it is ConnectionState.Connected } }
        }
        val filter = app.getSystemService(NotificationManager::class.java).currentInterruptionFilter
        val skip = BedtimeRule.skip(
            BedtimeRule.Moment(
                late = Clock.System.now() - at,
                workout = recording(),
                doNotDisturb = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                    filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
                connected = strap.connection.value is ConnectionState.Connected,
                worn = strap.worn.value,
                asleep = strap.asleep.value,
            ),
        )
        log("bedtime buzz: ${skip?.let { "skipped, $it" } ?: "sent"}")
        if (skip == null) strap.buzz(chosen.pattern.millis)
    }

    /**
     * Exact while the app may set exact alarms, else within 10 minutes, the shortest window Android keeps to. Never
     * `USE_EXACT_ALARM`, which is for clocks and calendars.
     */
    private fun setAlarm(next: NextBuzz?) {
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(app, BedtimeBuzzReceiver::class.java).setAction(BedtimeBuzzReceiver.ACTION_DUE)
        if (next != null) {
            intent.putExtra(BedtimeBuzzReceiver.EXTRA_NIGHT, next.night.toEpochDays())
                .putExtra(BedtimeBuzzReceiver.EXTRA_AT, next.at.toEpochMilliseconds())
        }
        val pending = PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) return alarms.cancel(pending)
        val at = next.at.toEpochMilliseconds()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        try {
            if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending)
        } catch (e: SecurityException) {
            // The exact alarm access was taken back between the check and the call.
            Log.i("unstrap", "bedtime buzz: exact alarm refused, setting a window: $e")
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending)
        }
    }

    private fun log(message: String) {
        (strap as? StrapManager)?.log(message)
    }

    private companion object {
        const val WINDOW_MS = 10 * 60_000L
        const val MINUTES_AN_HOUR = 60
        /** How long a buzz waits for the strap to connect, inside a broadcast's few seconds. */
        const val CONNECT_WAIT_MS = 7_000L
    }
}

/**
 * Where the bedtime buzz's alarm lands, and what sets it again after the phone restarts or its clock or time zone
 * changes. Only the system and the app itself can reach it.
 */
class BedtimeBuzzReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as? OpenStrapApp)?.container ?: return
        val work: suspend () -> Unit = when (intent.action) {
            ACTION_DUE -> {
                val night = LocalDate.fromEpochDays(intent.getLongExtra(EXTRA_NIGHT, 0))
                val at = Instant.fromEpochMilliseconds(intent.getLongExtra(EXTRA_AT, 0));
                { container.bedtimeBuzz.due(night, at) }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> container.bedtimeBuzz::schedule
            else -> return
        }
        val done = goAsync()
        launchForBroadcast(container.appScope, "bedtime buzz: ${intent.action}", done::finish, work = work)
    }

    internal companion object {
        const val ACTION_DUE = "org.openstrap.app.device.BEDTIME_BUZZ"
        const val EXTRA_NIGHT = "night"
        const val EXTRA_AT = "at"
    }
}
