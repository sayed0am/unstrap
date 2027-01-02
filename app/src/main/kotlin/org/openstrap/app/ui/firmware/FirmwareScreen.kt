package org.openstrap.app.ui.firmware

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.openstrap.app.presentation.Units
import org.openstrap.app.ui.glow.ActionRow
import org.openstrap.app.ui.glow.BannerKind
import org.openstrap.app.ui.glow.ButtonPair
import org.openstrap.ui.theme.GlowType
import org.openstrap.app.ui.glow.HaloBanner
import org.openstrap.app.ui.glow.HaloButton
import org.openstrap.app.ui.glow.HaloCard
import org.openstrap.app.ui.glow.HaloConfirmSheet
import org.openstrap.app.ui.glow.HaloNote
import org.openstrap.app.ui.glow.HaloPageHeader
import org.openstrap.app.ui.glow.HaloPageList
import org.openstrap.app.ui.glow.HaloProgress
import org.openstrap.app.ui.glow.HaloTitle
import org.openstrap.app.ui.glow.InfoRow
import org.openstrap.app.ui.glow.NavRow
import org.openstrap.app.ui.glow.PageField
import org.openstrap.app.ui.glow.PageGroup
import org.openstrap.app.ui.glow.PageVariant
import org.openstrap.app.ui.glow.SwitchRow
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.app.ui.zepp.ZeppSignInDialog
import org.openstrap.app.zepp.BoundDevice
import org.openstrap.app.zepp.DeviceListing
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.FirmwareUpdate
import org.openstrap.ui.firmware.FirmwareStep
import org.openstrap.ui.firmware.FirmwareViewModel
import org.openstrap.ui.words.*

/**
 * The strap's firmware: what it runs, checking for and installing an update, or installing from a file. Opened from
 * the Strap page. The Zepp account the update check signs in with has its own page ([ZeppAccountScreen]).
 */
@Composable
fun FirmwareScreen(vm: FirmwareViewModel, contentPadding: PaddingValues, onBack: () -> Unit, onZeppAccount: () -> Unit) {
    val step by vm.step.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val info by vm.info.collectAsStateWithLifecycle()
    val installing = step is FirmwareStep.Installing

    // Leaving mid-install would be harmless for the strap, but keep the user here and the screen on.
    BackHandler { if (!installing) { vm.reset(); onBack() } }
    KeepScreenOn(installing)

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.loadFile(it.toString()) }
    }
    var confirm by remember { mutableStateOf<FirmwareImage?>(null) }
    confirm?.let { image -> ConfirmInstall(image, vm.blockers().map { it.text() }, onDismiss = { confirm = null },
        onInstall = { confirm = null; vm.install(image) }) }

    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item { HaloPageHeader(stringResource(Res.string.you_firmware_title), { vm.reset(); onBack() }, backEnabled = !installing) }

        // This strap: read only values as info rows (HaloFirmware board).
        item {
            PageGroup(heading = stringResource(Res.string.you_firmware_this_strap)) {
                val c = connection as? ConnectionState.Connected
                InfoRow(
                    stringResource(Res.string.you_firmware_title),
                    info?.firmware ?: c?.firmware ?: stringResource(Res.string.you_firmware_unknown), divider = false,
                )
                info?.hardware?.let { InfoRow(stringResource(Res.string.you_firmware_hardware), it) }
                InfoRow(
                    stringResource(Res.string.you_firmware_battery),
                    c?.batteryPercent?.let { stringResource(Res.string.you_firmware_percent, it) }
                        ?: stringResource(Res.string.you_firmware_not_connected),
                )
                InfoRow(
                    stringResource(Res.string.you_firmware_service),
                    stringResource(
                        when (info?.dfuAvailable) {
                            true -> Res.string.you_firmware_service_available
                            false -> Res.string.you_firmware_service_not_found
                            null -> Res.string.you_firmware_service_unknown
                        },
                    ),
                )
            }
        }

        // While a check, download or install is under way (or has an answer to read) its panel stands in for the Check row.
        if (step != FirmwareStep.Idle) item { StepPanel(step, vm, onInstall = { confirm = it }) }

        item {
            PageGroup(heading = stringResource(Res.string.you_firmware_group_new),
                footnote = stringResource(Res.string.you_firmware_updates_text)) {
                if (step == FirmwareStep.Idle) ActionRow(
                    stringResource(Res.string.you_firmware_check), vm::check, icon = AppIcons.Refresh04, divider = false,
                )
                ActionRow(
                    stringResource(Res.string.you_firmware_from_file), { pickFile.launch(arrayOf("*/*")) },
                    icon = AppIcons.DownloadSimple, enabled = !installing, divider = step == FirmwareStep.Idle,
                )
            }
        }

        // Update checks need a signed-in Zepp account; its page is a row away, as on the Strap page.
        item {
            PageGroup(heading = stringResource(Res.string.you_firmware_group_updates)) {
                NavRow(
                    stringResource(Res.string.you_zepp_title),
                    stringResource(if (account != null) Res.string.you_firmware_account_signed_in else Res.string.you_strap_not_signed_in),
                    onClick = onZeppAccount, below = true, divider = false, enabled = !installing, icon = AppIcons.Key,
                )
            }
        }

        item {
            HaloCard(title = { HaloTitle(stringResource(Res.string.you_firmware_privacy)) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.S12)) {
                    Point(
                        AppIcons.Key, stringResource(Res.string.you_firmware_privacy_sign_in),
                        stringResource(Res.string.you_firmware_privacy_sign_in_text),
                    )
                    Point(
                        AppIcons.CloudArrowDown, stringResource(Res.string.you_firmware_privacy_check),
                        stringResource(Res.string.you_firmware_privacy_check_text),
                    )
                    Point(
                        AppIcons.CheckCircle, stringResource(Res.string.you_firmware_privacy_install),
                        stringResource(Res.string.you_firmware_privacy_install_text),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepPanel(step: FirmwareStep, vm: FirmwareViewModel, onInstall: (FirmwareImage) -> Unit) {
    HaloCard {
        when (step) {
            FirmwareStep.Idle -> Unit
            FirmwareStep.Checking -> Busy(stringResource(Res.string.you_firmware_checking), null)
            is FirmwareStep.Checked -> CheckResult(step.update, vm)
            is FirmwareStep.Downloading -> Busy(
                stringResource(Res.string.you_firmware_downloading, step.part.label(), step.part.version), step.fraction,
            )
            is FirmwareStep.Ready -> {
                val image = step.image
                HaloTitle(stringResource(Res.string.you_firmware_ready))
                InfoRow(stringResource(Res.string.you_firmware_image), image.title())
                InfoRow(
                    stringResource(Res.string.you_firmware_size),
                    stringResource(Res.string.you_firmware_megabytes, Strings.app.number(image.bytes.size / BYTES_PER_MB, 1)),
                )
                image.product?.let {
                    InfoRow(
                        stringResource(Res.string.you_firmware_signed_for),
                        stringResource(Res.string.you_firmware_signed_for_value, it.id, it.version),
                    )
                }
                image.warnings.forEach { HaloBanner(BannerKind.Warn, it.text(), framed = false) }
                ButtonPair(
                    stringResource(Res.string.you_action_cancel),
                    vm::reset,
                    stringResource(Res.string.you_firmware_install),
                    { onInstall(image) },
                )
            }
            is FirmwareStep.Installing -> {
                Busy(step.stage.text(), step.fraction)
                HaloNote(stringResource(Res.string.you_firmware_installing_note))
            }
            FirmwareStep.Installed -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
                    Icon(AppIcons.CheckCircle, null, tint = MetricColors.good)
                    HaloTitle(stringResource(Res.string.you_firmware_installed))
                }
                Body(stringResource(Res.string.you_firmware_installed_text))
                HaloButton(stringResource(Res.string.you_firmware_done), vm::reset, Modifier.fillMaxWidth())
            }
            is FirmwareStep.Failed -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
                    Icon(AppIcons.WarningCircle, null, tint = MetricColors.warn)
                    HaloTitle(stringResource(Res.string.you_firmware_failed))
                }
                Body(step.problem.text())
                HaloButton(stringResource(Res.string.you_firmware_done), vm::reset, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CheckResult(update: FirmwareUpdate?, vm: FirmwareViewModel) {
    if (update == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
            Icon(AppIcons.CheckCircle, null, tint = MetricColors.good)
            HaloTitle(stringResource(Res.string.you_firmware_up_to_date))
        }
        Body(stringResource(Res.string.you_firmware_up_to_date_text))
        HaloButton(stringResource(Res.string.you_firmware_done), vm::reset, Modifier.fillMaxWidth())
        return
    }
    val next = update.toInstall.firstOrNull()
    HaloTitle(stringResource(if (update.required) Res.string.you_firmware_required else Res.string.you_firmware_available))
    update.parts.forEach { InfoRow(
        it.label(), stringResource(Res.string.you_firmware_part_size, it.version, Units.count(it.length / 1024)),
    ) }
    update.changes?.let { HaloNote(it.substringBefore("###summary###").trim()) }
    if (update.toInstall.size > 1) {
        HaloNote(stringResource(Res.string.you_firmware_parts_note))
    }
    ButtonPair(
        stringResource(Res.string.you_firmware_not_now),
        vm::reset,
        stringResource(if (next == null) Res.string.you_firmware_unsupported else Res.string.you_firmware_download),
        { next?.let(vm::download) },
        rightEnabled = next != null,
    )
}

/**
 * The Zepp account the firmware check signs in with: sign in, paste a token, or remove it. Opened from the Strap page
 * (and from Firmware). Kept on this phone only.
 */
@Composable
fun ZeppAccountScreen(vm: FirmwareViewModel, contentPadding: PaddingValues, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val account by vm.account.collectAsStateWithLifecycle()
    val installing = vm.step.collectAsStateWithLifecycle().value is FirmwareStep.Installing
    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item { HaloPageHeader(stringResource(Res.string.you_zepp_title), onBack) }
        item { AccountPanel(account, enabled = !installing, onSave = vm::saveAccount, onClear = vm::clearAccount,
            onSignIn = { listing, strap -> vm.saveSignIn(listing.account(strap), strap?.china) }) }
    }
}

/** What the Zepp account panel is doing: one value, so editing the token and signing in can't both be on. */
private enum class AccountMode { Idle, EditingToken, SigningIn }

@Composable
private fun AccountPanel(
    account: ZeppAccount?,
    enabled: Boolean,
    onSave: (String, String, String, Boolean) -> Unit,
    onClear: () -> Unit,
    onSignIn: (DeviceListing, BoundDevice?) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(AccountMode.Idle) }
    if (mode == AccountMode.SigningIn) {
        ZeppSignInDialog(
            preferredApiBase = account?.apiBase,
            confirmLabel = stringResource(Res.string.you_zepp_save_sign_in),
            onDismiss = { mode = AccountMode.Idle },
            onConfirm = { listing, strap -> mode = AccountMode.Idle; onSignIn(listing, strap) },
        )
    }
    if (mode != AccountMode.EditingToken) {
        // The saved sign-in as read only rows, then what can be done with it (HaloZeppAccount board).
        Column(verticalArrangement = Arrangement.spacedBy(Space.S24)) {
            if (account == null) HaloNote(stringResource(Res.string.you_zepp_account_none))
            else PageGroup(
                heading = stringResource(Res.string.you_zepp_saved), footnote = stringResource(Res.string.you_zepp_token_stays),
            ) {
                val hasUser = account.userId.isNotEmpty()
                if (hasUser) InfoRow(stringResource(Res.string.you_zepp_user), account.userId, divider = false)
                InfoRow(stringResource(Res.string.you_zepp_server), account.apiBase.removePrefix("https://"), divider = hasUser)
                InfoRow(
                    stringResource(Res.string.you_zepp_china),
                    stringResource(if (account.china) Res.string.you_value_on else Res.string.you_value_off),
                )
            }
            PageGroup {
                ActionRow(
                    stringResource(if (account == null) Res.string.you_pair_sign_in else Res.string.you_zepp_sign_in_again),
                    { mode = AccountMode.SigningIn }, icon = AppIcons.Key, enabled = enabled, divider = false,
                )
                NavRow(
                    stringResource(if (account == null) Res.string.you_zepp_paste_token else Res.string.you_zepp_edit),
                    stringResource(Res.string.you_zepp_edit_note), onClick = { mode = AccountMode.EditingToken }, below = true,
                    enabled = enabled, icon = AppIcons.SlidersHorizontal,
                )
            }
            if (account != null) PageGroup(footnote = stringResource(Res.string.you_zepp_remove_note)) {
                ActionRow(
                    stringResource(Res.string.you_zepp_remove), onClear, icon = AppIcons.Trash, destructive = true, enabled = enabled,
                    divider = false,
                )
            }
        }
        return
    }
    HaloCard {
        // Keyed on the account, so a fresh sign-in or renewed token starts the fields again from it and a stale copy
        // can't be written back over it. The pasted token is the secret: plain remember, so it never reaches the saved state.
        var token by remember(account) { mutableStateOf("") }
        var user by rememberSaveable(account) { mutableStateOf(account?.userId.orEmpty()) }
        var api by rememberSaveable(account) { mutableStateOf(account?.apiBase ?: ZeppAccount.DEFAULT_API_BASE) }
        var china by rememberSaveable(account) { mutableStateOf(account?.china == true) }
        PageField(
            token, { token = it }, stringResource(Res.string.you_zepp_app_token), Modifier.fillMaxWidth(),
            placeholder = if (account != null) stringResource(Res.string.you_zepp_keep_token) else null,
            visualTransformation = PasswordVisualTransformation(),
        )
        PageField(
            user, { user = it }, stringResource(Res.string.you_zepp_user_id), Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        PageField(api, { api = it }, stringResource(Res.string.you_zepp_server), Modifier.fillMaxWidth())
        SwitchRow(
            stringResource(Res.string.you_zepp_china), stringResource(Res.string.you_zepp_china_note), china, { china = it }, divider =
                false,
        )
        ButtonPair(
            stringResource(Res.string.you_action_cancel),
            { mode = AccountMode.Idle },
            stringResource(Res.string.you_action_save),
            { onSave(token.ifBlank { account?.appToken.orEmpty() }, user, api, china); mode = AccountMode.Idle },
            rightEnabled = token.isNotBlank() || account != null,
        )
    }
}

@Composable
private fun ConfirmInstall(image: FirmwareImage, blockers: List<String>, onDismiss: () -> Unit, onInstall: () -> Unit) {
    var accepted by remember { mutableStateOf(image.warnings.isEmpty()) }
    HaloConfirmSheet(
        stringResource(Res.string.you_firmware_confirm_title),
        if (blockers.isNotEmpty()) null else stringResource(Res.string.you_firmware_confirm_text, image.title()),
        confirm = stringResource(Res.string.you_firmware_install), onConfirm = onInstall, onDismiss = onDismiss,
        confirmEnabled = blockers.isEmpty() && accepted,
    ) {
        if (blockers.isNotEmpty()) {
            blockers.forEach { HaloBanner(BannerKind.Warn, it, framed = false) }
        } else {
            image.warnings.forEach { HaloBanner(BannerKind.Warn, it.text(), framed = false) }
            if (image.warnings.isNotEmpty()) {
                SwitchRow(stringResource(Res.string.you_firmware_confirm_anyway), null, accepted, { accepted = it }, divider = false)
            }
        }
    }
}

@Composable
private fun Busy(label: String, fraction: Float?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S12)) {
        Text(label, style = GlowType.body, color = Color.White, modifier = Modifier.weight(1f))
        fraction?.let {
            Text(stringResource(Res.string.you_firmware_percent, (it * 100).toInt()), style = GlowType.body, color = Color.White)
        }
    }
    HaloProgress(fraction)
}

@Composable
private fun Body(text: String) = Text(text, style = GlowType.body, color = Ink.Secondary)

/** One line of the privacy card: icon, short title, one sentence. */
@Composable
private fun Point(icon: ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.padding(top = Space.S2).size(20.dp), tint = Ink.Secondary)
        Spacer(Modifier.width(Space.S12))
        Column {
            Text(title, style = GlowType.body, color = Color.White)
            HaloNote(body)
        }
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(on) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** Bytes in a megabyte, as the update panel counts them ([org.openstrap.app.update.UpdateCopy.megabytes]). */
private const val BYTES_PER_MB = 1_000_000.0
