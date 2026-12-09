package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.LocalProtectionConfig
import com.example.domain.AlertEventType
import com.example.domain.AlertHistoryEvent
import com.example.domain.CommunityScamReport
import com.example.domain.DeviceScanItem
import com.example.domain.DeviceScanSource
import com.example.domain.DeviceScanSummary
import com.example.domain.RiskLevel
import com.example.domain.ScanResult
import com.example.domain.UiState
import com.example.ui.components.CategoryPill
import com.example.ui.components.PulsingShieldHeroCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.ScanResultVerdictCard
import com.example.ui.components.formatTimeShort
import com.example.ui.components.formatTimestampVi
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KhienSoThemeTokens
import com.google.firebase.Timestamp
import java.util.Date

private enum class DeviceScanFilter(val labelVi: String) {
    ALL("Tất cả"),
    THREATS("Lừa đảo / Nghi ngờ"),
    SAFE("An toàn"),
    CALLS("Cuộc gọi"),
    SMS("Tin nhắn SMS")
}

@Composable
fun ShieldDashboardScreen(
    communityReportsState: UiState<List<CommunityScamReport>>,
    alertHistoryState: UiState<List<AlertHistoryEvent>>,
    localConfig: LocalProtectionConfig,
    latestScanResult: ScanResult?,
    isScanning: Boolean,
    deviceScanSummary: DeviceScanSummary?,
    isDeviceScanning: Boolean,
    isCallRoleActive: Boolean,
    isSmsPermGranted: Boolean,
    isNotifPermGranted: Boolean,
    isCallLogPermGranted: Boolean,
    isPhoneStatePermGranted: Boolean,
    isReadSmsPermGranted: Boolean,
    onRequestCallRole: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestDeviceScanPermissions: () -> Unit,
    onRunDeviceAutoScan: () -> Unit,
    onScanPhone: (String) -> Unit,
    onScanSms: (String, String) -> Unit,
    onClearScanResult: () -> Unit,
    onReportPhone: (String) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reports = (communityReportsState as? UiState.Success)?.data.orEmpty()
    val history = (alertHistoryState as? UiState.Success)?.data.orEmpty()
    val blockedCount = history.count { it.eventTypeEnum == AlertEventType.CALL_BLOCKED }
    val alertCount = history.count { it.eventTypeEnum != AlertEventType.CALL_BLOCKED }

    // 0 = Auto Device Scan (Call Log + SMS), 1 = Manual Phone, 2 = Manual SMS
    var scanMode by rememberSaveable { mutableIntStateOf(0) }
    var deviceFilter by rememberSaveable { mutableStateOf(DeviceScanFilter.ALL) }
    var phoneQuery by rememberSaveable { mutableStateOf("") }
    var smsSender by rememberSaveable { mutableStateOf("") }
    var smsBody by rememberSaveable { mutableStateOf("") }

    val hasAnyDeviceReadPerm = isCallLogPermGranted || isReadSmsPermGranted
    val hasAllDeviceReadPerms = isCallLogPermGranted && isPhoneStatePermGranted && isReadSmsPermGranted

    val filteredDeviceItems = remember(deviceScanSummary, deviceFilter) {
        val all = deviceScanSummary?.items.orEmpty()
        when (deviceFilter) {
            DeviceScanFilter.ALL -> all
            DeviceScanFilter.THREATS -> all.filter { it.scanResult.riskLevel != RiskLevel.SAFE }
            DeviceScanFilter.SAFE -> all.filter { it.scanResult.riskLevel == RiskLevel.SAFE }
            DeviceScanFilter.CALLS -> all.filter { it.source == DeviceScanSource.CALL_LOG }
            DeviceScanFilter.SMS -> all.filter { it.source == DeviceScanSource.SMS_INBOX }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hero_shield") {
                PulsingShieldHeroCard(
                    isCallRoleActive = isCallRoleActive,
                    isSmsPermGranted = isSmsPermGranted && isReadSmsPermGranted && isCallLogPermGranted,
                    communityBlacklistCount = reports.size.coerceAtLeast(localConfig.cachedCount),
                    blockedCount = blockedCount,
                    alertCount = alertCount,
                    lastSyncedAtMillis = localConfig.lastSyncedAtMillis
                )
            }

            if (!isCallRoleActive || !isSmsPermGranted || !isNotifPermGranted) {
                item(key = "setup_banner") {
                    SetupActionBanner(
                        isCallRoleActive = isCallRoleActive,
                        isSmsPermGranted = isSmsPermGranted,
                        isNotifPermGranted = isNotifPermGranted,
                        onRequestCallRole = onRequestCallRole,
                        onRequestRuntimePermissions = onRequestRuntimePermissions
                    )
                }
            }

            // Quick Real-Time Scanner Card
            item(key = "quick_scanner") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.shield_quick_scan_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = scanMode == 0,
                                onClick = { scanMode = 0 },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                                icon = {
                                    Icon(
                                        Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("scan_mode_device_tab")
                            ) {
                                Text(
                                    text = stringResource(R.string.shield_tab_device),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = scanMode == 1,
                                onClick = {
                                    scanMode = 1
                                    onClearScanResult()
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                                icon = {
                                    Icon(
                                        Icons.Filled.Call,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("scan_mode_phone_tab")
                            ) {
                                Text(
                                    text = stringResource(R.string.shield_tab_phone),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = scanMode == 2,
                                onClick = {
                                    scanMode = 2
                                    onClearScanResult()
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                                icon = {
                                    Icon(
                                        Icons.Filled.Sms,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("scan_mode_sms_tab")
                            ) {
                                Text(
                                    text = stringResource(R.string.shield_tab_sms),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        when (scanMode) {
                            0 -> {
                                DeviceAutoScanControlBlock(
                                    isCallLogPermGranted = isCallLogPermGranted,
                                    isPhoneStatePermGranted = isPhoneStatePermGranted,
                                    isReadSmsPermGranted = isReadSmsPermGranted,
                                    hasAnyDeviceReadPerm = hasAnyDeviceReadPerm,
                                    hasAllDeviceReadPerms = hasAllDeviceReadPerms,
                                    isDeviceScanning = isDeviceScanning,
                                    summary = deviceScanSummary,
                                    onRequestDeviceScanPermissions = onRequestDeviceScanPermissions,
                                    onRunDeviceAutoScan = onRunDeviceAutoScan
                                )
                            }

                            1 -> {
                                OutlinedTextField(
                                    value = phoneQuery,
                                    onValueChange = { phoneQuery = it },
                                    label = { Text(stringResource(R.string.shield_phone_hint)) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    trailingIcon = {
                                        if (phoneQuery.isNotEmpty()) {
                                            IconButton(onClick = {
                                                phoneQuery = ""
                                                onClearScanResult()
                                            }) {
                                                Icon(Icons.Filled.Clear, contentDescription = "Xóa số")
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_scan_phone_input")
                                )
                                Button(
                                    onClick = { onScanPhone(phoneQuery) },
                                    enabled = !isScanning,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("quick_scan_submit_button")
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.shield_scan_action),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }

                            2 -> {
                                OutlinedTextField(
                                    value = smsSender,
                                    onValueChange = { smsSender = it },
                                    label = { Text(stringResource(R.string.shield_sms_sender_hint)) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_scan_sms_sender_input")
                                )
                                OutlinedTextField(
                                    value = smsBody,
                                    onValueChange = { smsBody = it },
                                    label = { Text(stringResource(R.string.shield_sms_body_hint)) },
                                    minLines = 3,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_scan_sms_body_input")
                                )
                                Button(
                                    onClick = { onScanSms(smsSender, smsBody) },
                                    enabled = !isScanning,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("quick_scan_submit_button")
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.shield_scan_action),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // On-device scan results list (when in Device Auto Scan tab)
            if (scanMode == 0 && deviceScanSummary != null) {
                item(key = "device_scan_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Phân loại cuộc gọi & SMS trong máy",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatTimeShort(deviceScanSummary.scannedAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DeviceScanFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    DeviceScanFilter.ALL -> deviceScanSummary.items.size
                                    DeviceScanFilter.THREATS -> deviceScanSummary.dangerCount + deviceScanSummary.suspiciousCount
                                    DeviceScanFilter.SAFE -> deviceScanSummary.safeCount
                                    DeviceScanFilter.CALLS -> deviceScanSummary.totalCallsScanned
                                    DeviceScanFilter.SMS -> deviceScanSummary.totalSmsScanned
                                }
                                FilterChip(
                                    selected = deviceFilter == filter,
                                    onClick = { deviceFilter = filter },
                                    label = { Text("${filter.labelVi} ($count)") },
                                    modifier = Modifier.testTag("device_scan_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredDeviceItems.isEmpty()) {
                    item(key = "device_scan_filtered_empty") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (deviceScanSummary.items.isEmpty()) {
                                    "Chưa có cuộc gọi hay tin nhắn SMS nào trong bộ nhớ máy."
                                } else {
                                    "Không có mục nào thuộc nhóm \"${deviceFilter.labelVi}\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredDeviceItems.take(40), key = { it.id }) { item ->
                        DeviceScannedItemCard(
                            item = item,
                            onReportPhone = onReportPhone
                        )
                    }
                }
            }

            // Manual Scan Verdict Card (for Phone / SMS tabs)
            if (scanMode != 0) {
                item(key = "scan_verdict") {
                    AnimatedVisibility(
                        visible = latestScanResult != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        latestScanResult?.let { result ->
                            ScanResultVerdictCard(
                                result = result,
                                onReportPhone = onReportPhone
                            )
                        }
                    }
                }
            }

            // Recent alerts preview header
            item(key = "recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Hoạt động cảnh báo gần đây",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("dashboard_view_all_history_button")
                    ) {
                        Text("Xem tất cả")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (history.isEmpty()) {
                item(key = "recent_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Chưa có cuộc gọi chặn hay cảnh báo SMS nào. Khi có số lừa đảo hoặc tin nhắn nguy hiểm, hệ thống sẽ cảnh báo đẩy ngay lập tức và lưu lại tại đây.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(history.take(3), key = { it.id }) { event ->
                    CompactAlertPreviewRow(
                        event = event,
                        onClick = onOpenHistory
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceAutoScanControlBlock(
    isCallLogPermGranted: Boolean,
    isPhoneStatePermGranted: Boolean,
    isReadSmsPermGranted: Boolean,
    hasAnyDeviceReadPerm: Boolean,
    hasAllDeviceReadPerms: Boolean,
    isDeviceScanning: Boolean,
    summary: DeviceScanSummary?,
    onRequestDeviceScanPermissions: () -> Unit,
    onRunDeviceAutoScan: () -> Unit
) {
    val semantics = KhienSoThemeTokens.shieldColors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.shield_device_permission_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Compact permission badges row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PermissionChipBadge(
                label = "Điện thoại",
                granted = isPhoneStatePermGranted
            )
            PermissionChipBadge(
                label = "Nhật ký cuộc gọi",
                granted = isCallLogPermGranted
            )
            PermissionChipBadge(
                label = "Đọc hộp thư SMS",
                granted = isReadSmsPermGranted
            )
        }

        if (summary != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScanStatMiniCard(
                    count = summary.dangerCount + summary.suspiciousCount,
                    label = "Lừa đảo / Nghi ngờ",
                    container = semantics.dangerContainer,
                    contentColor = semantics.onDangerContainer,
                    modifier = Modifier.weight(1f)
                )
                ScanStatMiniCard(
                    count = summary.safeCount,
                    label = "An toàn",
                    container = semantics.safeContainer,
                    contentColor = semantics.onSafeContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!hasAllDeviceReadPerms) {
            Button(
                onClick = onRequestDeviceScanPermissions,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("device_scan_grant_permissions_button")
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.shield_device_grant_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        if (hasAnyDeviceReadPerm) {
            if (hasAllDeviceReadPerms) {
                Button(
                    onClick = onRunDeviceAutoScan,
                    enabled = !isDeviceScanning,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("device_auto_scan_button")
                ) {
                    if (isDeviceScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.shield_device_scan_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onRunDeviceAutoScan,
                    enabled = !isDeviceScanning,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("device_auto_scan_button")
                ) {
                    if (isDeviceScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Quét phần đã cấp quyền")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionChipBadge(label: String, granted: Boolean) {
    val semantics = KhienSoThemeTokens.shieldColors
    val bg = if (granted) semantics.safeContainer else semantics.suspiciousContainer
    val fg = if (granted) semantics.onSafeContainer else semantics.onSuspiciousContainer

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ScanStatMiniCard(
    count: Int,
    label: String,
    container: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = container,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}

@Composable
private fun DeviceScannedItemCard(
    item: DeviceScanItem,
    onReportPhone: (String) -> Unit
) {
    val semantics = KhienSoThemeTokens.shieldColors
    val risk = item.scanResult.riskLevel
    val accent = when (risk) {
        RiskLevel.SAFE -> semantics.safe
        RiskLevel.SUSPICIOUS -> semantics.suspicious
        RiskLevel.DANGER -> semantics.danger
    }
    val iconBg = when (risk) {
        RiskLevel.SAFE -> semantics.safeContainer
        RiskLevel.SUSPICIOUS -> semantics.suspiciousContainer
        RiskLevel.DANGER -> semantics.dangerContainer
    }
    val iconTint = when (risk) {
        RiskLevel.SAFE -> semantics.onSafeContainer
        RiskLevel.SUSPICIOUS -> semantics.onSuspiciousContainer
        RiskLevel.DANGER -> semantics.onDangerContainer
    }
    val sourceIcon = when (item.source) {
        DeviceScanSource.CALL_LOG -> Icons.Filled.Call
        DeviceScanSource.SMS_INBOX -> Icons.Filled.Sms
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (risk == RiskLevel.SAFE) 1.dp else 1.5.dp,
            color = if (risk == RiskLevel.SAFE) MaterialTheme.colorScheme.outlineVariant else accent.copy(alpha = 0.6f)
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_scanned_item_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = sourceIcon,
                        contentDescription = item.source.labelVi,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.contactName?.let { "$it • ${item.displayPhone}" } ?: item.displayPhone,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(item.callDirectionLabel ?: item.source.labelVi)
                            append(" • ")
                            append(formatTimestampVi(Timestamp(Date(item.timestampMillis))))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                RiskBadge(riskLevel = risk)
            }

            if (risk != RiskLevel.SAFE) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryPill(category = item.scanResult.category)
                    Text(
                        text = "Điểm rủi ro: ${item.scanResult.riskScore}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!item.messageBody.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${item.messageBody.trim()}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = item.scanResult.reasons.firstOrNull().orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = if (risk == RiskLevel.SAFE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            if (item.normalizedPhone.any { it.isDigit() } && risk != RiskLevel.SAFE) {
                OutlinedButton(
                    onClick = { onReportPhone(item.displayPhone) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("device_item_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Báo cáo số này lên cộng đồng",
                        color = accent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupActionBanner(
    isCallRoleActive: Boolean,
    isSmsPermGranted: Boolean,
    isNotifPermGranted: Boolean,
    onRequestCallRole: () -> Unit,
    onRequestRuntimePermissions: () -> Unit
) {
    val semantics = KhienSoThemeTokens.shieldColors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = semantics.suspiciousContainer,
        border = BorderStroke(1.dp, semantics.suspicious.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = semantics.onSuspiciousContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Kích hoạt bảo vệ nền tự động",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantics.onSuspiciousContainer,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Cấp quyền lọc cuộc gọi mặc định và nhận tin nhắn SMS để Khiên Số tự động quét danh sách đen & gửi thông báo đẩy ngay khi có số lạ gọi tới.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.onSuspiciousContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isCallRoleActive) {
                    FilledTonalButton(
                        onClick = onRequestCallRole,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("enable_call_screening_button")
                    ) {
                        Text(
                            text = "Lọc cuộc gọi",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!isSmsPermGranted || !isNotifPermGranted) {
                    FilledTonalButton(
                        onClick = onRequestRuntimePermissions,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("enable_sms_notif_permissions_button")
                    ) {
                        Text(
                            text = "Quyền SMS & Báo đẩy",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactAlertPreviewRow(
    event: AlertHistoryEvent,
    onClick: () -> Unit
) {
    val semantics = KhienSoThemeTokens.shieldColors
    val icon = when (event.eventTypeEnum) {
        AlertEventType.CALL_BLOCKED -> Icons.Filled.Block
        AlertEventType.CALL_ALERT -> Icons.Filled.PhoneCallback
        AlertEventType.SMS_ALERT -> Icons.Filled.Sms
    }
    val tint = when (event.eventTypeEnum) {
        AlertEventType.CALL_BLOCKED -> semantics.danger
        AlertEventType.CALL_ALERT -> semantics.suspicious
        AlertEventType.SMS_ALERT -> semantics.danger
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = event.eventTypeEnum.labelVi,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = event.phoneNumber,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = event.reasonSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTimestampVi(event.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RiskBadge(riskLevel = event.riskLevelEnum)
        }
    }
}
