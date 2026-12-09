package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DeviceCallLogItem
import com.example.data.local.DeviceSmsItem
import com.example.data.local.LocalProtectionConfig
import com.example.data.remote.ScamShieldRepository
import com.example.domain.AlertEventType
import com.example.domain.AlertHistoryEvent
import com.example.domain.CommunityScamReport
import com.example.domain.DeviceScanSource
import com.example.domain.DeviceScanSummary
import com.example.domain.RiskLevel
import com.example.domain.ScamCategory
import com.example.domain.ScanResult
import com.example.domain.UiState
import com.example.domain.UserProtectionProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ScamShieldViewModel(
    private val repository: ScamShieldRepository,
    val currentUserId: String
) : ViewModel() {

    private var initialCommunitySnapshotLoaded = false
    private val knownCommunityIds = mutableSetOf<String>()

    private val _newCommunityDangerEvent = MutableSharedFlow<CommunityScamReport>(extraBufferCapacity = 4)
    val newCommunityDangerEvent: SharedFlow<CommunityScamReport> = _newCommunityDangerEvent.asSharedFlow()

    private val _instantScanAlertEvent = MutableSharedFlow<ScanResult>(extraBufferCapacity = 4)
    val instantScanAlertEvent: SharedFlow<ScanResult> = _instantScanAlertEvent.asSharedFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _latestScanResult = MutableStateFlow<ScanResult?>(null)
    val latestScanResult: StateFlow<ScanResult?> = _latestScanResult.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _deviceScanSummary = MutableStateFlow<DeviceScanSummary?>(null)
    val deviceScanSummary: StateFlow<DeviceScanSummary?> = _deviceScanSummary.asStateFlow()

    private val _isDeviceScanning = MutableStateFlow(false)
    val isDeviceScanning: StateFlow<Boolean> = _isDeviceScanning.asStateFlow()

    private val loggedDeviceThreatKeys = mutableSetOf<String>()

    private val _isSubmittingReport = MutableStateFlow(false)
    val isSubmittingReport: StateFlow<Boolean> = _isSubmittingReport.asStateFlow()

    val localConfig: StateFlow<LocalProtectionConfig> = repository.localConfigFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LocalProtectionConfig()
        )

    val communityReportsState: StateFlow<UiState<List<CommunityScamReport>>> =
        repository.observeCommunityReports()
            .onEach { reports ->
                if (!initialCommunitySnapshotLoaded) {
                    knownCommunityIds.addAll(reports.map { it.id })
                    initialCommunitySnapshotLoaded = true
                } else {
                    val freshDanger = reports.firstOrNull {
                        it.id !in knownCommunityIds &&
                            it.reporterId != currentUserId &&
                            it.riskLevelEnum == RiskLevel.DANGER
                    }
                    knownCommunityIds.addAll(reports.map { it.id })
                    if (freshDanger != null && localConfig.value.communityAlertsEnabled) {
                        _newCommunityDangerEvent.tryEmit(freshDanger)
                    }
                }
            }
            .map<List<CommunityScamReport>, UiState<List<CommunityScamReport>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing community reports", rootError)
                emit(UiState.Error(rootError.message ?: "Không thể đồng bộ danh sách đen cộng đồng"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val alertHistoryState: StateFlow<UiState<List<AlertHistoryEvent>>> =
        repository.observeAlertHistory(currentUserId)
            .map<List<AlertHistoryEvent>, UiState<List<AlertHistoryEvent>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing alert history", rootError)
                emit(UiState.Error(rootError.message ?: "Không thể tải lịch sử cảnh báo"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProtectionProfile>> =
        repository.observeProtectionProfile(currentUserId)
            .map<UserProtectionProfile, UiState<UserProtectionProfile>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing protection profile", rootError)
                emit(UiState.Error(rootError.message ?: "Không thể tải cài đặt bảo vệ"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.ensureProtectionProfile(currentUserId)
            repository.flushPendingLocalAlerts(currentUserId)
        }
    }

    fun clearScanResult() {
        _latestScanResult.value = null
    }

    fun scanDeviceCallsAndSms(
        calls: List<DeviceCallLogItem>,
        smsList: List<DeviceSmsItem>,
        silentIfEmpty: Boolean = false
    ) {
        viewModelScope.launch {
            _isDeviceScanning.value = true
            try {
                val liveReports = (communityReportsState.value as? UiState.Success)?.data.orEmpty()
                val summary = repository.analyzeDeviceHistory(
                    calls = calls,
                    smsList = smsList,
                    liveReports = liveReports
                )
                _deviceScanSummary.value = summary

                val threats = summary.items.filter { it.scanResult.riskLevel != RiskLevel.SAFE }
                val existingHistory = (alertHistoryState.value as? UiState.Success)?.data.orEmpty()
                val existingSignatures = existingHistory.map {
                    "${it.phoneNumber}|${it.eventType}|${it.messageSnippet.orEmpty().take(40)}"
                }.toSet()

                var topNewThreat: ScanResult? = null
                for (item in threats.take(10)) {
                    val eventType = if (item.source == DeviceScanSource.SMS_INBOX) {
                        AlertEventType.SMS_ALERT
                    } else {
                        AlertEventType.CALL_ALERT
                    }
                    val snippet = item.scanResult.messageSnippet.orEmpty().take(40)
                    val signature = "${item.displayPhone}|${eventType.name}|$snippet"
                    if (signature !in existingSignatures && loggedDeviceThreatKeys.add(signature)) {
                        if (topNewThreat == null) {
                            topNewThreat = item.scanResult
                        }
                        repository.logAlertEvent(
                            userId = currentUserId,
                            phoneNumber = item.displayPhone,
                            eventType = eventType,
                            riskLevel = item.scanResult.riskLevel,
                            riskScore = item.scanResult.riskScore,
                            category = item.scanResult.category,
                            reasonSummary = item.scanResult.reasons.joinToString(" • ").take(490),
                            messageSnippet = item.scanResult.messageSnippet
                        )
                    }
                }

                if (topNewThreat != null) {
                    _instantScanAlertEvent.tryEmit(topNewThreat)
                }

                val total = summary.totalCallsScanned + summary.totalSmsScanned
                if (total > 0) {
                    val threatCount = summary.dangerCount + summary.suspiciousCount
                    val msg = if (threatCount > 0) {
                        "Đã quét ${summary.totalCallsScanned} cuộc gọi & ${summary.totalSmsScanned} SMS — phát hiện $threatCount mục lừa đảo/nghi ngờ!"
                    } else {
                        "Đã quét ${summary.totalCallsScanned} cuộc gọi & ${summary.totalSmsScanned} SMS — tất cả đều an toàn."
                    }
                    _snackbarMessage.tryEmit(msg)
                } else if (!silentIfEmpty) {
                    _snackbarMessage.tryEmit("Không tìm thấy cuộc gọi hoặc tin nhắn nào trên thiết bị.")
                }
            } finally {
                _isDeviceScanning.value = false
            }
        }
    }

    fun scanPhoneNumber(rawPhone: String) {
        if (rawPhone.isBlank()) {
            _snackbarMessage.tryEmit("Vui lòng nhập số điện thoại cần kiểm tra.")
            return
        }
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val liveReports = (communityReportsState.value as? UiState.Success)?.data.orEmpty()
                val result = repository.scanPhoneRealTime(rawPhone, liveReports)
                _latestScanResult.value = result
                if (result.riskLevel != RiskLevel.SAFE) {
                    _instantScanAlertEvent.tryEmit(result)
                    repository.logAlertEvent(
                        userId = currentUserId,
                        phoneNumber = result.displayPhone,
                        eventType = AlertEventType.CALL_ALERT,
                        riskLevel = result.riskLevel,
                        riskScore = result.riskScore,
                        category = result.category,
                        reasonSummary = result.reasons.firstOrNull()
                            ?: "Phát hiện số điện thoại nằm trong danh sách đen."
                    )
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun scanSmsMessage(rawSender: String, messageBody: String) {
        if (messageBody.isBlank()) {
            _snackbarMessage.tryEmit("Vui lòng nhập hoặc dán nội dung tin nhắn cần quét.")
            return
        }
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val liveReports = (communityReportsState.value as? UiState.Success)?.data.orEmpty()
                val result = repository.scanSmsRealTime(rawSender, messageBody, liveReports)
                _latestScanResult.value = result
                if (result.riskLevel != RiskLevel.SAFE) {
                    _instantScanAlertEvent.tryEmit(result)
                    repository.logAlertEvent(
                        userId = currentUserId,
                        phoneNumber = result.displayPhone,
                        eventType = AlertEventType.SMS_ALERT,
                        riskLevel = result.riskLevel,
                        riskScore = result.riskScore,
                        category = result.category,
                        reasonSummary = result.reasons.joinToString(" • ").take(490),
                        messageSnippet = result.messageSnippet
                    )
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun submitCommunityReport(
        rawPhone: String,
        category: ScamCategory,
        riskLevel: RiskLevel,
        description: String,
        sampleMessage: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmittingReport.value = true
            val result = repository.submitCommunityReport(
                rawPhone = rawPhone,
                category = category,
                riskLevel = riskLevel,
                description = description,
                sampleMessage = sampleMessage
            )
            _isSubmittingReport.value = false
            result.onSuccess { createdNew ->
                _snackbarMessage.tryEmit(
                    if (createdNew) {
                        "Đã thêm số nghi ngờ vào danh sách đen cộng đồng!"
                    } else {
                        "Số này đã có trong danh sách đen — đã tăng +1 lượt xác nhận cộng đồng!"
                    }
                )
                onSuccess()
            }.onFailure { error ->
                _snackbarMessage.tryEmit(error.message ?: "Không thể gửi báo cáo. Vui lòng thử lại.")
            }
        }
    }

    fun confirmCommunityReport(report: CommunityScamReport) {
        viewModelScope.launch {
            repository.confirmCommunityReport(report)
                .onSuccess {
                    _snackbarMessage.tryEmit("Đã xác nhận (+1) cảnh báo cho số ${report.displayPhone}")
                }
                .onFailure { error ->
                    _snackbarMessage.tryEmit(error.message ?: "Không thể xác nhận báo cáo.")
                }
        }
    }

    fun deleteCommunityReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteCommunityReport(reportId)
                .onSuccess {
                    _snackbarMessage.tryEmit("Đã xóa báo cáo của bạn khỏi danh sách cộng đồng.")
                }
                .onFailure { error ->
                    _snackbarMessage.tryEmit(error.message ?: "Không thể xóa báo cáo.")
                }
        }
    }

    fun acknowledgeAlert(eventId: String) {
        viewModelScope.launch {
            repository.acknowledgeAlertEvent(currentUserId, eventId)
        }
    }

    fun deleteAlert(eventId: String) {
        viewModelScope.launch {
            repository.deleteAlertEvent(currentUserId, eventId)
                .onSuccess {
                    _snackbarMessage.tryEmit("Đã xóa mục khỏi lịch sử cảnh báo.")
                }
                .onFailure { error ->
                    _snackbarMessage.tryEmit(error.message ?: "Không thể xóa lịch sử.")
                }
        }
    }

    fun updateProtectionSettings(
        autoBlockCalls: Boolean,
        smsScanEnabled: Boolean,
        communityAlertsEnabled: Boolean,
        blockThreshold: Long
    ) {
        viewModelScope.launch {
            repository.updateProtectionSettings(
                userId = currentUserId,
                autoBlockCalls = autoBlockCalls,
                smsScanEnabled = smsScanEnabled,
                communityAlertsEnabled = communityAlertsEnabled,
                blockThreshold = blockThreshold
            ).onFailure { error ->
                _snackbarMessage.tryEmit(error.message ?: "Không thể lưu cài đặt bảo vệ.")
            }
        }
    }

    private companion object {
        const val TAG = "ScamShieldVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
