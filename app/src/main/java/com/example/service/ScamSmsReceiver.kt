package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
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
import kotlinx.coroutines.launch

class ScamSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.firstOrNull()?.originatingAddress.orEmpty()
        val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }
        if (fullBody.isBlank()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = ProtectionPreferencesStore(appContext).getCurrentConfig()
                if (!prefs.smsScanEnabled) return@launch

                val db = ScamShieldDatabase.getInstance(appContext)
                val normalized = PhoneNormalizer.normalize(sender)
                val cachedMatch = if (normalized.isNotEmpty()) {
                    db.blacklistCacheDao().findByNormalizedPhone(normalized)?.toDomain()
                } else {
                    null
                }

                val scanResult = ScamAnalyzer.analyzeSms(
                    rawSender = sender,
                    messageBody = fullBody,
                    cachedRecord = cachedMatch
                )

                if (scanResult.riskLevel != RiskLevel.SAFE) {
                    val summary = scanResult.reasons.joinToString(separator = " • ").take(490)
                    ScamNotificationHelper.postScamAlertNotification(
                        context = appContext,
                        phoneDisplay = scanResult.displayPhone,
                        eventType = AlertEventType.SMS_ALERT,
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
                            eventType = AlertEventType.SMS_ALERT,
                            riskLevel = scanResult.riskLevel,
                            riskScore = scanResult.riskScore,
                            category = scanResult.category,
                            reasonSummary = summary,
                            messageSnippet = scanResult.messageSnippet
                        ).isSuccess
                    }

                    if (!syncedToCloud) {
                        db.pendingAlertDao().insert(
                            PendingAlertEntity(
                                phoneNumber = scanResult.displayPhone,
                                eventType = AlertEventType.SMS_ALERT.name,
                                riskLevel = scanResult.riskLevel.name,
                                riskScore = scanResult.riskScore,
                                category = scanResult.category.name,
                                reasonSummary = summary,
                                messageSnippet = scanResult.messageSnippet
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to scan incoming SMS", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ScamSmsReceiver"
    }
}
