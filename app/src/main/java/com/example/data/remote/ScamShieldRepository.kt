package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.BlacklistCacheDao
import com.example.data.local.BlacklistCacheEntity
import com.example.data.local.DeviceCallLogItem
import com.example.data.local.DeviceSmsItem
import com.example.data.local.LocalProtectionConfig
import com.example.data.local.PendingAlertDao
import com.example.data.local.ProtectionPreferencesStore
import com.example.data.local.ScamShieldDatabase
import com.example.domain.AlertEventType
import com.example.domain.AlertHistoryEvent
import com.example.domain.CachedBlacklistRecord
import com.example.domain.CommunityScamReport
import com.example.domain.DeviceScanItem
import com.example.domain.DeviceScanSource
import com.example.domain.DeviceScanSummary
import com.example.domain.PhoneNormalizer
import com.example.domain.RiskLevel
import com.example.domain.ScamAnalyzer
import com.example.domain.ScamCategory
import com.example.domain.ScanResult
import com.example.domain.UserProtectionProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await

class ScamShieldRepository(
    private val db: FirebaseFirestore,
    private val blacklistCacheDao: BlacklistCacheDao,
    private val pendingAlertDao: PendingAlertDao,
    private val preferencesStore: ProtectionPreferencesStore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        blacklistCacheDao = ScamShieldDatabase.getInstance(context.applicationContext).blacklistCacheDao(),
        pendingAlertDao = ScamShieldDatabase.getInstance(context.applicationContext).pendingAlertDao(),
        preferencesStore = ProtectionPreferencesStore(context.applicationContext)
    )

    val localConfigFlow: Flow<LocalProtectionConfig> = preferencesStore.configFlow

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Vui lòng đăng nhập bằng Google trước khi truy cập cơ sở dữ liệu.")
    }

    /**
     * Real-time community scam blacklist stream.
     * Query explicitly filters visibility == "community" to align 1:1 with firestore.rules.
     * Every snapshot automatically updates the local Room cache for instant background Call/SMS scanning.
     */
    fun observeCommunityReports(): Flow<List<CommunityScamReport>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_COMMUNITY_REPORTS
        emitAll(
            db.collection(COLLECTION_COMMUNITY_REPORTS)
                .whereEqualTo("visibility", "community")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityScamReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .onEach { reports ->
                    val entities = reports.map { report ->
                        BlacklistCacheEntity(
                            normalizedPhone = report.normalizedPhone,
                            displayPhone = report.displayPhone,
                            category = report.category,
                            riskLevel = report.riskLevel,
                            description = report.description,
                            reportCount = report.reportCount,
                            updatedAtMillis = (report.updatedAt ?: report.createdAt)?.toDate()?.time
                                ?: System.currentTimeMillis()
                        )
                    }
                    blacklistCacheDao.replaceAll(entities)
                    preferencesStore.recordSyncMetadata(syncedCount = entities.size)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Real-time private user alert & blocked call history stream under /users/{userId}/alert_history.
     */
    fun observeAlertHistory(userId: String): Flow<List<AlertHistoryEvent>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Phiên đăng nhập đã thay đổi." }
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERT_HISTORY"
        emitAll(
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_ALERT_HISTORY)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AlertHistoryEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Real-time user protection profile stream under /users/{userId}.
     */
    fun observeProtectionProfile(userId: String): Flow<UserProtectionProfile> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Phiên đăng nhập đã thay đổi." }
        val path = "$COLLECTION_USERS/$userId"
        emitAll(
            db.collection(COLLECTION_USERS)
                .document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProtectionProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserProtectionProfile(id = userId, userId = userId)
                    } else {
                        UserProtectionProfile(id = userId, userId = userId)
                    }
                }
                .onEach { profile ->
                    preferencesStore.mirrorProfileSettings(
                        autoBlockCalls = profile.autoBlockCalls,
                        smsScanEnabled = profile.smsScanEnabled,
                        communityAlertsEnabled = profile.communityAlertsEnabled,
                        blockThreshold = profile.blockThreshold.toInt().coerceIn(1, 50)
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProtectionProfile(userId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Từ chối ghi chéo tài khoản." }
            val docRef = db.collection(COLLECTION_USERS).document(userId)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "autoBlockCalls" to true,
                    "smsScanEnabled" to true,
                    "communityAlertsEnabled" to true,
                    "blockThreshold" to 2L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProtectionSettings(
        userId: String,
        autoBlockCalls: Boolean,
        smsScanEnabled: Boolean,
        communityAlertsEnabled: Boolean,
        blockThreshold: Long
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Từ chối ghi chéo tài khoản." }
            val safeThreshold = blockThreshold.coerceIn(1L, 50L)
            val docRef = db.collection(COLLECTION_USERS).document(userId)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "autoBlockCalls" to autoBlockCalls,
                        "smsScanEnabled" to smsScanEnabled,
                        "communityAlertsEnabled" to communityAlertsEnabled,
                        "blockThreshold" to safeThreshold,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "autoBlockCalls" to autoBlockCalls,
                        "smsScanEnabled" to smsScanEnabled,
                        "communityAlertsEnabled" to communityAlertsEnabled,
                        "blockThreshold" to safeThreshold,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            preferencesStore.mirrorProfileSettings(
                autoBlockCalls = autoBlockCalls,
                smsScanEnabled = smsScanEnabled,
                communityAlertsEnabled = communityAlertsEnabled,
                blockThreshold = safeThreshold.toInt()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Reports a suspicious phone number to the shared community blacklist.
     * If already present, increments its community reportCount (+1) safely per Tier 2 rules.
     */
    suspend fun submitCommunityReport(
        rawPhone: String,
        category: ScamCategory,
        riskLevel: RiskLevel,
        description: String,
        sampleMessage: String?
    ): Result<Boolean> {
        val normalizedPhone = PhoneNormalizer.normalize(rawPhone)
        val docId = PhoneNormalizer.toDocumentId(rawPhone)
        val path = "$COLLECTION_COMMUNITY_REPORTS/$docId"
        return try {
            val uid = requireUserId()
            require(PhoneNormalizer.isValidPhone(rawPhone) && docId.isNotBlank()) {
                "Số điện thoại không hợp lệ (cần từ 6 đến 16 chữ số)."
            }
            val cleanDesc = description.trim().take(500)
            require(cleanDesc.isNotEmpty()) { "Vui lòng nhập mô tả ngắn hành vi lừa đảo." }
            val cleanSample = sampleMessage?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val safeRisk = if (riskLevel == RiskLevel.SAFE) RiskLevel.SUSPICIOUS else riskLevel
            val displayPhone = PhoneNormalizer.formatForDisplay(rawPhone).take(28)

            val docRef = db.collection(COLLECTION_COMMUNITY_REPORTS).document(docId)
            val existing = docRef.get().await()

            if (existing.exists()) {
                val existingRisk = existing.getString("riskLevel") ?: RiskLevel.SUSPICIOUS.name
                val existingCount = existing.getLong("reportCount") ?: 1L
                val escalatedRisk = if (
                    existingRisk == RiskLevel.DANGER.name ||
                    safeRisk == RiskLevel.DANGER ||
                    existingCount + 1L >= 3L
                ) {
                    RiskLevel.DANGER.name
                } else {
                    RiskLevel.SUSPICIOUS.name
                }
                docRef.update(
                    mapOf(
                        "reportCount" to FieldValue.increment(1L),
                        "riskLevel" to escalatedRisk,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(false) // false = confirmed existing community entry
            } else {
                val payload = linkedMapOf<String, Any?>(
                    "reporterId" to uid,
                    "normalizedPhone" to normalizedPhone,
                    "displayPhone" to displayPhone,
                    "category" to category.name,
                    "riskLevel" to safeRisk.name,
                    "description" to cleanDesc,
                    "sampleMessage" to cleanSample,
                    "reportCount" to 1L,
                    "visibility" to "community",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(true) // true = newly created community entry
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmCommunityReport(report: CommunityScamReport): Result<Unit> {
        val docId = report.id
        val path = "$COLLECTION_COMMUNITY_REPORTS/$docId"
        return try {
            requireUserId()
            require(docId.isNotBlank()) { "Mã báo cáo không hợp lệ." }
            val escalatedRisk = if (report.riskLevelEnum == RiskLevel.DANGER || report.reportCount + 1L >= 3L) {
                RiskLevel.DANGER.name
            } else {
                RiskLevel.SUSPICIOUS.name
            }
            db.collection(COLLECTION_COMMUNITY_REPORTS)
                .document(docId)
                .update(
                    mapOf(
                        "reportCount" to FieldValue.increment(1L),
                        "riskLevel" to escalatedRisk,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommunityReport(reportId: String): Result<Unit> {
        val path = "$COLLECTION_COMMUNITY_REPORTS/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank()) { "Mã báo cáo không hợp lệ." }
            db.collection(COLLECTION_COMMUNITY_REPORTS).document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun logAlertEvent(
        userId: String,
        phoneNumber: String,
        eventType: AlertEventType,
        riskLevel: RiskLevel,
        riskScore: Int,
        category: ScamCategory,
        reasonSummary: String,
        messageSnippet: String? = null
    ): Result<Unit> {
        var path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERT_HISTORY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Từ chối ghi chéo tài khoản." }
            val docRef = db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_ALERT_HISTORY)
                .document()
            path = docRef.path

            val safePhone = phoneNumber.trim().take(28).ifEmpty { "Ẩn danh" }.let {
                if (it.length < 3) "Ẩn danh" else it
            }
            val safeReason = reasonSummary.trim().take(500).ifEmpty { "Phát hiện dấu hiệu lừa đảo" }
            val safeSnippet = messageSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            val payload = linkedMapOf<String, Any?>(
                "userId" to uid,
                "phoneNumber" to safePhone,
                "eventType" to eventType.name,
                "riskLevel" to riskLevel.name,
                "riskScore" to riskScore.coerceIn(0, 100).toLong(),
                "category" to category.name,
                "reasonSummary" to safeReason,
                "messageSnippet" to safeSnippet,
                "acknowledged" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeAlertEvent(userId: String, eventId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERT_HISTORY/$eventId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Từ chối ghi chéo tài khoản." }
            require(eventId.isNotBlank()) { "Mã lịch sử không hợp lệ." }
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_ALERT_HISTORY)
                .document(eventId)
                .update(
                    mapOf(
                        "acknowledged" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlertEvent(userId: String, eventId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERT_HISTORY/$eventId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Từ chối xóa chéo tài khoản." }
            require(eventId.isNotBlank()) { "Mã lịch sử không hợp lệ." }
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_ALERT_HISTORY)
                .document(eventId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Flushes background Call/SMS alerts cached locally by CallScreeningService / SmsReceiver
     * into the authenticated user's Firestore history subcollection.
     */
    suspend fun flushPendingLocalAlerts(userId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (uid != userId) return
        val pending = pendingAlertDao.getAllPending()
        for (item in pending) {
            val result = logAlertEvent(
                userId = userId,
                phoneNumber = item.phoneNumber,
                eventType = AlertEventType.fromRaw(item.eventType),
                riskLevel = RiskLevel.fromRaw(item.riskLevel),
                riskScore = item.riskScore,
                category = ScamCategory.fromRaw(item.category),
                reasonSummary = item.reasonSummary,
                messageSnippet = item.messageSnippet
            )
            if (result.isSuccess) {
                pendingAlertDao.deleteById(item.localId)
            }
        }
    }

    suspend fun scanPhoneRealTime(rawPhone: String, liveReports: List<CommunityScamReport>): ScanResult {
        val normalized = PhoneNormalizer.normalize(rawPhone)
        val liveMatch = liveReports.firstOrNull { it.normalizedPhone == normalized }
        val cachedRecord: CachedBlacklistRecord? = if (liveMatch != null) {
            CachedBlacklistRecord(
                normalizedPhone = liveMatch.normalizedPhone,
                displayPhone = liveMatch.displayPhone,
                category = liveMatch.categoryEnum,
                riskLevel = liveMatch.riskLevelEnum,
                description = liveMatch.description,
                reportCount = liveMatch.reportCount
            )
        } else {
            blacklistCacheDao.findByNormalizedPhone(normalized)?.toDomain()
        }
        return ScamAnalyzer.analyzePhoneNumber(rawPhone, cachedRecord)
    }

    suspend fun scanSmsRealTime(
        rawSender: String,
        messageBody: String,
        liveReports: List<CommunityScamReport>
    ): ScanResult {
        val normalized = PhoneNormalizer.normalize(rawSender)
        val liveMatch = if (normalized.isNotEmpty()) {
            liveReports.firstOrNull { it.normalizedPhone == normalized }
        } else null
        val cachedRecord: CachedBlacklistRecord? = when {
            liveMatch != null -> CachedBlacklistRecord(
                normalizedPhone = liveMatch.normalizedPhone,
                displayPhone = liveMatch.displayPhone,
                category = liveMatch.categoryEnum,
                riskLevel = liveMatch.riskLevelEnum,
                description = liveMatch.description,
                reportCount = liveMatch.reportCount
            )
            normalized.isNotEmpty() -> blacklistCacheDao.findByNormalizedPhone(normalized)?.toDomain()
            else -> null
        }
        return ScamAnalyzer.analyzeSms(rawSender, messageBody, cachedRecord)
    }

    suspend fun analyzeDeviceHistory(
        calls: List<DeviceCallLogItem>,
        smsList: List<DeviceSmsItem>,
        liveReports: List<CommunityScamReport>
    ): DeviceScanSummary {
        val lookup = HashMap<String, CachedBlacklistRecord>(liveReports.size)
        for (report in liveReports) {
            lookup[report.normalizedPhone] = CachedBlacklistRecord(
                normalizedPhone = report.normalizedPhone,
                displayPhone = report.displayPhone,
                category = report.categoryEnum,
                riskLevel = report.riskLevelEnum,
                description = report.description,
                reportCount = report.reportCount
            )
        }

        val scannedItems = mutableListOf<DeviceScanItem>()

        for (call in calls) {
            val normalized = PhoneNormalizer.normalize(call.rawNumber)
            val record = lookup[normalized]
                ?: blacklistCacheDao.findByNormalizedPhone(normalized)?.toDomain()
            val result = ScamAnalyzer.analyzeCallLogEntry(
                rawPhone = call.rawNumber,
                contactName = call.contactName,
                callTypeLabel = call.callTypeLabelVi,
                cachedRecord = record
            )
            scannedItems.add(
                DeviceScanItem(
                    id = call.id,
                    source = DeviceScanSource.CALL_LOG,
                    displayPhone = result.displayPhone,
                    normalizedPhone = result.normalizedPhone,
                    contactName = call.contactName,
                    callDirectionLabel = call.callTypeLabelVi,
                    messageBody = null,
                    timestampMillis = call.timestampMillis,
                    scanResult = result
                )
            )
        }

        for (sms in smsList) {
            val normalized = PhoneNormalizer.normalize(sms.sender)
            val record = if (normalized.isNotEmpty()) {
                lookup[normalized] ?: blacklistCacheDao.findByNormalizedPhone(normalized)?.toDomain()
            } else {
                null
            }
            val result = ScamAnalyzer.analyzeSms(
                rawSender = sms.sender,
                messageBody = sms.body,
                cachedRecord = record
            )
            scannedItems.add(
                DeviceScanItem(
                    id = sms.id,
                    source = DeviceScanSource.SMS_INBOX,
                    displayPhone = result.displayPhone,
                    normalizedPhone = result.normalizedPhone,
                    contactName = null,
                    callDirectionLabel = null,
                    messageBody = sms.body,
                    timestampMillis = sms.timestampMillis,
                    scanResult = result
                )
            )
        }

        val sorted = scannedItems.sortedWith(
            compareBy<DeviceScanItem> {
                when (it.scanResult.riskLevel) {
                    RiskLevel.DANGER -> 0
                    RiskLevel.SUSPICIOUS -> 1
                    RiskLevel.SAFE -> 2
                }
            }.thenByDescending { it.timestampMillis }
        )

        return DeviceScanSummary(
            totalCallsScanned = calls.size,
            totalSmsScanned = smsList.size,
            dangerCount = sorted.count { it.scanResult.riskLevel == RiskLevel.DANGER },
            suspiciousCount = sorted.count { it.scanResult.riskLevel == RiskLevel.SUSPICIOUS },
            safeCount = sorted.count { it.scanResult.riskLevel == RiskLevel.SAFE },
            items = sorted
        )
    }

    companion object {
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_ALERT_HISTORY = "alert_history"
        const val COLLECTION_COMMUNITY_REPORTS = "community_reports"
    }
}
