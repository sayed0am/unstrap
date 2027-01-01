package org.openstrap.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import org.openstrap.core.scores.DayKey
import kotlin.random.Random
import kotlin.time.Instant

data class PairedDevice(val address: String, val authKeyHex: String, val name: String)

/**
 * The user's own Zepp credentials, used only for firmware update checks. Stored on this phone only.
 * [loginToken] is the long-lived token that buys a new app token (A3, codemap 08 §1.4); null when the sign-in didn't
 * give one or the token was typed in. [appTokenAtMs] is when [appToken] was obtained (Zepp's `lu_app_ttl`) and
 * [appTtlSeconds] its lifetime, when the server said.
 */
data class ZeppAccount(
    val appToken: String,
    val userId: String,
    val apiBase: String,
    val china: Boolean,
    val loginToken: String? = null,
    val appTokenAtMs: Long? = null,
    val appTtlSeconds: Long? = null,
) {
    override fun toString() =
        "ZeppAccount(userId=$userId, apiBase=$apiBase, china=$china, appToken=…, loginToken=${if (loginToken == null) "none" else "…"}, " +
            "appTokenAtMs=$appTokenAtMs, appTtlSeconds=$appTtlSeconds)"

    companion object {
        const val DEFAULT_API_BASE = "https://api-mifit.zepp.com/"
    }
}

/** What the user told us about themselves; every field is optional. Used by on-phone calculations and sent to the strap. */
data class UserProfile(
    val birthYear: Int? = null,
    val sex: Sex? = null,
    val weightKg: Float? = null,
    val heightCm: Int? = null,
    /** Show pounds and feet/inches; null follows the phone's region. Values are always stored metric. */
    val imperial: Boolean? = null,
    /** The user's own sleep need, 420-540 min; null uses the default for their age. */
    val sleepNeedMinutes: Int? = null,
    /** A maximum heart rate from a test; overrides the age estimate. */
    val maxHeartRate: Int? = null,
    /** Usual physical activity, level 1-5 as index 0-4 (Jurca 2005's question), and when it was last answered. */
    val activityLevel: Int? = null,
    val activityAnsweredAt: Long? = null,
    /** When the newest weigh-in was taken (epoch seconds); the VO2max estimate wants it under 90 days old. */
    val bodyMeasuredAt: Long? = null,
    /** Resting heart rate doesn't reflect fitness on beta-blockers or in pregnancy, so VO2max is withheld. */
    val betaBlocker: Boolean = false,
    val pregnant: Boolean = false,
) {
    enum class Sex { Female, Male }

    val usesImperial: Boolean
        get() = imperial ?: (phoneRegion() in IMPERIAL_REGIONS)

    /** What distances, paces and speeds are written in: the same choice as weight and height. */
    val unitSystem: UnitSystem
        get() = if (usesImperial) UnitSystem.Imperial else UnitSystem.Metric

    companion object {
        /** Regions that use pounds and feet day to day. */
        val IMPERIAL_REGIONS = setOf("US", "LR", "MM")
        const val KG_PER_LB = 0.45359237f
        const val CM_PER_INCH = 2.54f
    }

    fun ageIn(year: Int): Int? = birthYear?.let { year - it }
    val isEmpty get() = birthYear == null && sex == null && weightKg == null && heightCm == null
}

/**
 * The strap as last seen, kept for widgets: [battery] and [charging] from the last connection (null battery before
 * one), [lastSyncDone] when a history sync last finished (epoch seconds), null before one.
 */
/**
 * Automatic backup: the [folder] chosen (a tree URI) and its [folderName], or
 * null while off. [lastDone] is when a backup last finished (epoch seconds); [failed] the last run's failure and
 * [failedAt] when, null once a backup succeeds.
 */
data class BackupState(
    val folder: String?,
    val folderName: String?,
    val lastDone: Long?,
    val failed: BackupFailure?,
    val failedAt: Long?,
    val every: BackupEvery = BackupEvery.DAY,
    val keep: BackupKeep = BackupKeep.LAST_7,
) {
    val on get() = folder != null
}

/** How often automatic backup writes. A phone that had backup on before there was a choice stays on [DAY]. */
enum class BackupEvery { SYNC, DAY, WEEK }

/** How many backups automatic backup keeps in its folder; [EVERYTHING] deletes none. */
// The counts are the choices themselves.
@Suppress("MagicNumber")
enum class BackupKeep(val count: Int?) { LAST_7(7), LAST_30(30), LAST_90(90), EVERYTHING(null) }

data class StrapSnapshot(
    val paired: Boolean,
    val battery: Int?,
    val charging: Boolean,
    val lastSyncDone: Long?,
    /** When the syncs began to fail since [lastSyncDone] (epoch seconds), null while they work. */
    val failingSince: Long? = null,
)

/**
 * Auto sync to Health Connect: [on] or off (off by default), when OpenStrap last wrote there ([lastSynced], epoch
 * seconds, auto or by hand), and why auto sync turned itself off ([stopped]), until the user turns it on again.
 */
data class HealthConnectAuto(val on: Boolean = false, val lastSynced: Long? = null, val stopped: Stopped? = null) {
    enum class Stopped { PERMISSIONS, UNAVAILABLE }
}

/**
 * "Use weight from Health Connect": [on] or off (off by default), when it was last read ([lastRead], epoch seconds), and
 * whether it turned itself off because the permission was taken back ([stopped]).
 */
data class WeightRead(val on: Boolean = false, val lastRead: Long? = null, val stopped: Boolean = false)

/** Notification buzz patterns: alternating vibrate and pause milliseconds for the strap's motor. */
enum class BuzzPattern(val millis: List<Int>) {
    ONE_SHORT(listOf(200)),
    TWO_SHORT(listOf(150, 150, 150)),
    THREE_SHORT(listOf(120, 120, 120, 120, 120)),
    ONE_LONG(listOf(600)),
}

/**
 * How the strap buzzes while a call rings: the find-device buzz without a break, a 600 ms motor pulse once a second, or
 * in its place a burst of very short pulses, which feels softer.
 */
enum class CallBuzz { STEADY, PULSED, GENTLE }

/** How long the strap buzzes for a ringing call: [seconds], or until it's answered or ends when null. 10 s by default. */
data class CallBuzzLength(val seconds: Int?) {
    /** As it is kept: the seconds, or [UNTIL]. */
    val stored: String get() = seconds?.toString() ?: UNTIL

    companion object {
        /** The seconds to pick from. */
        val SECONDS = 1..30
        /** A missed call can end without the phone saying so, so no buzz runs longer than this. */
        const val LIMIT_SECONDS = 60
        const val DEFAULT_SECONDS = 10
        val DEFAULT = CallBuzzLength(DEFAULT_SECONDS)
        val UNTIL_ANSWERED = CallBuzzLength(null)

        private const val UNTIL = "UNTIL_ANSWERED"
        /** What the three lengths there were up to 3.1.5 are kept as, on phones and in backups. */
        private val OLD = mapOf("FIVE" to 5, "TEN" to 10, "FIFTEEN" to 15)

        /** The length kept as [stored], [DEFAULT] for none or one that can't be read. */
        fun of(stored: String?): CallBuzzLength = when (stored) {
            UNTIL -> UNTIL_ANSWERED
            else -> (OLD[stored] ?: stored?.toIntOrNull())?.takeIf { it in SECONDS }?.let(::CallBuzzLength) ?: DEFAULT
        }
    }
}

/**
 * Hours the strap stays still for notifications, such as the night: from [from] to [to] in minutes after midnight,
 * running past midnight when [to] comes first. Calls still ring unless [calls] mutes them too.
 */
data class QuietHours(val on: Boolean = false, val from: Int = 22 * 60, val to: Int = 7 * 60, val calls: Boolean = false) {
    /** True when [minute] (after midnight) falls inside the hours. A window whose ends match is empty. */
    fun covers(minute: Int): Boolean = on && when {
        from == to -> false
        from < to -> minute in from until to
        else -> minute >= from || minute < to
    }
}

/**
 * The app's settings, kept in [store]. A strap paired without a name is called [strapName]. With a [safe], the strap's
 * key and the Zepp tokens go there and never into the file.
 */
@Suppress("LargeClass") // every setting there is, each with its key and its write
class SettingsStore(
    private val store: DataStore<Preferences>,
    strapName: String = "Strap",
    private val safe: SecretSafe? = null,
) {
    /** [f] of the settings, only when it changes: every write re-emits the whole store, whatever key it touched. */
    private fun <T> read(f: (Preferences) -> T): Flow<T> = store.data.map(f).distinctUntilChanged()

    /** A secret's value: from the file, or from the [safe] when there is one and the file says it's set. */
    private fun Preferences.secret(key: Preferences.Key<String>): String? =
        this[key]?.let { if (safe == null) it else safe.read(key.name) }

    /** With a [safe] the file only gets a random mark, new each time so whoever reads the setting hears of the change. */
    private fun MutablePreferences.setSecret(key: Preferences.Key<String>, value: String?) {
        if (value == null) safe?.remove(key.name) else safe?.save(key.name, value)
        if (value == null) remove(key) else this[key] = if (safe == null) value else Random.nextLong().toString()
    }

    private val address = stringPreferencesKey(SettingsKeys.DEVICE_ADDRESS)
    private val authKey = stringPreferencesKey(SettingsKeys.DEVICE_AUTH_KEY)
    private val name = stringPreferencesKey(SettingsKeys.DEVICE_NAME)

    val pairedDevice: Flow<PairedDevice?> = read { prefs ->
        val a = prefs[address] ?: return@read null
        val k = prefs.secret(authKey) ?: return@read null
        PairedDevice(a, k, prefs[name] ?: strapName)
    }

    suspend fun savePairedDevice(device: PairedDevice) {
        store.edit {
            it[address] = device.address
            it.setSecret(authKey, device.authKeyHex)
            it[name] = device.name
        }
    }

    private val zeppToken = stringPreferencesKey(SettingsKeys.ZEPP_APP_TOKEN)
    private val zeppUser = stringPreferencesKey(SettingsKeys.ZEPP_USER_ID)
    private val zeppApi = stringPreferencesKey(SettingsKeys.ZEPP_API_BASE)
    private val zeppChina = booleanPreferencesKey(SettingsKeys.ZEPP_CHINA)
    private val zeppLoginToken = stringPreferencesKey(SettingsKeys.ZEPP_LOGIN_TOKEN)
    private val zeppAppTokenAt = longPreferencesKey(SettingsKeys.ZEPP_APP_TOKEN_AT)
    private val zeppAppTtl = longPreferencesKey(SettingsKeys.ZEPP_APP_TTL)

    val zeppAccount: Flow<ZeppAccount?> = read { prefs ->
        val t = prefs.secret(zeppToken) ?: return@read null
        ZeppAccount(
            t, prefs[zeppUser].orEmpty(), prefs[zeppApi] ?: ZeppAccount.DEFAULT_API_BASE, prefs[zeppChina] == true,
            prefs.secret(zeppLoginToken), prefs[zeppAppTokenAt], prefs[zeppAppTtl],
        )
    }

    /** Replaces the whole sign-in, so a typed-in token drops the login token of an earlier sign-in. */
    suspend fun saveZeppAccount(account: ZeppAccount) {
        store.edit {
            it.setSecret(zeppToken, account.appToken)
            it[zeppUser] = account.userId
            it[zeppApi] = account.apiBase
            it[zeppChina] = account.china
            it.setSecret(zeppLoginToken, account.loginToken)
            account.appTokenAtMs?.let { v -> it[zeppAppTokenAt] = v } ?: it.remove(zeppAppTokenAt)
            account.appTtlSeconds?.let { v -> it[zeppAppTtl] = v } ?: it.remove(zeppAppTtl)
        }
    }

    suspend fun clearZeppAccount() {
        store.edit {
            it.setSecret(zeppToken, null); it.remove(zeppUser); it.remove(zeppApi); it.remove(zeppChina)
            it.setSecret(zeppLoginToken, null); it.remove(zeppAppTokenAt); it.remove(zeppAppTtl)
        }
    }


    private val wearReminderKey = booleanPreferencesKey(SettingsKeys.WEAR_REMINDER)

    /**
     * Off-body reminder, as Zepp has for the strap (codemap 07 §4 N5): turns on the strap's wear reminder (GENERAL
     * key 44) on connect and shows a notification while the strap reports it is off-body. On by default.
     */
    val wearReminder: Flow<Boolean> = read { it[wearReminderKey] ?: true }

    suspend fun setWearReminder(enabled: Boolean) {
        store.edit { it[wearReminderKey] = enabled }
    }

    private val strapSessionsKey = booleanPreferencesKey(SettingsKeys.STRAP_SESSIONS)

    /**
     * On by default: a phone workout also runs a session on the strap (0x0019), so the strap keeps its own record of
     * it, whose heart rate and effect the workout then takes (verified on the strap 2026-10-30, codemap 05 §5.11). A
     * debug intent turns it off, to compare the live stream without one.
     */
    val strapSessions: Flow<Boolean> = read { it[strapSessionsKey] ?: true }

    suspend fun setStrapSessions(enabled: Boolean) {
        store.edit { it[strapSessionsKey] = enabled }
    }

    private val askEndOnKey = booleanPreferencesKey(SettingsKeys.ASK_END_ON)
    private val askEndMostKey = intPreferencesKey(SettingsKeys.ASK_END_MOST_MINUTES)
    private val askEndGamesKey = intPreferencesKey(SettingsKeys.ASK_END_GAMES_MINUTES)
    private val askEndMindBodyKey = intPreferencesKey(SettingsKeys.ASK_END_MIND_BODY_MINUTES)

    /**
     * "Ask to end when I stop" (the Workouts settings page): on, and each group's time, out of the box as [AskToEnd]'s
     * defaults. A time is stored as minutes, [AskToEnd.OFF] for Off; nothing stored is the group's default.
     */
    val askToEnd: Flow<AskToEnd> = read { p ->
        AskToEnd(
            on = p[askEndOnKey] ?: true,
            most = AskToEnd.read(p[askEndMostKey], AskToEndGroup.Most.defaultMinutes),
            games = AskToEnd.read(p[askEndGamesKey], AskToEndGroup.Games.defaultMinutes),
            mindBody = AskToEnd.read(p[askEndMindBodyKey], AskToEndGroup.MindBody.defaultMinutes),
        )
    }

    suspend fun setAskToEnd(a: AskToEnd) {
        store.edit {
            it[askEndOnKey] = a.on
            it[askEndMostKey] = a.most ?: AskToEnd.OFF
            it[askEndGamesKey] = a.games ?: AskToEnd.OFF
            it[askEndMindBodyKey] = a.mindBody ?: AskToEnd.OFF
        }
    }

    private val routeRoadsKey = booleanPreferencesKey(SettingsKeys.ROUTE_ROADS)

    /**
     * The route card draws a GPS workout's route along the roads it took, the
     * default, or as GPS recorded it. With GPS chosen no road tiles are fetched for it.
     */
    val routeRoads: Flow<Boolean> = read { it[routeRoadsKey] ?: true }

    suspend fun setRouteRoads(on: Boolean) {
        store.edit { it[routeRoadsKey] = on }
    }

    private val workoutLiveViewKey = intPreferencesKey(SettingsKeys.WORKOUT_LIVE_VIEW)

    /** The live view a GPS workout was left on, Heart (0) or Map (1); the next one opens on it. Heart by default. */
    val workoutLiveView: Flow<Int> = read { it[workoutLiveViewKey] ?: 0 }

    suspend fun setWorkoutLiveView(view: Int) {
        store.edit { it[workoutLiveViewKey] = view }
    }

    private val workoutSidesKey = stringPreferencesKey(SettingsKeys.WORKOUT_SIDES)

    // Workout sides, sport settings and heart zones are here as the text they are kept as. Their types are still in the
    // app, which reads and writes them through these (AppSettings.kt).

    /** The side of Ready's Outdoor or Indoor switch you last chose for each sport, null before any. */
    val workoutSidesText: Flow<String?> = read { it[workoutSidesKey] }

    /** Changes the sides from what is stored, in one write. */
    suspend fun updateWorkoutSidesText(change: (String?) -> String) {
        store.edit { it[workoutSidesKey] = change(it[workoutSidesKey]) }
    }

    /** What Ready was set to the last time each sport started, by the sport's tile. Sports never started aren't in it. */
    val sportSettingsText: Flow<Map<Int, String>> = read { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            val prefix = SettingsKeys.SPORT_SETTINGS_PREFIX
            val sport = key.name.removePrefix(prefix).takeIf { key.name.startsWith(prefix) }?.toIntOrNull()
            if (sport == null || value !is String) null else sport to value
        }.toMap()
    }

    suspend fun setSportSettingsText(tile: Int, text: String) {
        store.edit { it[stringPreferencesKey(SettingsKeys.SPORT_SETTINGS_PREFIX + tile)] = text }
    }

    private val birthYear = intPreferencesKey(SettingsKeys.PROFILE_BIRTH_YEAR)
    private val sex = stringPreferencesKey(SettingsKeys.PROFILE_SEX)
    private val weight = floatPreferencesKey(SettingsKeys.PROFILE_WEIGHT_KG)
    private val height = intPreferencesKey(SettingsKeys.PROFILE_HEIGHT_CM)
    private val imperial = booleanPreferencesKey(SettingsKeys.PROFILE_IMPERIAL)
    private val sleepNeed = intPreferencesKey(SettingsKeys.PROFILE_SLEEP_NEED_MINUTES)
    private val maxHr = intPreferencesKey(SettingsKeys.PROFILE_MAX_HR)
    private val activityLevel = intPreferencesKey(SettingsKeys.PROFILE_ACTIVITY_LEVEL)
    private val activityAt = longPreferencesKey(SettingsKeys.PROFILE_ACTIVITY_ANSWERED_AT)
    private val bodyAt = longPreferencesKey(SettingsKeys.PROFILE_BODY_MEASURED_AT)
    private val betaBlocker = booleanPreferencesKey(SettingsKeys.PROFILE_BETA_BLOCKER)
    private val pregnant = booleanPreferencesKey(SettingsKeys.PROFILE_PREGNANT)

    /** The profile; the distance system follows it as each value is read, before any collector sees it. */
    val profile: Flow<UserProfile> = read { prefs ->
        UserProfile(
            prefs[birthYear],
            prefs[sex]?.let { v -> UserProfile.Sex.entries.firstOrNull { it.name == v } },
            prefs[weight],
            prefs[height],
            prefs[imperial],
            prefs[sleepNeed],
            prefs[maxHr],
            prefs[activityLevel],
            prefs[activityAt],
            prefs[bodyAt],
            prefs[betaBlocker] == true,
            prefs[pregnant] == true,
        ).also { UnitSetting.system = it.unitSystem }
    }

    /** Saves [p] without its weight and that weight's date, which come from the weight log alone ([setWeight]). */
    suspend fun saveProfile(p: UserProfile) {
        store.edit {
            if (p.birthYear != null) it[birthYear] = p.birthYear else it.remove(birthYear)
            if (p.sex != null) it[sex] = p.sex.name else it.remove(sex)
            if (p.heightCm != null) it[height] = p.heightCm else it.remove(height)
            if (p.imperial != null) it[imperial] = p.imperial else it.remove(imperial)
            if (p.sleepNeedMinutes != null) it[sleepNeed] = p.sleepNeedMinutes else it.remove(sleepNeed)
            if (p.maxHeartRate != null) it[maxHr] = p.maxHeartRate else it.remove(maxHr)
            if (p.activityLevel != null) it[activityLevel] = p.activityLevel else it.remove(activityLevel)
            if (p.activityAnsweredAt != null) it[activityAt] = p.activityAnsweredAt else it.remove(activityAt)
            it[betaBlocker] = p.betaBlocker
            it[pregnant] = p.pregnant
        }
    }

    /**
     * Sets only the weight and when it was taken, from the newest weigh-in: called by
     * the weight log and nothing else. Null for both when there is none left.
     */
    suspend fun setWeight(kg: Float?, measuredAt: Long?) {
        store.edit {
            if (kg != null) it[weight] = kg else it.remove(weight)
            if (measuredAt != null) it[bodyAt] = measuredAt else it.remove(bodyAt)
        }
    }

    private val weightOwedFrom = longPreferencesKey(SettingsKeys.WEIGHT_OWED_FROM)
    private val weightOwedTo = longPreferencesKey(SettingsKeys.WEIGHT_OWED_TO)

    /** The days (epoch days) whose calories a change to the weight log still has to work out again, null when none. */
    suspend fun weightOwed(): LongRange? = read { p -> p[weightOwedFrom]?.let { f -> p[weightOwedTo]?.let { t -> f..t } } }.first()

    /** Adds [days] to [weightOwed]. */
    suspend fun oweWeight(days: LongRange) {
        store.edit {
            it[weightOwedFrom] = minOf(days.first, it[weightOwedFrom] ?: days.first)
            it[weightOwedTo] = maxOf(days.last, it[weightOwedTo] ?: days.last)
        }
    }

    /**
     * The days of [owed] before [next] are done; null when all are. Left alone when the log changed meanwhile and
     * more is owed than [owed], so nothing owed since is lost.
     */
    suspend fun weightOwedDone(owed: LongRange, next: Long?) {
        store.edit {
            if (it[weightOwedFrom] != owed.first || it[weightOwedTo] != owed.last) return@edit
            if (next != null && next <= owed.last) it[weightOwedFrom] = next
            else { it.remove(weightOwedFrom); it.remove(weightOwedTo) }
        }
    }

    /** Sets only your max heart rate ([UserProfile.maxHeartRate]), from the Heart rate zones page; null learns it again. */
    suspend fun setMaxHeartRate(bpm: Int?) {
        store.edit { if (bpm != null) it[maxHr] = bpm else it.remove(maxHr) }
    }

    private val heartZonesKey = stringPreferencesKey(SettingsKeys.PROFILE_HR_ZONES)

    /** Your heart rate zones, one set for every sport; null until moved. Not part of [saveProfile]. */
    val heartZonesText: Flow<String?> = read { it[heartZonesKey] }

    /** Null puts the standard zones back. */
    suspend fun setHeartZonesText(text: String?) {
        store.edit { if (text == null) it.remove(heartZonesKey) else it[heartZonesKey] = text }
    }

    private val stepGoal = intPreferencesKey(SettingsKeys.GOAL_STEPS)
    private val sleepGoal = intPreferencesKey(SettingsKeys.GOAL_SLEEP_MINUTES)
    private val activeGoal = intPreferencesKey(SettingsKeys.GOAL_ACTIVE_HOURS)
    private val calorieGoal = intPreferencesKey(SettingsKeys.GOAL_CALORIES)
    private val workoutGoal = intPreferencesKey(SettingsKeys.GOAL_WORKOUTS_WEEK)

    val goals: Flow<Goals> = read { prefs ->
        Goals(
            prefs[stepGoal] ?: Goals.DEFAULT_STEPS,
            prefs[sleepGoal] ?: Goals.DEFAULT_SLEEP_MINUTES,
            prefs[activeGoal] ?: Goals.DEFAULT_ACTIVE_HOURS,
            prefs[calorieGoal] ?: Goals.DEFAULT_CALORIES,
            prefs[workoutGoal] ?: Goals.DEFAULT_WORKOUTS_PER_WEEK,
        )
    }

    suspend fun saveGoals(g: Goals) {
        store.edit {
            it[stepGoal] = g.steps
            it[sleepGoal] = g.sleepMinutes
            it[activeGoal] = g.activeHours
            it[calorieGoal] = g.calories
            it[workoutGoal] = g.workoutsPerWeek
        }
    }

    private val todayHidden = stringPreferencesKey(SettingsKeys.TODAY_HIDDEN)
    private val todayPinned = stringPreferencesKey(SettingsKeys.TODAY_PINNED)
    private val todayShown = stringPreferencesKey(SettingsKeys.TODAY_SHOWN)

    /** Edit Today's choices: the cards hidden and the ones pinned under the hero, by name. Null until first edited. */
    val todayHiddenNames: Flow<List<String>?> = read { prefs -> prefs[todayHidden]?.split(',')?.filter { it.isNotEmpty() } }
    val todayPinnedNames: Flow<List<String>?> = read { prefs -> prefs[todayPinned]?.split(',')?.filter { it.isNotEmpty() } }

    /** The cards that are off until switched on in Edit Today, and were, by name. */
    val todayShownNames: Flow<List<String>?> = read { prefs -> prefs[todayShown]?.split(',')?.filter { it.isNotEmpty() } }

    private val appShortcutsKey = stringPreferencesKey(SettingsKeys.APP_SHORTCUTS)

    /** The app icon's shortcuts in their order, as [AppShortcuts] ids: Run and Strength until the person picks others. */
    val appShortcuts: Flow<List<String>> = read { AppShortcuts.parse(it[appShortcutsKey]) }

    suspend fun setAppShortcuts(ids: List<String>) {
        store.edit { it[appShortcutsKey] = AppShortcuts.format(ids) }
    }

    private val plainNumbersKey = booleanPreferencesKey(SettingsKeys.PLAIN_NUMBERS)

    /** The big numbers as plain digits rather than dots, in the app and the widgets. Off by default. */
    val plainNumbers: Flow<Boolean> = read { it[plainNumbersKey] ?: false }

    suspend fun setPlainNumbers(on: Boolean) {
        store.edit { it[plainNumbersKey] = on }
    }

    private val goalMomentKey = booleanPreferencesKey(SettingsKeys.CELEBRATE_GOAL)
    private val weeklyRecapKey = booleanPreferencesKey(SettingsKeys.WEEKLY_RECAP)
    private val goalMomentWeekKey = longPreferencesKey(SettingsKeys.GOAL_MOMENT_WEEK)
    private val recapWeekKey = longPreferencesKey(SettingsKeys.RECAP_WEEK)
    private val rewardsStartedKey = booleanPreferencesKey(SettingsKeys.REWARDS_STARTED)
    private val historyBadgesKey = booleanPreferencesKey(SettingsKeys.HISTORY_BADGES_WAITING)

    /** Celebrations (workouts spec 3.4): the full screen goal moment, once a week. On by default. */
    val goalMoment: Flow<Boolean> = read { it[goalMomentKey] ?: true }

    suspend fun setGoalMoment(on: Boolean) {
        store.edit { it[goalMomentKey] = on }
    }

    /** Celebrations: the Monday morning recap notification. On by default. */
    val weeklyRecap: Flow<Boolean> = read { it[weeklyRecapKey] ?: true }

    suspend fun setWeeklyRecap(on: Boolean) {
        store.edit { it[weeklyRecapKey] = on }
    }

    /** The week (epoch day of its first day) the goal moment last showed for, so it shows once a week; null before. */
    val goalMomentWeek: Flow<Long?> = read { it[goalMomentWeekKey] }

    suspend fun setGoalMomentWeek(week: Long) {
        store.edit { it[goalMomentWeekKey] = week }
    }

    /** The week (epoch day of its first day) the last recap was about, so each week gets one; null before. */
    val recapWeek: Flow<Long?> = read { it[recapWeekKey] }

    suspend fun setRecapWeek(week: Long) {
        store.edit { it[recapWeekKey] = week }
    }

    /** Rewards were worked out once already: later badges are new, not past history. */
    val rewardsStarted: Flow<Boolean> = read { it[rewardsStartedKey] ?: false }

    /** The badges earned for past history on first launch wait to be shown once, all on one screen. */
    val historyBadgesWaiting: Flow<Boolean> = read { it[historyBadgesKey] ?: false }

    suspend fun startRewards(historyBadges: Boolean) {
        store.edit {
            it[rewardsStartedKey] = true
            it[historyBadgesKey] = historyBadges
        }
    }

    suspend fun historyBadgesShown() {
        store.edit { it[historyBadgesKey] = false }
    }

    private val habitAgeSeen = longPreferencesKey(SettingsKeys.HABIT_AGE_SEEN)
    private val habitAgeSeenDay = longPreferencesKey(SettingsKeys.HABIT_AGE_SEEN_DAY)

    /**
     * The Sunday of the last Habit Age estimate opened, so Today stops offering it, or null before any. Kept as its epoch
     * day, so a change of zone doesn't offer it again. Builds before that kept its local midnight, read as its date here.
     */
    val habitAgeSeenAsOf: Flow<LocalDate?> = read { p ->
        p[habitAgeSeenDay]?.let { LocalDate.fromEpochDays(it) }
            ?: p[habitAgeSeen]?.let { DayKey.fromLegacy(it, TimeZoneContext.System.currentTimeZone()) }
    }

    suspend fun setHabitAgeSeen(sunday: LocalDate) {
        store.edit { it[habitAgeSeenDay] = sunday.toEpochDays() }
    }

    private val firstScore = longPreferencesKey(SettingsKeys.FIRST_SCORE_DAY)

    /**
     * The day (epoch day) of the first real Recovery score, so it's marked on that day only; null before one. Scores
     * from before this was kept are stored as a day long past (`BEFORE_FIRST_SCORE`).
     */
    val firstScoreDay: Flow<Long?> = read { it[firstScore] }

    suspend fun setFirstScoreDay(epochDay: Long) {
        store.edit { it[firstScore] = epochDay }
    }

    suspend fun saveTodayEdits(hidden: List<String>, pinned: List<String>, shown: List<String> = emptyList()) {
        store.edit {
            it[todayHidden] = hidden.joinToString(",")
            it[todayPinned] = pinned.joinToString(",")
            it[todayShown] = shown.joinToString(",")
            // What changed's tile choice, which Edit Today replaced.
            it.remove(stringPreferencesKey("today_tiles"))
        }
    }

    private val companionId = intPreferencesKey(SettingsKeys.COMPANION_ASSOCIATION_ID)
    private val companionNo = booleanPreferencesKey(SettingsKeys.COMPANION_DECLINED)

    /** The strap's companion association id (a fixed one before Android 13), or null. */
    val companionAssociation: Flow<Int?> = read { it[companionId] }

    suspend fun setCompanionAssociation(id: Int) {
        store.edit { it[companionId] = id }
    }

    /** True once the user turned down Android's association prompt; the strap page then offers battery settings instead. */
    val companionDeclined: Flow<Boolean> = read { it[companionNo] == true }

    suspend fun setCompanionDeclined(declined: Boolean) {
        store.edit { it[companionNo] = declined }
    }

    private val heldOff = booleanPreferencesKey(SettingsKeys.HELD_DISCONNECTED)

    /** True after the user tapped Disconnect, until they connect again; background reconnects leave the strap alone. */
    val heldDisconnected: Flow<Boolean> = read { it[heldOff] == true }

    suspend fun setHeldDisconnected(held: Boolean) {
        store.edit { it[heldOff] = held }
    }

    /**
     * Forgets the strap and the Zepp sign-in, removing only the keys about them ([STRAP_KEYS] and the history cursors),
     * so every other setting stays, a key added later included.
     */
    suspend fun forgetDevice() {
        store.edit { prefs ->
            prefs.asMap().keys
                .filter {
                    it.name in STRAP_KEYS || it.name.startsWith(SettingsKeys.HISTORY_CURSOR_PREFIX) || it.name.startsWith(SENT_TO_STRAP)
                }
                .forEach { prefs.remove(it) }
            SECRETS.forEach { safe?.remove(it) }
        }
    }

    private val hcAuto = booleanPreferencesKey(SettingsKeys.HEALTH_CONNECT_AUTO)
    private val hcSynced = longPreferencesKey(SettingsKeys.HEALTH_CONNECT_SYNCED)
    private val hcStopped = stringPreferencesKey(SettingsKeys.HEALTH_CONNECT_AUTO_STOPPED)

    /** Auto sync to Health Connect, kept when the strap is forgotten: it's about the data, not the strap. */
    val healthConnectAuto: Flow<HealthConnectAuto> = read { prefs ->
        HealthConnectAuto(
            prefs[hcAuto] == true,
            prefs[hcSynced],
            prefs[hcStopped]?.let { v -> HealthConnectAuto.Stopped.entries.firstOrNull { it.name == v } },
        )
    }

    /** The user's switch; either way clears why it last stopped. */
    suspend fun setHealthConnectAuto(enabled: Boolean) {
        store.edit {
            it[hcAuto] = enabled
            it.remove(hcStopped)
        }
    }

    /** Auto sync turns itself off, and the You page says [why]. */
    suspend fun stopHealthConnectAuto(why: HealthConnectAuto.Stopped) {
        store.edit {
            it[hcAuto] = false
            it[hcStopped] = why.name
        }
    }

    /** OpenStrap wrote to Health Connect at [epochSeconds]. */
    suspend fun setHealthConnectSynced(epochSeconds: Long) {
        store.edit { it[hcSynced] = epochSeconds }
    }

    private val weightReadOn = booleanPreferencesKey(SettingsKeys.WEIGHT_READ)
    private val weightReadAt = longPreferencesKey(SettingsKeys.WEIGHT_READ_AT)
    private val weightReadFirst = longPreferencesKey(SettingsKeys.WEIGHT_READ_FIRST)
    private val weightReadStopped = booleanPreferencesKey(SettingsKeys.WEIGHT_READ_STOPPED)

    /** Reading weigh-ins from Health Connect. It is this phone's, like its permission, so a backup leaves it out. */
    val weightRead: Flow<WeightRead> = read { WeightRead(it[weightReadOn] == true, it[weightReadAt], it[weightReadStopped] == true) }

    /** The user's switch; either way clears that it last stopped. */
    suspend fun setWeightRead(on: Boolean) {
        store.edit {
            it[weightReadOn] = on
            it.remove(weightReadStopped)
        }
    }

    /** The permission is gone: off, and the Health Connect page says so. */
    suspend fun stopWeightRead() {
        store.edit {
            it[weightReadOn] = false
            it[weightReadStopped] = true
        }
    }

    suspend fun setWeightReadAt(epochSeconds: Long) {
        store.edit {
            it[weightReadAt] = epochSeconds
            if (it[weightReadFirst] == null) it[weightReadFirst] = epochSeconds
        }
    }

    /** When this phone first read weigh-ins, epoch seconds, null before it has. */
    suspend fun weightFirstRead(): Long? = store.data.first()[weightReadFirst]

    private val buzzCalls = booleanPreferencesKey(SettingsKeys.BUZZ_CALLS)
    private val buzzNotifications = booleanPreferencesKey(SettingsKeys.BUZZ_NOTIFICATIONS)

    /** Buzz the strap while a phone call rings. Off by default; it needs the phone-state permission. */
    val buzzOnCalls: Flow<Boolean> = read { it[buzzCalls] == true }

    /** Buzz the strap once for each app notification that would make a sound. Off by default; it needs notification access. */
    val buzzOnNotifications: Flow<Boolean> = read { it[buzzNotifications] == true }

    private val buzzPattern = stringPreferencesKey(SettingsKeys.BUZZ_PATTERN)

    /** How the strap buzzes for a notification; two short buzzes by default. */
    val notificationPattern: Flow<BuzzPattern> = read { prefs ->
        BuzzPattern.entries.firstOrNull { it.name == prefs[buzzPattern] } ?: BuzzPattern.TWO_SHORT
    }

    suspend fun setNotificationPattern(pattern: BuzzPattern) {
        store.edit { it[buzzPattern] = pattern.name }
    }

    private val appBuzzList = stringPreferencesKey(SettingsKeys.APP_BUZZES)
    private val appBuzzOnly = booleanPreferencesKey(SettingsKeys.APP_BUZZ_ONLY)

    private fun appBuzzesOf(prefs: Preferences) = AppBuzzes(AppBuzzes.parse(prefs[appBuzzList]), prefs[appBuzzOnly] == true)

    /** The apps that buzz their own way; none to begin with, so every app follows [notificationPattern]. */
    val appBuzzes: Flow<AppBuzzes> = read(::appBuzzesOf)

    /** Changes the apps from what is stored, in one write, so two quick changes both count. */
    suspend fun updateAppBuzzes(change: (AppBuzzes) -> AppBuzzes) {
        store.edit {
            val now = change(appBuzzesOf(it))
            it[appBuzzList] = now.stored
            it[appBuzzOnly] = now.only
        }
    }

    private val callBuzz = stringPreferencesKey(SettingsKeys.CALL_BUZZ)

    /** How the strap buzzes for a call; steady by default. */
    val callBuzzStyle: Flow<CallBuzz> = read { prefs ->
        CallBuzz.entries.firstOrNull { it.name == prefs[callBuzz] } ?: CallBuzz.STEADY
    }

    suspend fun setCallBuzzStyle(style: CallBuzz) {
        store.edit { it[callBuzz] = style.name }
    }

    private val callBuzzLengthKey = stringPreferencesKey(SettingsKeys.CALL_BUZZ_LENGTH)

    /** How long the strap buzzes for a call; 10 s by default, for those who had calls on before too. */
    val callBuzzLength: Flow<CallBuzzLength> = read { prefs -> CallBuzzLength.of(prefs[callBuzzLengthKey]) }

    suspend fun setCallBuzzLength(length: CallBuzzLength) {
        store.edit { it[callBuzzLengthKey] = length.stored }
    }

    suspend fun setBuzzOnCalls(enabled: Boolean) {
        store.edit { it[buzzCalls] = enabled }
    }

    suspend fun setBuzzOnNotifications(enabled: Boolean) {
        store.edit { it[buzzNotifications] = enabled }
    }

    private val quietOn = booleanPreferencesKey(SettingsKeys.QUIET_HOURS)
    private val quietFrom = intPreferencesKey(SettingsKeys.QUIET_FROM_MINUTES)
    private val quietTo = intPreferencesKey(SettingsKeys.QUIET_TO_MINUTES)
    private val quietCalls = booleanPreferencesKey(SettingsKeys.QUIET_CALLS)

    /** When the strap doesn't buzz for notifications; off by default, 22:00 to 07:00 once turned on. */
    val quietHours: Flow<QuietHours> = read { prefs ->
        val d = QuietHours()
        QuietHours(prefs[quietOn] == true, prefs[quietFrom] ?: d.from, prefs[quietTo] ?: d.to, prefs[quietCalls] == true)
    }

    private val bedtimeOn = booleanPreferencesKey(SettingsKeys.BEDTIME_BUZZ)
    private val bedtimeMinutes = intPreferencesKey(SettingsKeys.BEDTIME_MINUTES)
    private val bedtimeBefore = intPreferencesKey(SettingsKeys.BEDTIME_BEFORE_MINUTES)
    private val bedtimePattern = stringPreferencesKey(SettingsKeys.BEDTIME_PATTERN)
    private val bedtimeNight = longPreferencesKey(SettingsKeys.BEDTIME_HANDLED_NIGHT)
    private val bedtimeDue = longPreferencesKey(SettingsKeys.BEDTIME_PLANNED_AT)

    private fun bedtimeOf(prefs: Preferences): BedtimeBuzzSettings {
        val d = BedtimeBuzzSettings()
        return BedtimeBuzzSettings(
            prefs[bedtimeOn] == true, prefs[bedtimeMinutes]?.takeIf { it in 0 until MINUTES_A_DAY },
            prefs[bedtimeBefore]?.takeIf { it in BedtimeBuzzSettings.BEFORE } ?: d.before,
            BuzzPattern.entries.firstOrNull { it.name == prefs[bedtimePattern] } ?: d.pattern,
        )
    }

    /** The buzz before bed; off by default, 30 minutes before the usual bedtime once turned on. */
    val bedtimeBuzz: Flow<BedtimeBuzzSettings> = read(::bedtimeOf)

    /** Changes the bedtime buzz from what is stored, in one write. */
    suspend fun updateBedtimeBuzz(change: (BedtimeBuzzSettings) -> BedtimeBuzzSettings) {
        store.edit {
            val now = change(bedtimeOf(it))
            it[bedtimeOn] = now.on
            // The usual bedtime is kept as a choice too, or restoring a backup would put an older fixed time back.
            it[bedtimeMinutes] = now.time?.mod(MINUTES_A_DAY) ?: USUAL_BEDTIME
            it[bedtimeBefore] = now.before
            it[bedtimePattern] = now.pattern.name
        }
    }

    /** The night, by the day its evening is on, whose bedtime buzz was sent or skipped last. */
    val bedtimeHandled: Flow<LocalDate?> = read { prefs -> prefs[bedtimeNight]?.let { LocalDate.fromEpochDays(it) } }

    suspend fun setBedtimeHandled(night: LocalDate) {
        store.edit { it[bedtimeNight] = night.toEpochDays() }
    }

    /** When the bedtime buzz whose alarm is set comes, null for none. */
    val bedtimePlanned: Flow<Instant?> = read { prefs -> prefs[bedtimeDue]?.let(Instant::fromEpochMilliseconds) }

    suspend fun setBedtimePlanned(at: Instant?) {
        store.edit { if (at == null) it.remove(bedtimeDue) else it[bedtimeDue] = at.toEpochMilliseconds() }
    }

    suspend fun setQuietHours(q: QuietHours) {
        store.edit {
            it[quietOn] = q.on
            it[quietFrom] = q.from.mod(24 * 60)
            it[quietTo] = q.to.mod(24 * 60)
            it[quietCalls] = q.calls
        }
    }

    private val strapBattery = intPreferencesKey(SettingsKeys.STRAP_BATTERY)
    private val strapCharging = booleanPreferencesKey(SettingsKeys.STRAP_CHARGING)
    private val syncDone = longPreferencesKey(SettingsKeys.STRAP_LAST_SYNC_DONE)
    private val syncFailingSince = longPreferencesKey(SettingsKeys.STRAP_SYNC_FAILING_SINCE)

    /**
     * What a widget's strap status line reads with the strap away (widgets spec 5): pairing, the battery and charging
     * as last connected, and when a sync last finished.
     */
    val strapSnapshot: Flow<StrapSnapshot> = read { prefs ->
        StrapSnapshot(
            prefs[address] != null && prefs[authKey] != null, prefs[strapBattery], prefs[strapCharging] == true, prefs[syncDone],
            prefs[syncFailingSince],
        )
    }

    /** The connected strap's battery and charging, written when either changes. */
    suspend fun setStrapBattery(percent: Int, charging: Boolean) {
        store.edit {
            it[strapBattery] = percent
            it[strapCharging] = charging
        }
    }

    /**
     * When a full history sync last finished (epoch seconds). The failure [setSyncFailing] kept ends with it. Per type
     * cursors are [lastSync].
     */
    suspend fun setLastSyncDone(epochSeconds: Long) {
        store.edit {
            it[syncDone] = epochSeconds
            it.remove(syncFailingSince)
        }
    }

    /** A sync failed at [epochSeconds]: kept as the start of the failing run unless one is already kept. */
    suspend fun setSyncFailing(epochSeconds: Long) {
        store.edit { if (it[syncFailingSince] == null) it[syncFailingSince] = epochSeconds }
    }

    private val workoutLive = stringPreferencesKey(SettingsKeys.WORKOUT_LIVE)

    /** What the workout recording since [start] kept of its live-only figures, null when none or another workout's. */
    suspend fun workoutLive(start: Long): WorkoutLive? =
        WorkoutLive.decode(store.data.first()[workoutLive])?.takeIf { it.start == start }

    /** Kept for the one workout recording now: a process death brings them back ([workoutLive]). */
    suspend fun setWorkoutLive(live: WorkoutLive) {
        store.edit { it[workoutLive] = live.encode() }
    }

    /** What the strap last took for [what] (a profile checksum, a goal), so a connect alone doesn't send it again. */
    suspend fun sentToStrap(what: String): Long? = store.data.first()[longPreferencesKey(SENT_TO_STRAP + what)]

    suspend fun setSentToStrap(what: String, value: Long) {
        store.edit { it[longPreferencesKey(SENT_TO_STRAP + what)] = value }
    }

    /** Last synced timestamp (epoch seconds) for a history data type. */
    suspend fun lastSync(type: String): Long? =
        store.data.first()[longPreferencesKey(SettingsKeys.LAST_SYNC_PREFIX + type)]

    suspend fun setLastSync(type: String, epochSeconds: Long) {
        store.edit { it[longPreferencesKey(SettingsKeys.LAST_SYNC_PREFIX + type)] = epochSeconds }
    }

    /** [setLastSync], only while the value is still [expected]: false when something wrote another one meanwhile. */
    suspend fun setLastSyncIf(type: String, expected: Long?, value: Long): Boolean {
        val key = longPreferencesKey(SettingsKeys.LAST_SYNC_PREFIX + type)
        var set = false
        store.edit { if (it[key] == expected) { it[key] = value; set = true } }
        return set
    }

    private val backupFolder = stringPreferencesKey(SettingsKeys.BACKUP_FOLDER)
    private val backupFolderName = stringPreferencesKey(SettingsKeys.BACKUP_FOLDER_NAME)
    private val backupDone = longPreferencesKey(SettingsKeys.BACKUP_LAST_DONE)
    private val backupFailed = stringPreferencesKey(SettingsKeys.BACKUP_FAILED)
    private val backupFailedAt = longPreferencesKey(SettingsKeys.BACKUP_FAILED_AT)
    private val backupEvery = stringPreferencesKey(SettingsKeys.BACKUP_EVERY)
    private val backupKeep = stringPreferencesKey(SettingsKeys.BACKUP_KEEP)

    val backup: Flow<BackupState> = read { prefs ->
        BackupState(
            prefs[backupFolder], prefs[backupFolderName], prefs[backupDone],
            prefs[backupFailed]?.let { v -> BackupFailure.entries.firstOrNull { it.name == v } },
            prefs[backupFailedAt],
            BackupEvery.entries.firstOrNull { it.name == prefs[backupEvery] } ?: BackupEvery.DAY,
            // A choice this version doesn't know (from a newer one) must not delete anything.
            prefs[backupKeep]?.let { v -> BackupKeep.entries.firstOrNull { it.name == v } ?: BackupKeep.EVERYTHING }
                ?: BackupKeep.LAST_7,
        )
    }

    suspend fun setBackupEvery(every: BackupEvery) {
        store.edit { it[backupEvery] = every.name }
    }

    suspend fun setBackupKeep(keep: BackupKeep) {
        store.edit { it[backupKeep] = keep.name }
    }

    /** Turns automatic backup on, or moves it to another folder; the last run's result goes with the old folder. */
    suspend fun setBackupFolder(uri: String, name: String?) {
        store.edit {
            it[backupFolder] = uri
            if (name != null) it[backupFolderName] = name else it.remove(backupFolderName)
            it.remove(backupDone); it.remove(backupFailed); it.remove(backupFailedAt)
        }
    }

    suspend fun clearBackup() {
        store.edit {
            it.remove(backupFolder); it.remove(backupFolderName); it.remove(backupDone); it.remove(backupFailed); it.remove(backupFailedAt)
        }
    }

    suspend fun setBackupDone(epochSeconds: Long) {
        store.edit {
            it[backupDone] = epochSeconds
            it.remove(backupFailed); it.remove(backupFailedAt)
        }
    }

    suspend fun setBackupFailed(failure: BackupFailure, epochSeconds: Long) {
        store.edit {
            it[backupFailed] = failure.name
            it[backupFailedAt] = epochSeconds
        }
    }

    private val updateAutoKey = booleanPreferencesKey(SettingsKeys.UPDATE_AUTO)
    private val updateCheckedKey = longPreferencesKey(SettingsKeys.UPDATE_CHECKED_AT)
    private val updateNotifiedKey = stringPreferencesKey(SettingsKeys.UPDATE_NOTIFIED_TAG)
    private val updateInstallingKey = stringPreferencesKey(SettingsKeys.UPDATE_INSTALLING_TAG)
    private val updateSeenKey = stringPreferencesKey(SettingsKeys.UPDATE_SEEN_TAG)

    /** The daily check for a new OpenStrap release on GitHub. On unless turned off. */
    val updateAuto: Flow<Boolean> = read { it[updateAutoKey] ?: true }

    suspend fun setUpdateAuto(on: Boolean) {
        store.edit { it[updateAutoKey] = on }
    }

    /** When the release list was last read from GitHub, epoch seconds. */
    val updateChecked: Flow<Long?> = read { it[updateCheckedKey] }

    suspend fun setUpdateChecked(epochSeconds: Long) {
        store.edit { it[updateCheckedKey] = epochSeconds }
    }

    /** The tag of the last release the daily check notified about, so each one is said once. */
    suspend fun updateNotified(): String? = store.data.first()[updateNotifiedKey]

    suspend fun setUpdateNotified(tag: String) {
        store.edit { it[updateNotifiedKey] = tag }
    }

    /** The tag of the newest release the Updates page has shown, so its dot on the avatar goes once it's been seen. */
    val updateSeen: Flow<String?> = read { it[updateSeenKey] }

    suspend fun setUpdateSeen(tag: String) {
        store.edit { it[updateSeenKey] = tag }
    }

    /** The tag of the release handed to Android to install, until the new version starts; null when none. */
    suspend fun updateInstalling(): String? = store.data.first()[updateInstallingKey]

    suspend fun setUpdateInstalling(tag: String?) {
        store.edit { if (tag == null) it.remove(updateInstallingKey) else it[updateInstallingKey] = tag }
    }

    /**
     * The settings a backup [carries], by key name, as stored. The backup passes its own rule in, so the store names
     * nothing in export.
     */
    suspend fun backupValues(carries: (String) -> Boolean): Map<String, Any> =
        store.data.first().asMap().mapKeys { it.key.name }.filterKeys(carries)

    /**
     * Restores [values] from a backup, only those this phone has never set, so restoring twice or onto a phone already
     * set up changes nothing the user chose here: [missing] picks them from [values] and the keys already set, the
     * backup's own rule passed in. Returns how many were written.
     */
    suspend fun restoreValues(values: Map<String, Any>, missing: (Map<String, Any>, Set<String>) -> Map<String, Any>): Int {
        var written = 0
        store.edit { prefs ->
            val present = prefs.asMap().keys.mapTo(HashSet()) { it.name }
            for ((name, v) in missing(values, present)) {
                when (v) {
                    is Int -> prefs[intPreferencesKey(name)] = v
                    is Long -> prefs[longPreferencesKey(name)] = v
                    is Float -> prefs[floatPreferencesKey(name)] = v
                    is Boolean -> prefs[booleanPreferencesKey(name)] = v
                    is String -> prefs[stringPreferencesKey(name)] = v
                    else -> continue
                }
                written++
            }
        }
        return written
    }

    companion object {
        private const val MINUTES_A_DAY = 24 * 60

        /** The bedtime stored for the usual one: no time of day, so any version reads it as none chosen. */
        private const val USUAL_BEDTIME = -1

        /** Prefix of [sentToStrap]'s keys, removed with the strap: a new strap hasn't taken anything yet. */
        private const val SENT_TO_STRAP = "sent_to_strap_"

        /**
         * What [forgetDevice] removes: the paired strap (address, auth key, name), its companion association and the
         * answer to Android's association prompt, the Disconnect hold, the battery and sync time widgets show, and the
         * Zepp sign-in, which belongs to that strap's account. The next strap starts clean. The history cursors go too.
         */
        val STRAP_KEYS: Set<String> = with(SettingsKeys) {
            setOf(
                DEVICE_ADDRESS, DEVICE_AUTH_KEY, DEVICE_NAME,
                COMPANION_ASSOCIATION_ID, COMPANION_DECLINED, HELD_DISCONNECTED,
                STRAP_BATTERY, STRAP_CHARGING, STRAP_LAST_SYNC_DONE, STRAP_SYNC_FAILING_SINCE,
                ZEPP_APP_TOKEN, ZEPP_USER_ID, ZEPP_API_BASE, ZEPP_CHINA, ZEPP_LOGIN_TOKEN, ZEPP_APP_TOKEN_AT, ZEPP_APP_TTL,
            )
        }

        /** What goes to the [SecretSafe] when there is one. */
        private val SECRETS = setOf(SettingsKeys.DEVICE_AUTH_KEY, SettingsKeys.ZEPP_APP_TOKEN, SettingsKeys.ZEPP_LOGIN_TOKEN)
    }
}

/**
 * The DataStore name of every setting [SettingsStore] keeps, shared with the backup's settings file so a
 * backup names the same keys. A key added here is kept when the strap is forgotten unless [SettingsStore.forgetDevice]
 * names it.
 */
object SettingsKeys {
    const val DEVICE_ADDRESS = "device_address"
    const val DEVICE_AUTH_KEY = "device_auth_key"
    const val DEVICE_NAME = "device_name"
    const val ZEPP_APP_TOKEN = "zepp_app_token"
    const val ZEPP_USER_ID = "zepp_user_id"
    const val ZEPP_API_BASE = "zepp_api_base"
    const val ZEPP_CHINA = "zepp_china"
    const val ZEPP_LOGIN_TOKEN = "zepp_login_token"
    const val ZEPP_APP_TOKEN_AT = "zepp_app_token_at"
    const val ZEPP_APP_TTL = "zepp_app_ttl"
    /** Workout auto-start's old switch: no longer read, the key stays for backups made before. */
    const val AUTO_START_WORKOUTS = "auto_start_workouts"
    const val WEAR_REMINDER = "wear_reminder"
    const val STRAP_SESSIONS = "strap_sessions"
    const val ROUTE_ROADS = "route_roads"
    const val WORKOUT_LIVE_VIEW = "workout_live_view"
    const val WORKOUT_SIDES = "workout_sides"
    const val ASK_END_ON = "ask_end_on"
    const val ASK_END_MOST_MINUTES = "ask_end_most_minutes"
    const val ASK_END_GAMES_MINUTES = "ask_end_games_minutes"
    const val ASK_END_MIND_BODY_MINUTES = "ask_end_mind_body_minutes"
    const val PROFILE_BIRTH_YEAR = "profile_birth_year"
    const val PROFILE_SEX = "profile_sex"
    const val PROFILE_WEIGHT_KG = "profile_weight_kg"
    const val PROFILE_HEIGHT_CM = "profile_height_cm"
    const val PROFILE_IMPERIAL = "profile_imperial"
    const val PROFILE_SLEEP_NEED_MINUTES = "profile_sleep_need_minutes"
    const val PROFILE_MAX_HR = "profile_max_hr"
    const val PROFILE_ACTIVITY_LEVEL = "profile_activity_level"
    const val PROFILE_ACTIVITY_ANSWERED_AT = "profile_activity_answered_at"
    const val PROFILE_BODY_MEASURED_AT = "profile_body_measured_at"
    const val WEIGHT_OWED_FROM = "weight_owed_from"
    const val WEIGHT_OWED_TO = "weight_owed_to"
    const val PROFILE_BETA_BLOCKER = "profile_beta_blocker"
    const val PROFILE_PREGNANT = "profile_pregnant"
    const val PROFILE_HR_ZONES = "profile_hr_zones"
    const val GOAL_STEPS = "goal_steps"
    const val GOAL_SLEEP_MINUTES = "goal_sleep_minutes"
    const val GOAL_ACTIVE_HOURS = "goal_active_hours"
    const val GOAL_CALORIES = "goal_calories"
    const val GOAL_WORKOUTS_WEEK = "goal_workouts_week"
    const val TODAY_HIDDEN = "today_hidden"
    const val TODAY_PINNED = "today_pinned"
    const val TODAY_SHOWN = "today_shown"
    const val PLAIN_NUMBERS = "plain_numbers"
    const val APP_SHORTCUTS = "app_shortcuts"
    const val CELEBRATE_GOAL = "celebrate_goal"
    const val WEEKLY_RECAP = "weekly_recap"
    const val GOAL_MOMENT_WEEK = "goal_moment_week"
    const val RECAP_WEEK = "recap_week"
    const val REWARDS_STARTED = "rewards_started"
    const val HISTORY_BADGES_WAITING = "history_badges_waiting"
    /** The local midnight of the Habit Age Sunday last opened, before it was kept as [HABIT_AGE_SEEN_DAY]. Read only. */
    const val HABIT_AGE_SEEN = "habit_age_seen"
    const val HABIT_AGE_SEEN_DAY = "habit_age_seen_day"
    const val FIRST_SCORE_DAY = "first_score_day"
    const val COMPANION_ASSOCIATION_ID = "companion_association_id"
    const val COMPANION_DECLINED = "companion_declined"
    const val HELD_DISCONNECTED = "held_disconnected"
    const val HEALTH_CONNECT_AUTO = "health_connect_auto"
    const val HEALTH_CONNECT_SYNCED = "health_connect_synced"
    const val HEALTH_CONNECT_AUTO_STOPPED = "health_connect_auto_stopped"
    const val WEIGHT_READ = "weight_read"
    const val WEIGHT_READ_AT = "weight_read_at"
    const val WEIGHT_READ_FIRST = "weight_read_first"
    const val WEIGHT_READ_STOPPED = "weight_read_stopped"
    const val BUZZ_CALLS = "buzz_calls"
    const val BUZZ_NOTIFICATIONS = "buzz_notifications"
    const val BUZZ_PATTERN = "buzz_pattern"
    const val APP_BUZZES = "app_buzzes"
    const val APP_BUZZ_ONLY = "app_buzz_only"
    const val CALL_BUZZ = "call_buzz"
    const val CALL_BUZZ_LENGTH = "call_buzz_length"
    const val QUIET_HOURS = "quiet_hours"
    const val QUIET_FROM_MINUTES = "quiet_from_minutes"
    const val QUIET_TO_MINUTES = "quiet_to_minutes"
    const val QUIET_CALLS = "quiet_calls"
    const val BEDTIME_BUZZ = "bedtime_buzz"
    const val BEDTIME_MINUTES = "bedtime_minutes"
    const val BEDTIME_BEFORE_MINUTES = "bedtime_before_minutes"
    const val BEDTIME_PATTERN = "bedtime_pattern"
    /** This phone's own record, so it isn't backed up. */
    const val BEDTIME_HANDLED_NIGHT = "bedtime_handled_night"
    const val BEDTIME_PLANNED_AT = "bedtime_planned_at"
    const val STRAP_BATTERY = "strap_battery"
    const val STRAP_CHARGING = "strap_charging"
    const val STRAP_LAST_SYNC_DONE = "strap_last_sync_done"
    const val STRAP_SYNC_FAILING_SINCE = "strap_sync_failing_since"
    const val WORKOUT_LIVE = "workout_live"
    const val BACKUP_FOLDER = "backup_folder"
    const val BACKUP_FOLDER_NAME = "backup_folder_name"
    const val BACKUP_LAST_DONE = "backup_last_done"
    const val BACKUP_FAILED = "backup_failed"
    const val BACKUP_FAILED_AT = "backup_failed_at"
    const val BACKUP_EVERY = "backup_every"
    const val BACKUP_KEEP = "backup_keep"
    const val UPDATE_AUTO = "update_auto"
    const val UPDATE_CHECKED_AT = "update_checked_at"
    const val UPDATE_NOTIFIED_TAG = "update_notified_tag"
    const val UPDATE_INSTALLING_TAG = "update_installing_tag"
    const val UPDATE_SEEN_TAG = "update_seen_tag"

    /** Before a type, the keys of [SettingsStore.lastSync]. */
    const val LAST_SYNC_PREFIX = "last_sync_"

    /** Before a GDSP type's code, the strap's history cursors. */
    const val HISTORY_CURSOR_PREFIX = LAST_SYNC_PREFIX + "gdsp_"

    /** The key each sport's settings is stored under, before the sport's id. */
    const val SPORT_SETTINGS_PREFIX = "sport_settings_"
}

/**
 * A recording workout's figures that live only in memory and aren't in its rows: the seconds added to the rest under
 * way, and the live kcal, which never goes down. Without them a restart would cut the rest short and drop the kcal.
 */
data class WorkoutLive(val start: Long, val restExtra: Long, val kcalActive: Float?, val kcalTotal: Float?) {
    fun encode(): String = listOf(start, restExtra, kcalActive ?: "", kcalTotal ?: "").joinToString(",")

    companion object {
        private const val FIELDS = 4

        fun decode(text: String?): WorkoutLive? {
            val p = text?.split(",")?.takeIf { it.size == FIELDS } ?: return null
            return p[0].toLongOrNull()?.let { WorkoutLive(it, p[1].toLongOrNull() ?: 0, p[2].toFloatOrNull(), p.last().toFloatOrNull()) }
        }
    }
}
