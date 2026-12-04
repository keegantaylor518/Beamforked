package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.layout.height
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import nodomain.freeyourgadget.gadgetbridge.R

@Composable
fun LightDevicesScreen(
    devices: List<LightDeviceUiState>,
    onDeviceClick: (String) -> Unit,
    onDeviceMenu: (String) -> Unit,
    menuAddress: String? = null,
    menuActions: List<LightMenuAction> = emptyList(),
    onDeviceAction: (String) -> Unit = {},
    onDismissDeviceMenu: () -> Unit = {},
    onQuickAction: (String, String) -> Unit = { _, _ -> },
    heartRateAddress: String? = null,
    onDismissHeartRate: () -> Unit = {},
    findAddress: String? = null,
    findPerEarbud: Boolean = false,
    findTarget: String? = null,
    onFindTarget: (String) -> Unit = {},
    onFindStop: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pair = {
        context.startActivity(
            android.content.Intent(context, nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryActivityV2::class.java)
        )
    }
    // Beam: one column of ruled blocks, same as the board. Each watch is a header block
    // followed by its actions as rows; pairing is the last row instead of a floating button.
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (devices.isEmpty()) {
            item {
                BeamMessage(stringResource(R.string.light_devices_connect_hint))
            }
        }
        items(devices, key = { it.address }) { device ->
            LightDeviceRow(
                device,
                onClick = { onDeviceClick(device.address) },
                onMenuClick = { onDeviceMenu(device.address) },
                onQuickAction = { actionId -> onQuickAction(device.address, actionId) },
            )
        }
        item {
            Spacer(Modifier.height(BeamSpace.group()))
            BeamListItem(stringResource(R.string.beam_pair_watch), pair)
        }
    }
    val selectedDevice = devices.firstOrNull { it.address == menuAddress }
    if (selectedDevice != null) {
        LightDeviceActionsDialog(
            deviceName = selectedDevice.name,
            actions = menuActions,
            onAction = onDeviceAction,
            onDismiss = onDismissDeviceMenu,
        )
    }
    val heartRateDevice = devices.firstOrNull { it.address == heartRateAddress }
    if (heartRateDevice != null) {
        LightHeartRateDialog(heartRateDevice, onDismissHeartRate)
    }
    val findDevice = devices.firstOrNull { it.address == findAddress }
    if (findDevice != null) {
        LightFindDeviceDialog(
            device = findDevice,
            perEarbud = findPerEarbud,
            target = findTarget,
            onTarget = onFindTarget,
            onStop = onFindStop,
        )
    }
}

@Composable
private fun LightDeviceActionsDialog(
    deviceName: String,
    actions: List<LightMenuAction>,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BeamScreen(deviceName, onBack = onDismiss, scroll = true) {
            actions.forEach { action ->
                BeamListItem(action.title, { onAction(action.id) }, enabled = action.enabled)
            }
        }
    }
}

@Composable
private fun LightDeviceActionRow(action: LightMenuAction, onClick: () -> Unit) {
    val description = if (action.enabled) action.title else "${action.title}, ${stringResource(R.string.off)}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!action.enabled) disabled()
            }
            .lightClickable(enabled = action.enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (action.iconRes != 0) {
            androidx.compose.foundation.Image(
                painter = painterResource(action.iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(
                    if (action.enabled) LightThemeTokens.colors.content else LightThemeTokens.colors.contentSecondary,
                ),
            )
            Spacer(Modifier.width(12.dp))
        }
        LightText(
            action.title,
            modifier = Modifier.weight(1f),
            secondary = !action.enabled,
        )
    }
}

/**
 * One device, the way every Beam page reads: battery as the big number, the name and state
 * under it, then its actions as plain uppercase words.
 */
@Composable
private fun LightDeviceRow(
    device: LightDeviceUiState,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    onQuickAction: (String) -> Unit,
) {
    val battery = device.battery?.let { Regex("""\d+""").find(it)?.value }
    Column(
        Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = device.state
            }
            .lightClickable(onClick = onClick)
            .padding(top = BeamSpace.line(), bottom = BeamSpace.group()),
    ) {
        if (battery != null) {
            BeamHero(battery, stringResource(R.string.beam_unit_battery), "${device.name} · ${device.state.lowercase()}")
        } else {
            // No battery reading (not connected yet, or the device doesn't report one): the name
            // takes the big line instead of a dash.
            LightText(device.name, LightTextVariant.ListNumber, Modifier.padding(horizontal = beamInset()), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            LightText(device.state.replaceFirstChar { it.uppercase() }, LightTextVariant.Copy, Modifier.padding(horizontal = beamInset()))
        }
    }
    device.quickActions.forEach { action ->
        BeamListItem(action.label, { onQuickAction(action.id) })
    }
    BeamListItem(stringResource(R.string.beam_watch_more), onMenuClick)
}

@Composable
private fun LightHeartRateDialog(device: LightDeviceUiState, onDismiss: () -> Unit) {
    val message = if (device.heartRate != null) {
        stringResource(R.string.light_heart_rate_result, device.heartRate)
    } else {
        stringResource(R.string.light_heart_rate_measuring)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BeamScreen(device.name, onBack = onDismiss) {
            Spacer(Modifier.weight(1f))
            if (device.heartRate != null) BeamHero("${device.heartRate}", stringResource(R.string.beam_unit_bpm), null)
            else BeamHero("–", stringResource(R.string.beam_unit_bpm), message)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun LightFindDeviceDialog(
    device: LightDeviceUiState,
    perEarbud: Boolean,
    target: String?,
    onTarget: (String) -> Unit,
    onStop: () -> Unit,
) {
    val title = stringResource(R.string.light_find_device_title, device.name)
    Dialog(
        onDismissRequest = onStop,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BeamScreen(title, onBack = onStop) {
            if (target == null) {
                if (perEarbud) {
                    BeamListItem(stringResource(R.string.light_find_target_all), { onTarget("ALL") })
                    BeamListItem(stringResource(R.string.light_find_target_left), { onTarget("LEFT") })
                    BeamListItem(stringResource(R.string.light_find_target_right), { onTarget("RIGHT") })
                } else {
                    BeamListItem(stringResource(R.string.controlcenter_find_device), { onTarget("ALL") })
                }
            } else {
                BeamMessage(stringResource(R.string.light_find_device_active))
                Spacer(Modifier.weight(1f))
                BeamBottomBar(stringResource(R.string.light_find_device_stop), onLabel = onStop)
            }
        }
    }
}
