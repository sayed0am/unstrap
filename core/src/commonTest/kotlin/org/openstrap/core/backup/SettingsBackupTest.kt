package org.openstrap.core.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsBackupTest {
    private val settings: Map<String, Any> = mapOf(
        "profile_birth_year" to 1990,
        "profile_sex" to "Female",
        "profile_weight_kg" to 61.4f,
        "profile_height_cm" to 168,
        "profile_imperial" to false,
        "profile_activity_answered_at" to 1_792_195_200L,
        "profile_body_measured_at" to 1_792_000_000L,
        "profile_beta_blocker" to false,
        "goal_steps" to 9_000,
        "goal_sleep_minutes" to 450,
        "goal_active_hours" to 10,
        "today_hidden" to "Stress,Energy",
        "today_pinned" to "",
        "today_shown" to "Weight",
        "first_score_day" to 20_380L,
        "workout_sides" to "1:1,2:0",
        "buzz_pattern" to "ONE_LONG",
    )

    @Test fun settingsComeBackAsTheyWentEachInItsType() {
        val back = SettingsBackup.fromJson(SettingsBackup.toJson(settings))
        assertEquals(settings, back)
        assertTrue(back["profile_activity_answered_at"] is Long)
        assertTrue(back["profile_weight_kg"] is Float)
        assertTrue(back["goal_steps"] is Int)
    }

    @Test fun theStrapsKeyTheZeppSignInAndTheBackupFolderNeverGoIn() {
        val secrets = mapOf(
            "device_address" to "C8:0F:10:AB:CD:EF", "device_auth_key" to "00112233445566778899aabbccddeeff",
            "zepp_app_token" to "token", "zepp_login_token" to "login", "zepp_user_id" to "123",
            "companion_association_id" to 4, "last_sync_hr" to 1L, "strap_last_sync_done" to 1L,
            "backup_folder" to "content://x", "buzz_calls" to true, "strap_sessions" to true,
            "weight_read" to true, "weight_owed_from" to 1L,
        )
        val json = SettingsBackup.toJson(settings + secrets)
        for (key in secrets.keys) assertFalse(key in json, key)
        assertFalse("0011223344" in json)
        assertEquals(settings, SettingsBackup.fromJson(json))
    }

    @Test fun aNewerOrDamagedFileRestoresWhatItCan() {
        val json = """{"version":9,"settings":{"goal_steps":12000,"goal_sleep_minutes":"eight hours","profile_height_cm":170.5,
            "device_auth_key":"00112233445566778899aabbccddeeff","something_new":true,"goal_calories":null,"quiet_hours":[1]}}"""
        assertEquals(mapOf<String, Any>("goal_steps" to 12_000), SettingsBackup.fromJson(json))
        assertEquals(emptyMap<String, Any>(), SettingsBackup.fromJson("{}"))
    }

    @Test fun theGoalsCelebrationsAndEachSportsReadySettingsGoIn() {
        val more = mapOf<String, Any>(
            "goal_calories" to 2_400, "goal_workouts_week" to 4, "celebrate_goal" to false, "weekly_recap" to false,
            "sport_settings_7" to "gps=1", "sport_settings_12" to "gps=0",
        )
        val json = SettingsBackup.toJson(more + mapOf("sport_settings_x" to "bad", "sport_settings_" to "bad"))
        assertEquals(more, SettingsBackup.fromJson(json))
    }

    @Test fun aRestoreWritesOnlyWhatThisPhoneHasNeverSet() {
        val missing = SettingsBackup.missing(settings, present = setOf("goal_steps", "profile_sex", "device_auth_key"))
        assertFalse("goal_steps" in missing)
        assertFalse("profile_sex" in missing)
        assertEquals(settings.size - 2, missing.size)
    }

    @Test fun numbersReadAsTheirOwnKindHoweverTheyAreWritten() {
        // As Android's JSON wrote them before, and as another tool may.
        val json = """{"settings": {"profile_weight_kg": 70, "goal_steps": 9000.0, "first_score_day": 2.038e4, "profile_sex": "a\/b\u00e9"}}"""
        assertEquals(
            mapOf<String, Any>("profile_weight_kg" to 70f, "goal_steps" to 9_000, "first_score_day" to 20_380L, "profile_sex" to "a/b\u00e9"),
            SettingsBackup.fromJson(json),
        )
    }
}
