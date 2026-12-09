package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.UiState
import com.example.domain.UserProtectionProfile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KhienSoThemeTokens
import kotlin.math.roundToLong

@Composable
fun SettingsScreen(
    userEmail: String?,
    userDisplayName: String?,
    profileState: UiState<UserProtectionProfile>,
    isCallRoleActive: Boolean,
    isSmsPermGranted: Boolean,
    isNotifPermGranted: Boolean,
    isCallLogPermGranted: Boolean,
    isPhoneStatePermGranted: Boolean,
    isReadSmsPermGranted: Boolean,
    onUpdateSettings: (
        autoBlockCalls: Boolean,
        smsScanEnabled: Boolean,
        communityAlertsEnabled: Boolean,
        blockThreshold: Long
    ) -> Unit,
    onRequestCallRole: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestDeviceScanPermissions: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: UserProtectionProfile()
    val semantics = KhienSoThemeTokens.shieldColors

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
            item(key = "settings_header") {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // Protection Toggles
            item(key = "protection_toggles") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SettingSwitchRow(
                            title = stringResource(R.string.settings_auto_block_title),
                            description = stringResource(R.string.settings_auto_block_desc),
                            checked = profile.autoBlockCalls,
                            testTag = "setting_auto_block_switch",
                            onCheckedChange = { checked ->
                                onUpdateSettings(
                                    checked,
                                    profile.smsScanEnabled,
                                    profile.communityAlertsEnabled,
                                    profile.blockThreshold
                                )
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        SettingSwitchRow(
                            title = stringResource(R.string.settings_sms_scan_title),
                            description = stringResource(R.string.settings_sms_scan_desc),
                            checked = profile.smsScanEnabled,
                            testTag = "setting_sms_scan_switch",
                            onCheckedChange = { checked ->
                                onUpdateSettings(
                                    profile.autoBlockCalls,
                                    checked,
                                    profile.communityAlertsEnabled,
                                    profile.blockThreshold
                                )
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        SettingSwitchRow(
                            title = stringResource(R.string.settings_community_alerts_title),
                            description = stringResource(R.string.settings_community_alerts_desc),
                            checked = profile.communityAlertsEnabled,
                            testTag = "setting_community_alerts_switch",
                            onCheckedChange = { checked ->
                                onUpdateSettings(
                                    profile.autoBlockCalls,
                                    profile.smsScanEnabled,
                                    checked,
                                    profile.blockThreshold
                                )
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_threshold_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${profile.blockThreshold} báo cáo",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Tự động từ chối cuộc gọi khi số điện thoại đạt tối thiểu ngưỡng báo cáo cộng đồng này.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = profile.blockThreshold.toFloat().coerceIn(1f, 10f),
                                onValueChange = { value ->
                                    val next = value.roundToLong().coerceIn(1L, 10L)
                                    if (next != profile.blockThreshold) {
                                        onUpdateSettings(
                                            profile.autoBlockCalls,
                                            profile.smsScanEnabled,
                                            profile.communityAlertsEnabled,
                                            next
                                        )
                                    }
                                },
                                valueRange = 1f..10f,
                                steps = 8,
                                modifier = Modifier.testTag("setting_threshold_slider")
                            )
                        }
                    }
                }
            }

            // System Permissions Diagnostics
            item(key = "system_permissions") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Trạng thái quyền hệ thống",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        PermissionStatusRow(
                            title = "Lọc cuộc gọi mặc định (Call Screening)",
                            granted = isCallRoleActive,
                            actionLabel = "Bật ngay",
                            onAction = onRequestCallRole,
                            safeColor = semantics.safe,
                            warnColor = semantics.suspicious
                        )
                        PermissionStatusRow(
                            title = "Đọc nhật ký cuộc gọi & Điện thoại",
                            granted = isCallLogPermGranted && isPhoneStatePermGranted,
                            actionLabel = "Cấp quyền",
                            onAction = onRequestDeviceScanPermissions,
                            safeColor = semantics.safe,
                            warnColor = semantics.suspicious
                        )
                        PermissionStatusRow(
                            title = "Đọc & quét tin nhắn SMS trong máy",
                            granted = isSmsPermGranted && isReadSmsPermGranted,
                            actionLabel = "Cấp quyền",
                            onAction = onRequestDeviceScanPermissions,
                            safeColor = semantics.safe,
                            warnColor = semantics.suspicious
                        )
                        PermissionStatusRow(
                            title = "Thông báo đẩy cảnh báo tức thì",
                            granted = isNotifPermGranted,
                            actionLabel = "Cấp quyền",
                            onAction = onRequestRuntimePermissions,
                            safeColor = semantics.safe,
                            warnColor = semantics.suspicious
                        )
                    }
                }
            }

            // Account & Sign Out
            item(key = "account_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Column {
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Tài khoản Google",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_sign_out))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    safeColor: androidx.compose.ui.graphics.Color,
    warnColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (granted) safeColor else warnColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Text(
                text = "Đã bật",
                style = MaterialTheme.typography.labelMedium,
                color = safeColor,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
