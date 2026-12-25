package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant

// パソコンの絵（Material の Computer と同じ形。core の絵には無いので自前で持つ）。
private val ComputerIcon =
    materialIcon("Penace.Computer") {
        materialPath {
            moveTo(20f, 18f)
            curveToRelative(1.1f, 0f, 1.99f, -0.9f, 1.99f, -2f)
            lineTo(22f, 6f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            lineTo(4f, 4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            lineTo(0f, 18f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(24f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-4f)
            close()
            moveTo(4f, 6f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(10f)
            lineTo(4f, 16f)
            lineTo(4f, 6f)
            close()
        }
    }

/** ログイン中の端末（Google アカウントの「お使いのデバイス」と同じ形）。 */
@Composable
fun DeviceListScreen(activity: MainActivity) {
    val app = activity.application as StoreApplication
    val owner = activity.state.me?.id ?: return
    var items by remember(owner) { mutableStateOf<List<AccountDevice>?>(null) }
    var selected by remember(owner) { mutableStateOf<AccountDevice?>(null) }

    fun load() {
        activity.task({ app.api.accountDevices() }) { result ->
            if (activity.state.me?.id == owner && activity.state.screen == Screen.DEVICES) items = result
        }
    }
    LaunchedEffect(owner) { load() }
    Text(
        stringResource(R.string.ui_dev_lead),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val list = items ?: return
    val now = Instant.now()
    val current = list.filter { it.current }
    val others = list.filter { !it.current && it.sessions > 0 }
    if (current.isNotEmpty()) {
        GroupCard(stringResource(R.string.ui_dev_this)) {
            current.forEach { DeviceRow(it, now, null) }
        }
    }
    Spacer(Modifier.height(4.dp))
    GroupCard(stringResource(R.string.ui_dev_others)) {
        if (others.isEmpty()) {
            Column {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.ui_dev_none), style = MaterialTheme.typography.bodyMedium) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        others.forEachIndexed { index, device ->
            if (index > 0) GroupDivider()
            DeviceRow(device, now) { selected = device }
        }
    }
    selected?.let { device ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(Words.get(R.string.w_inbox_screens_15)) },
            text = { Text(Words.get(R.string.w_inbox_screens_16, deviceTitle(device))) },
            confirmButton = {
                TextButton(onClick = {
                    selected = null
                    activity.task({
                        check(app.api.get<Me>("/v1/me").id == owner)
                        app.api.logoutDevice(device.id)
                    }) { load() }
                }) { Text(stringResource(R.string.ui_dev_logout)) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(Words.get(R.string.w_inbox_screens_18)) } },
        )
    }
}

@Composable
private fun DeviceRow(
    device: AccountDevice,
    now: Instant,
    logout: (() -> Unit)?,
) {
    val phone = device.platform.equals("android", true) || DeviceNames.parse(device.label).os in setOf("Android", "iPhone")
    ListItem(
        headlineContent = { Text(deviceTitle(device)) },
        supportingContent = { Text(deviceDetail(device, now), style = MaterialTheme.typography.bodySmall) },
        leadingContent = {
            Icon(if (phone) Icons.Default.Phone else ComputerIcon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        trailingContent =
            logout?.let {
                { OutlinedButton(onClick = it) { Text(stringResource(R.string.ui_dev_logout)) } }
            },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun deviceTitle(device: AccountDevice): String {
    device.model?.takeIf { it.isNotBlank() }?.let { return it }
    val parsed = DeviceNames.parse(device.label)
    return when {
        parsed.browser == DeviceNames.STORE_APP -> stringResource(R.string.ui_dev_store_app)
        parsed.browser != null && parsed.os != null -> stringResource(R.string.ui_dev_browser_on, parsed.browser, parsed.os)
        parsed.browser != null -> parsed.browser
        parsed.os != null -> parsed.os
        device.platform.isNotBlank() -> DeviceNames.platformName(device.platform)
        else -> stringResource(R.string.ui_dev_unknown)
    }
}

@Composable
private fun deviceDetail(
    device: AccountDevice,
    now: Instant,
): String {
    val system =
        if (!device.model.isNullOrBlank()) {
            listOfNotNull(DeviceNames.platformName(device.platform), device.os_version?.takeIf { it.isNotBlank() }).joinToString(" ")
        } else {
            null
        }
    val ago = DeviceNames.ago(device.last_seen, now)
    val time =
        when (ago?.unit) {
            DeviceNames.Unit.NOW -> stringResource(R.string.ui_time_now)
            DeviceNames.Unit.MINUTES -> stringResource(R.string.ui_time_minutes, ago.amount.toInt())
            DeviceNames.Unit.HOURS -> stringResource(R.string.ui_time_hours, ago.amount.toInt())
            DeviceNames.Unit.DAYS -> stringResource(R.string.ui_time_days, ago.amount.toInt())
            DeviceNames.Unit.DATE, null -> DeviceNames.date(device.last_seen, stringResource(R.string.ui_time_date_pattern))
        }
    return listOfNotNull(system, time).joinToString(" · ")
}
