package com.example.service

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.example.data.local.PendingAlertEntity
import com.example.data.local.ProtectionPreferencesStore
import com.example.data.local.ScamShieldDatabase
import com.example.data.remote.ScamShieldRepository
import com.example.domain.AlertEventType
import com.example.domain.PhoneNormalizer
import com.example.domain.RiskLevel
import com.example.domain.ScamAnalyzer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ScamCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val rawNumber = callDetails.handle?.schemeSpecificPart.orEmpty()
        if (rawNumber.isBlank()) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        serviceScope.launch {
            try {
                val appContext = applicationContext
                val db = ScamShieldDatabase.getInstance(appContext)
                val prefs = ProtectionPreferencesStore(appContext).getCurrentConfig()

                val normalized = PhoneNormalizer.normalize(rawNumber)
                val cachedMatch = db.blacklistCacheDao().findByNormalizedPhone(normalized)?.toDomain()
                val scanResult = ScamAnalyzer.analyzePhoneNumber(rawNumber, cachedMatch)

                val shouldAutoBlock = prefs.autoBlockCalls && (
                    scanResult.riskLevel == RiskLevel.DANGER ||
                        (cachedMatch != null && cachedMatch.reportCount >= prefs.blockThreshold)
                    )

                val response = CallResponse.Builder()
                    .setDisallowCall(shouldAutoBlock)
                    .setRejectCall(shouldAutoBlock)
                    .setSkipCallLog(false)
                    .setSkipNotification(shouldAutoBlock)
                    .build()

                respondToCall(callDetails, response)

                if (scanResult.riskLevel != RiskLevel.SAFE) {
                    val eventType = if (shouldAutoBlock) {
                        AlertEventType.CALL_BLOCKED
                    } else {
                        AlertEventType.CALL_ALERT
                    }
                    val summary = scanResult.reasons.firstOrNull()
                        ?: "Số điện thoại xuất hiện trong danh sách đen cộng đồng."

                    ScamNotificationHelper.postScamAlertNotification(
                        context = appContext,
                        phoneDisplay = scanResult.displayPhone,
                        eventType = eventType,
                        riskLevel = scanResult.riskLevel,
                        category = scanResult.category,
                        reasonSummary = summary
                    )

                    val uid = Firebase.auth.currentUser?.uid
                    var syncedToCloud = false
                    if (!uid.isNullOrBlank()) {
                        val repo = ScamShieldRepository(appContext)
                        syncedToCloud = repo.logAlertEvent(
                            userId = uid,
                            phoneNumber = scanResult.displayPhone,
                            eventType = eventType,
                            riskLevel = scanResult.riskLevel,
                            riskScore = scanResult.riskScore,
                            category = scanResult.category,
                            reasonSummary = summary
                        ).isSuccess
                    }

                    if (!syncedToCloud) {
                        db.pendingAlertDao().insert(
                            PendingAlertEntity(
                                phoneNumber = scanResult.displayPhone,
                                eventType = eventType.name,
                                riskLevel = scanResult.riskLevel.name,
                                riskScore = scanResult.riskScore,
                                category = scanResult.category.name,
                                reasonSummary = summary,
                                messageSnippet = null
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error screening incoming call", e)
                respondToCall(callDetails, CallResponse.Builder().build())
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private companion object {
        const val TAG = "ScamCallScreening"
    }
}
