package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CommunityScamReport
import com.example.domain.RiskLevel
import com.example.domain.ScamCategory
import com.example.domain.UiState
import com.example.ui.components.CategoryPill
import com.example.ui.components.RiskBadge
import com.example.ui.components.formatTimestampVi
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KhienSoThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    prefilledPhone: String?,
    onClearPrefill: () -> Unit,
    currentUserId: String,
    communityReportsState: UiState<List<CommunityScamReport>>,
    isSubmitting: Boolean,
    onSubmitReport: (
        phone: String,
        category: ScamCategory,
        riskLevel: RiskLevel,
        description: String,
        sampleMessage: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onConfirmReport: (CommunityScamReport) -> Unit,
    onDeleteMyReport: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(ScamCategory.IMPERSONATION) }
    var selectedRisk by rememberSaveable { mutableStateOf(RiskLevel.DANGER) }
    var descriptionInput by rememberSaveable { mutableStateOf("") }
    var sampleSmsInput by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(prefilledPhone) {
        if (!prefilledPhone.isNullOrBlank()) {
            phoneInput = prefilledPhone
            onClearPrefill()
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
            item(key = "report_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.report_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.report_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Minimalist Quick Report Form Card
            item(key = "report_form_card") {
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
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text(stringResource(R.string.report_phone_label)) },
                            placeholder = { Text("VD: 0912 345 678") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_phone_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.report_category_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ScamCategory.entries.forEach { category ->
                                    FilterChip(
                                        selected = selectedCategory == category,
                                        onClick = { selectedCategory = category },
                                        label = { Text(category.shortLabelVi) },
                                        modifier = Modifier.testTag("report_category_${category.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.report_risk_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = selectedRisk == RiskLevel.SUSPICIOUS,
                                    onClick = { selectedRisk = RiskLevel.SUSPICIOUS },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    modifier = Modifier.testTag("report_risk_suspicious")
                                ) {
                                    Text(RiskLevel.SUSPICIOUS.labelVi)
                                }
                                SegmentedButton(
                                    selected = selectedRisk == RiskLevel.DANGER,
                                    onClick = { selectedRisk = RiskLevel.DANGER },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    modifier = Modifier.testTag("report_risk_danger")
                                ) {
                                    Text(RiskLevel.DANGER.labelVi)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = descriptionInput,
                            onValueChange = { descriptionInput = it.take(500) },
                            label = { Text(stringResource(R.string.report_description_label)) },
                            placeholder = { Text(stringResource(R.string.report_description_hint)) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_description_input")
                        )

                        OutlinedTextField(
                            value = sampleSmsInput,
                            onValueChange = { sampleSmsInput = it.take(500) },
                            label = { Text(stringResource(R.string.report_sample_sms_label)) },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_sample_sms_input")
                        )

                        Button(
                            onClick = {
                                onSubmitReport(
                                    phoneInput,
                                    selectedCategory,
                                    selectedRisk,
                                    descriptionInput,
                                    sampleSmsInput.takeIf { it.isNotBlank() }
                                ) {
                                    phoneInput = ""
                                    descriptionInput = ""
                                    sampleSmsInput = ""
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("report_submit_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.report_submit_action),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Community Blacklist Feed Section
            item(key = "community_feed_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.report_community_feed_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Tìm số điện thoại hoặc mô tả trong cộng đồng...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("community_search_input")
                    )
                }
            }

            when (communityReportsState) {
                is UiState.Loading -> {
                    item(key = "community_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "community_error") {
                        Text(
                            text = communityReportsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                is UiState.Success -> {
                    val filtered = communityReportsState.data.filter { report ->
                        if (searchQuery.isBlank()) true
                        else {
                            val q = searchQuery.trim().lowercase()
                            report.displayPhone.lowercase().contains(q) ||
                                report.normalizedPhone.lowercase().contains(q) ||
                                report.description.lowercase().contains(q) ||
                                report.categoryEnum.labelVi.lowercase().contains(q)
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "community_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        "Chưa có báo cáo cộng đồng nào. Hãy là người đầu tiên đóng góp số điện thoại lừa đảo ở biểu mẫu phía trên!"
                                    } else {
                                        "Không tìm thấy số điện thoại phù hợp với từ khóa \"$searchQuery\"."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { report ->
                            CommunityReportCard(
                                report = report,
                                isOwner = report.reporterId == currentUserId,
                                onConfirm = { onConfirmReport(report) },
                                onDelete = { onDeleteMyReport(report.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityReportCard(
    report: CommunityScamReport,
    isOwner: Boolean,
    onConfirm: () -> Unit,
    onDelete: () -> Unit
) {
    val semantics = KhienSoThemeTokens.shieldColors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = report.displayPhone,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold
                )
                RiskBadge(riskLevel = report.riskLevelEnum)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryPill(category = report.categoryEnum)
                Surface(
                    color = semantics.dangerContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${report.reportCount} lượt báo cáo",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.onDangerContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = report.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!report.sampleMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "SMS mẫu: \"${report.sampleMessage}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimestampVi(report.updatedAt ?: report.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isOwner) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_my_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Xóa báo cáo của tôi",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("confirm_report_button")
                    ) {
                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.report_confirm_action))
                    }
                }
            }
        }
    }
}
