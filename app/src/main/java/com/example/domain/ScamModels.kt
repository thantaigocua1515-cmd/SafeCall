package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ScamCategory(val labelVi: String, val shortLabelVi: String) {
    IMPERSONATION("Giả danh cơ quan chức năng", "Giả danh cơ quan"),
    BANK_OTP("Giả mạo ngân hàng / OTP", "Ngân hàng & OTP"),
    PRIZE_SCAM("Trúng thưởng / Quà tặng ảo", "Trúng thưởng"),
    JOB_SCAM("Việc nhẹ lương cao / Chốt đơn", "Việc làm ảo"),
    LOAN_SHARK("Tín dụng đen / Đòi nợ", "Tín dụng đen"),
    SPAM_CALL("Cuộc gọi rác / Quấy rối", "Cuộc gọi rác"),
    PHISHING_SMS("Tin nhắn chứa link độc hại", "Link độc hại"),
    OTHER("Lừa đảo khác", "Khác");

    companion object {
        fun fromRaw(raw: String?): ScamCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class RiskLevel(val labelVi: String) {
    SAFE("An toàn"),
    SUSPICIOUS("Nghi ngờ"),
    DANGER("Nguy hiểm cao");

    companion object {
        fun fromRaw(raw: String?): RiskLevel =
            entries.firstOrNull { it.name == raw } ?: SUSPICIOUS
    }
}

enum class AlertEventType(val labelVi: String) {
    CALL_BLOCKED("Cuộc gọi đã chặn"),
    CALL_ALERT("Cảnh báo cuộc gọi"),
    SMS_ALERT("Cảnh báo tin nhắn");

    companion object {
        fun fromRaw(raw: String?): AlertEventType =
            entries.firstOrNull { it.name == raw } ?: CALL_ALERT
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProtectionProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val autoBlockCalls: Boolean = true,
    val smsScanEnabled: Boolean = true,
    val communityAlertsEnabled: Boolean = true,
    val blockThreshold: Long = 2L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityScamReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val normalizedPhone: String = "",
    val displayPhone: String = "",
    val category: String = ScamCategory.OTHER.name,
    val riskLevel: String = RiskLevel.SUSPICIOUS.name,
    val description: String = "",
    val sampleMessage: String? = null,
    val reportCount: Long = 1L,
    val visibility: String = "community",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ScamCategory get() = ScamCategory.fromRaw(category)
    val riskLevelEnum: RiskLevel get() = RiskLevel.fromRaw(riskLevel)
}

@Keep
@IgnoreExtraProperties
data class AlertHistoryEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneNumber: String = "",
    val eventType: String = AlertEventType.CALL_ALERT.name,
    val riskLevel: String = RiskLevel.SUSPICIOUS.name,
    val riskScore: Long = 0L,
    val category: String = ScamCategory.OTHER.name,
    val reasonSummary: String = "",
    val messageSnippet: String? = null,
    val acknowledged: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val eventTypeEnum: AlertEventType get() = AlertEventType.fromRaw(eventType)
    val riskLevelEnum: RiskLevel get() = RiskLevel.fromRaw(riskLevel)
    val categoryEnum: ScamCategory get() = ScamCategory.fromRaw(category)
}

data class ScanResult(
    val normalizedPhone: String,
    val displayPhone: String,
    val riskLevel: RiskLevel,
    val riskScore: Int,
    val category: ScamCategory,
    val reasons: List<String>,
    val communityReportCount: Long = 0L,
    val matchedCommunityDescription: String? = null,
    val isSmsScan: Boolean = false,
    val messageSnippet: String? = null,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

enum class DeviceScanSource(val labelVi: String) {
    CALL_LOG("Nhật ký cuộc gọi"),
    SMS_INBOX("Hộp thư SMS")
}

data class DeviceScanItem(
    val id: String,
    val source: DeviceScanSource,
    val displayPhone: String,
    val normalizedPhone: String,
    val contactName: String? = null,
    val callDirectionLabel: String? = null,
    val messageBody: String? = null,
    val timestampMillis: Long,
    val scanResult: ScanResult
)

data class DeviceScanSummary(
    val totalCallsScanned: Int,
    val totalSmsScanned: Int,
    val dangerCount: Int,
    val suspiciousCount: Int,
    val safeCount: Int,
    val items: List<DeviceScanItem>,
    val scannedAtMillis: Long = System.currentTimeMillis()
)
