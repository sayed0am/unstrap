@file:Suppress("MagicNumber") // the ranges and steps of the pickers are the page's own limits

package org.openstrap.app.ui.device

import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.scores.Vo2max
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.rounded
import org.openstrap.ui.presentation.decimalNumber
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import org.openstrap.ui.presentation.PLAIN_LOCALE
import org.openstrap.ui.parts.OnBack
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.datetime.LocalDate
import org.openstrap.app.presentation.BodyUnits
import org.openstrap.core.settings.age
import org.openstrap.app.presentation.WeightCopy
import org.openstrap.app.presentation.activityLevels
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloButtonSize
import org.openstrap.ui.parts.HaloButtonVariant
import org.openstrap.ui.parts.HaloConfirmSheet
import org.openstrap.ui.parts.HaloPageHeader
import org.openstrap.ui.parts.HaloPageList
import org.openstrap.ui.parts.HaloRow
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.parts.PageGroup
import org.openstrap.ui.parts.PageVariant
import org.openstrap.ui.parts.RowLine
import org.openstrap.ui.parts.RowTrail
import org.openstrap.ui.parts.SwitchRow
import org.openstrap.core.db.WeighIn
import org.openstrap.core.settings.UserProfile
import org.openstrap.ui.words.*

/** One line for the settings row: "34 years, male, 72 kg, 178 cm", or a prompt when empty. */
fun UserProfile.summary(strings: Strings = Strings.app): String =
    if (isEmpty) strings.get(Res.string.you_profile_empty)
    else listOfNotNull(
        age()?.let { strings.plural(Res.plurals.you_profile_age, it, it) },
        sex?.let {
            strings.get(
                when (it) {
                    UserProfile.Sex.Female -> Res.string.you_profile_summary_female
                    UserProfile.Sex.Male -> Res.string.you_profile_summary_male
                },
            )
        },
        weightKg?.let { BodyUnits.formatWeight(it, usesImperial) },
        heightCm?.let { BodyUnits.formatHeight(it, usesImperial) },
    ).joinToString(", ")

/**
 * Age, sex, weight and height. Age sets the maximum heart rate (and so every effort calculation);
 * sex picks the training-load curve. Kept on this phone only. A full page over the You list (or beside it, when
 * wide); back leaves without saving, asking first if anything was changed.
 */
@Composable
fun ProfileScreen(
    profile: UserProfile, contentPadding: PaddingValues, onSave: (UserProfile) -> Unit, onBack: () -> Unit, onHeartZones: () -> Unit = {},
    /** The newest weigh-in, shown on the Weight row as seen from [today], which opens the Weight page. */
    weighIn: WeighIn? = null, today: LocalDate? = null, onWeight: () -> Unit = {},
) {
    var age by rememberSaveable { mutableStateOf(profile.age()?.toString().orEmpty()) }
    var sex by rememberSaveable { mutableIntStateOf(when (profile.sex) { UserProfile.Sex.Female -> 0; UserProfile.Sex.Male -> 1; null -> 2 }) }
    var imperial by rememberSaveable { mutableStateOf(profile.usesImperial) }
    // Kept in cm whatever the units, and only a pick changes it: inches are rounded for showing, so reading them back on
    // Save would move a height nobody touched.
    var heightCm by rememberSaveable { mutableStateOf(profile.heightCm) }
    var activity by rememberSaveable { mutableIntStateOf(profile.activityLevel ?: -1) }
    var betaBlocker by rememberSaveable { mutableStateOf(profile.betaBlocker) }
    var pregnant by rememberSaveable { mutableStateOf(profile.pregnant) }
    var sleepNeed by rememberSaveable { mutableStateOf(profile.sleepNeedMinutes?.let { formatNumber(it / 60f) }.orEmpty()) }

    val ageValue = age.trim().toIntOrNull()?.takeIf { it in 10..100 }
    val heightValue = heightCm?.takeIf { it in 100..250 }
    // Hours, so "7.5" is 450 min; only 7-9 h is accepted (Recovery.SLEEP_NEED_MIN..MAX).
    val sleepNeedValue = sleepNeed.trim().replace(',', '.').toFloatOrNull()?.let { rounded(it * 60) }
        ?.takeIf { it in Recovery.SLEEP_NEED_MIN..org.openstrap.core.scores.Recovery.SLEEP_NEED_MAX }
    val valid = (age.isBlank() || ageValue != null) &&
        (heightCm == null || heightValue != null) && (sleepNeed.isBlank() || sleepNeedValue != null)

    // What the fields held when the page opened, so back knows whether there is anything to lose.
    val fields = listOf(age, sex, imperial, heightCm, activity, betaBlocker, pregnant, sleepNeed).joinToString("\u0000")
    val initial = rememberSaveable { fields }
    val dirty = fields != initial
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val back: () -> Unit = { if (dirty) confirmDiscard = true else onBack() }
    OnBack(back = back)
    if (confirmDiscard) {
        HaloConfirmSheet(
            stringResource(Res.string.you_profile_discard_title), stringResource(Res.string.you_profile_discard_text),
            confirm = stringResource(Res.string.you_profile_discard), onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false },
            dismiss = stringResource(Res.string.you_profile_keep_editing),
        )
    }
    val save: () -> Unit = {
        onSave(
            // A copy, so fields this page doesn't edit are kept.
            profile.copy(
                birthYear = ageValue?.let { today().year - it },
                sex = when (sex) { 0 -> UserProfile.Sex.Female; 1 -> UserProfile.Sex.Male; else -> null },
                heightCm = heightValue,
                imperial = imperial,
                sleepNeedMinutes = sleepNeedValue,
                activityLevel = activity.takeIf { it in 0..4 },
                // Saving confirms the answers, so the VO2 max estimate's freshness checks restart.
                activityAnsweredAt = if (activity in 0..4) nowSeconds() else null,
                betaBlocker = betaBlocker,
                pregnant = pregnant,
            ),
        )
    }

    // Each value opens a picker sheet with Cancel and Save (HaloProfile and HaloProfileAgeSheet boards). A sheet's Save
    // only changes the page's draft; the header's Save pill, shown while there are edits, is what keeps them.
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val copy = remember(imperial, today) { today?.let { WeightCopy(imperial, it, phoneZone()) } }
    val notSet = stringResource(Res.string.you_profile_not_set)
    val levels = remember { Vo2max.activityLevels }
    // The row says a word for the level, the picker the whole description.
    val shortLevels = listOf(
        Res.string.you_profile_activity_short_inactive, Res.string.you_profile_activity_short_light,
        Res.string.you_profile_activity_short_low, Res.string.you_profile_activity_short_mid, Res.string.you_profile_activity_short_high,
    ).map { stringResource(it) }

    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item {
            HaloPageHeader(stringResource(Res.string.you_profile_title), back, trailing = if (dirty) ({ HaloButton(
                        stringResource(Res.string.you_action_save), save, Modifier,
                        if (valid) HaloButtonVariant.Primary else HaloButtonVariant.Secondary, HaloButtonSize.Small, enabled = valid,
                    ) }) else null)
        }
        item {
            PageGroup(
                heading = stringResource(Res.string.you_profile_group_about),
                footnote = stringResource(Res.string.you_profile_foot_about),
            ) {
                NavRow(
                    stringResource(Res.string.you_profile_age),
                    ageValue?.let { pluralStringResource(Res.plurals.you_profile_age, it, it) } ?: notSet,
                    onClick = { sheet = "age" }, divider = false,
                )
                NavRow(
                    stringResource(Res.string.you_profile_row_sex),
                    when (sex) {
                        0 -> stringResource(Res.string.you_profile_sex_female)
                        1 -> stringResource(Res.string.you_profile_sex_male)
                        else -> notSet
                    },
                    onClick = { sheet = "sex" },
                )
            }
        }
        item {
            PageGroup(
                heading = stringResource(Res.string.you_profile_group_body), footnote = stringResource(Res.string.you_profile_units_covers),
            ) {
                NavRow(
                    stringResource(Res.string.you_profile_units),
                    stringResource(if (imperial) Res.string.you_profile_units_imperial else Res.string.you_profile_units_metric),
                    onClick = { sheet = "units" }, divider = false,
                )
                // Not part of the page's draft: weight has a log of its own, and Save here can't put back an older one.
                HaloRow(
                    stringResource(Res.string.you_profile_weight),
                    line = if (weighIn == null || copy == null) null else ({ RowLine(copy.logged(weighIn)) }),
                    value = weighIn?.let { copy?.withUnit(it.kg) } ?: notSet,
                    trail = { RowTrail.Chevron() }, onClick = onWeight,
                )
                NavRow(
                    stringResource(Res.string.you_profile_height), heightValue?.let { BodyUnits.formatHeight(it, imperial) } ?: notSet,
                    onClick = { sheet = "height" },
                )
            }
        }
        item {
            PageGroup(
                heading = stringResource(Res.string.you_profile_group_estimates),
                footnote = stringResource(Res.string.you_profile_foot_all),
            ) {
                NavRow(
                    stringResource(Res.string.you_profile_row_activity), shortLevels.getOrNull(activity) ?: notSet,
                    onClick = { sheet = "activity" }, divider = false,
                )
                NavRow(
                    stringResource(Res.string.you_profile_row_sleep_need),
                    sleepNeedValue?.let { org.openstrap.app.presentation.Units.duration(it * 60L) }
                        ?: stringResource(Res.string.you_profile_sleep_default),
                    onClick = { sheet = "sleep" },
                )
                SwitchRow(
                    stringResource(Res.string.you_profile_beta_blockers), stringResource(Res.string.you_profile_beta_note),
                    betaBlocker, { betaBlocker = it },
                )
                SwitchRow(
                    stringResource(Res.string.you_profile_pregnant), stringResource(Res.string.you_profile_pregnant_note),
                    pregnant, { pregnant = it },
                )
                // Your max is set on the Heart rate zones page, with the zones that follow it.
                NavRow(
                    org.openstrap.app.ui.workout.HeartZonesCopy.MAX_ROW,
                    if (profile.maxHeartRate == null && ageValue == null) stringResource(Res.string.you_profile_max_no_age)
                    else org.openstrap.app.ui.workout.HeartZonesCopy.profileLine(profile.maxHeartRate),
                    onClick = onHeartZones, below = true,
                )
            }
        }
    }

    when (sheet) {
        "age" -> StepperSheet(
            stringResource(Res.string.you_profile_age), ageValue ?: DEFAULT_AGE, AGE_RANGE,
            onSave = { age = it.toString(); sheet = null }, onDismiss = { sheet = null },
            clearLabel = if (age.isNotBlank()) stringResource(Res.string.you_profile_clear) else null, onClear = { age = ""; sheet = null },
            note = stringResource(Res.string.you_profile_age_note), unit = stringResource(Res.string.you_profile_age_unit),
        )
        "sex" -> SegmentSheet(
            stringResource(Res.string.you_profile_row_sex),
            listOf(stringResource(Res.string.you_profile_sex_female), stringResource(Res.string.you_profile_sex_male)),
            if (sex in 0..1) sex else -1,
            onSave = { sex = it; sheet = null }, onDismiss = { sheet = null },
            clearLabel = if (sex in 0..1) stringResource(Res.string.you_profile_clear) else null,
            onClear = { sex = 2; sheet = null }, note = stringResource(Res.string.you_profile_sex_sheet_note),
        )
        "units" -> SegmentSheet(
            stringResource(Res.string.you_profile_units),
            listOf(stringResource(Res.string.you_profile_units_metric), stringResource(Res.string.you_profile_units_imperial)),
            if (imperial) 1 else 0,
            onSave = { imperial = it == 1; sheet = null }, onDismiss = { sheet = null },
            note = stringResource(Res.string.you_profile_units_covers),
        )
        // Saving the number the sheet opened with leaves the height as it was, unrounded.
        "height" -> if (imperial) {
            val shown = heightValue?.let { BodyUnits.cmToFeetInches(it).let { (f, i) -> f * 12 + i } }
            StepperSheet(
                stringResource(Res.string.you_profile_height), shown ?: DEFAULT_HEIGHT_IN, 40..98,
                onSave = { total ->
                    if (total != shown) heightCm = BodyUnits.feetInchesToCm(total / 12, total % 12)
                    sheet = null
                },
                onDismiss = { sheet = null }, format = { "${it / 12}′${it % 12}″" },
                clearLabel = if (heightCm != null) stringResource(Res.string.you_profile_clear) else null,
                onClear = { heightCm = null; sheet = null },
            )
        } else StepperSheet(
            stringResource(Res.string.you_profile_height), heightValue ?: DEFAULT_HEIGHT_CM, 100..250,
            onSave = { heightCm = it; sheet = null }, onDismiss = { sheet = null },
            clearLabel = if (heightCm != null) stringResource(Res.string.you_profile_clear) else null,
            onClear = { heightCm = null; sheet = null },
            unit = stringResource(Res.string.you_profile_unit_cm),
        )
        "activity" -> RadioSheet(
            stringResource(Res.string.you_profile_row_activity), levels, activity,
            onSave = { activity = it; sheet = null }, onDismiss = { sheet = null },
            clearLabel = if (activity in 0..4) stringResource(Res.string.you_profile_clear) else null,
            onClear = { activity = -1; sheet = null },
            note = stringResource(Res.string.you_profile_activity_note),
        )
        "sleep" -> StepperSheet(
            stringResource(Res.string.you_profile_row_sleep_need),
            sleepNeedValue?.let { rounded(it / 30f) } ?: DEFAULT_SLEEP_HALF_HOURS, 14..18,
            onSave = { sleepNeed = formatNumber(it / 2f); sheet = null }, onDismiss = { sheet = null },
            clearLabel = if (sleepNeed.isNotBlank()) stringResource(Res.string.you_profile_sleep_use_usual) else null,
            onClear = { sleepNeed = ""; sheet = null },
            note = stringResource(Res.string.you_profile_sleep_note), unit = stringResource(Res.string.you_unit_h),
            format = { formatNumber(it / 2f) },
        )
    }
}

// Where a stepper starts when the field is empty.
private const val DEFAULT_AGE = 30
private val AGE_RANGE = 10..100
private const val DEFAULT_HEIGHT_CM = 170
private const val DEFAULT_HEIGHT_IN = 67
private const val DEFAULT_SLEEP_HALF_HOURS = 16

/** 72.0 -> "72", 158.7 -> "158.7". */
private fun formatNumber(v: Float): String = decimalNumber(v, 1, PLAIN_LOCALE).removeSuffix(".0")
