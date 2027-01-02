package org.openstrap.core.backup

import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertTrue
import org.openstrap.core.settings.SettingsKeys

/** Every key there is, which only the JVM can list. */
class SettingsBackedUpTest {
    @Test fun everySettingIsEitherBackedUpOrLeftOutOnPurpose() {
        // Left out: the strap and Zepp sign-in, what needs a permission on this phone, the backup folder, and what the
        // app keeps for itself rather than what the user chose.
        val leftOut = setOf(
            "device_address", "device_auth_key", "device_name",
            "zepp_app_token", "zepp_user_id", "zepp_api_base", "zepp_china", "zepp_login_token", "zepp_app_token_at", "zepp_app_ttl",
            "companion_association_id", "companion_declined", "held_disconnected",
            "strap_battery", "strap_charging", "strap_last_sync_done", "strap_sync_failing_since", "strap_sessions",
            "buzz_calls", "buzz_notifications", "health_connect_auto", "health_connect_synced", "health_connect_auto_stopped",
            "weight_read", "weight_read_at", "weight_read_first", "weight_read_stopped", "weight_owed_from", "weight_owed_to",
            "backup_folder", "backup_folder_name", "backup_last_done", "backup_failed", "backup_failed_at",
            "goal_moment_week", "recap_week", "rewards_started", "history_badges_waiting", "habit_age_seen", "habit_age_seen_day",
            "update_checked_at", "update_notified_tag", "update_installing_tag", "update_seen_tag", "workout_live", "bedtime_handled_night", "bedtime_planned_at",
        )
        val keys = SettingsKeys::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && !it.name.endsWith("_PREFIX") }
            .map { it.get(null) as String }
        for (key in keys) assertTrue(SettingsBackup.carries(key) != (key in leftOut), "$key is neither backed up nor left out")
    }
}
