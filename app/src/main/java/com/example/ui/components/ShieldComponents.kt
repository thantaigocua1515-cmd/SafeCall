package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.RiskLevel
import com.example.domain.ScamCategory
import com.example.domain.ScanResult
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KhienSoThemeTokens
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.ShieldEmerald
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RiskBadge(riskLevel: RiskLevel, modifier: Modifier = Modifier) {
    val semantics = KhienSoThemeTokens.shieldColors
    val (bg, fg, icon) = when (riskLevel) {
        RiskLevel.SAFE -> Triple(semantics.safeContainer, semantics.onSafeContainer, Icons.Filled.GppGood)
        RiskLevel.SUSPICIOUS -> Triple(semantics.suspiciousContainer, semantics.onSuspiciousContainer, Icons.Filled.GppMaybe)
        RiskLevel.DANGER -> Triple(semantics.dangerContainer, semantics.onDangerContainer, Icons.Filled.GppBad)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = riskLevel.labelVi,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun CategoryPill(category: ScamCategory, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = category.shortLabelVi,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PulsingShieldHeroCard(
    isCallRoleActive: Boolean,
    isSmsPermGranted: Boolean,
    communityBlacklistCount: Int,
    blockedCount: Int,
    alertCount: Int,
    lastSyncedAtMillis: Long,
    modifier: Modifier = Modifier
) {
    val fullyProtected = isCallRoleActive && isSmsPermGranted
    val accentColor = if (fullyProtected) ShieldEmerald else Color(0xFFF59E0B)

    val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseProgress"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MidnightNavy,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_shield_hero_1795055206027),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.32f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MidnightNavy.copy(alpha = 0.55f),
                                MidnightNavy.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val maxRadius = size.minDimension / 2f
                            drawCircle(
                                color = accentColor.copy(alpha = (1f - pulseProgress) * 0.55f),
                                radius = maxRadius * (0.45f + 0.55f * pulseProgress),
                                center = center,
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            drawCircle(
                                color = accentColor.copy(alpha = 0.16f),
                                radius = maxRadius * 0.65f,
                                center = center
                            )
                        }
                        Icon(
                            imageVector = if (fullyProtected) Icons.Filled.GppGood else Icons.Filled.GppMaybe,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (fullyProtected) "Lá chắn đang hoạt động" else "Bảo vệ một phần",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sync,
                                contentDescription = null,
                                tint = ShieldEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            val syncText = if (lastSyncedAtMillis > 0L) {
                                "Cập nhật: ${formatTimeShort(lastSyncedAtMillis)}"
                            } else {
                                "Đồng bộ cộng đồng thời gian thực"
                            }
                            Text(
                                text = syncText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A9BE)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeroMetricItem(
                        value = communityBlacklistCount.toString(),
                        label = "Số đen cộng đồng",
                        accent = ShieldEmerald
                    )
                    HeroMetricItem(
                        value = blockedCount.toString(),
                        label = "Cuộc gọi chặn",
                        accent = Color(0xFFEF4444)
                    )
                    HeroMetricItem(
                        value = alertCount.toString(),
                        label = "Cảnh báo",
                        accent = Color(0xFFF59E0B)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricItem(value: String, label: String, accent: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = accent,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1)
        )
    }
}

@Composable
fun ScanResultVerdictCard(
    result: ScanResult,
    onReportPhone: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantics = KhienSoThemeTokens.shieldColors
    val accent = when (result.riskLevel) {
        RiskLevel.SAFE -> semantics.safe
        RiskLevel.SUSPICIOUS -> semantics.suspicious
        RiskLevel.DANGER -> semantics.danger
    }
    val container = when (result.riskLevel) {
        RiskLevel.SAFE -> semantics.safeContainer
        RiskLevel.SUSPICIOUS -> semantics.suspiciousContainer
        RiskLevel.DANGER -> semantics.dangerContainer
    }
    val onContainer = when (result.riskLevel) {
        RiskLevel.SAFE -> semantics.onSafeContainer
        RiskLevel.SUSPICIOUS -> semantics.onSuspiciousContainer
        RiskLevel.DANGER -> semantics.onDangerContainer
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("scan_result_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (result.isSmsScan) "Kết quả quét SMS" else "Kết quả tra cứu số",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = result.displayPhone,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                RiskBadge(riskLevel = result.riskLevel)
            }

            // Risk score progress bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Điểm rủi ro",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${result.riskScore}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { (result.riskScore / 100f).coerceIn(0.04f, 1f) },
                    color = accent,
                    trackColor = container,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            if (result.riskLevel != RiskLevel.SAFE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryPill(category = result.category)
                    if (result.communityReportCount > 0) {
                        Surface(
                            color = container,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${result.communityReportCount} báo cáo cộng đồng",
                                style = MaterialTheme.typography.labelMedium,
                                color = onContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                result.reasons.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (result.riskLevel == RiskLevel.SAFE) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.Warning
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (result.normalizedPhone.any { it.isDigit() }) {
                OutlinedButton(
                    onClick = { onReportPhone(result.displayPhone) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("scan_result_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (result.communityReportCount > 0) {
                            "Xác nhận / Báo cáo thêm cho số này"
                        } else {
                            "Báo cáo số này vào danh sách đen"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

fun formatTimestampVi(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    return when {
        minutes < 1L -> "Vừa xong"
        minutes < 60L -> "$minutes phút trước"
        minutes < 24 * 60L -> "${minutes / 60L} giờ trước"
        else -> SimpleDateFormat("HH:mm • dd/MM/yyyy", Locale.getDefault()).format(date)
    }
}

fun formatTimeShort(millis: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
}
