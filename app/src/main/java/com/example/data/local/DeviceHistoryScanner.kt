package com.example.data.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceCallLogItem(
    val id: String,
    val rawNumber: String,
    val contactName: String?,
    val callType: Int,
    val callTypeLabelVi: String,
    val timestampMillis: Long,
    val durationSeconds: Long
)

data class DeviceSmsItem(
    val id: String,
    val sender: String,
    val body: String,
    val timestampMillis: Long
)

object DeviceHistoryScanner {

    private const val TAG = "DeviceHistoryScanner"

    fun hasCallLogPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED

    fun hasPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    fun hasReadSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun readRecentCallLogs(
        context: Context,
        limit: Int = 60
    ): List<DeviceCallLogItem> = withContext(Dispatchers.IO) {
        if (!hasCallLogPermission(context)) return@withContext emptyList()

        val results = mutableListOf<DeviceCallLogItem>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val numberIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && results.size < limit) {
                    val number = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty() else ""
                    if (number.isBlank()) continue
                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else results.size.toString()
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } else null
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    val duration = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L

                    results.add(
                        DeviceCallLogItem(
                            id = "call_$id",
                            rawNumber = number,
                            contactName = name,
                            callType = type,
                            callTypeLabelVi = mapCallTypeLabel(type),
                            timestampMillis = date,
                            durationSeconds = duration
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "READ_CALL_LOG permission denied during scan", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading device call logs", e)
        }
        results
    }

    suspend fun readRecentSmsInbox(
        context: Context,
        limit: Int = 60
    ): List<DeviceSmsItem> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission(context)) return@withContext emptyList()

        val results = mutableListOf<DeviceSmsItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

                while (cursor.moveToNext() && results.size < limit) {
                    val sender = if (addressIdx >= 0) cursor.getString(addressIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    if (body.isBlank()) continue
                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else results.size.toString()
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()

                    results.add(
                        DeviceSmsItem(
                            id = "sms_$id",
                            sender = sender,
                            body = body,
                            timestampMillis = date
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "READ_SMS permission denied during scan", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading device SMS inbox", e)
        }
        results
    }

    private fun mapCallTypeLabel(type: Int): String = when (type) {
        CallLog.Calls.INCOMING_TYPE -> "Cuộc gọi đến"
        CallLog.Calls.OUTGOING_TYPE -> "Cuộc gọi đi"
        CallLog.Calls.MISSED_TYPE -> "Cuộc gọi nhỡ"
        CallLog.Calls.REJECTED_TYPE -> "Đã từ chối"
        CallLog.Calls.BLOCKED_TYPE -> "Đã chặn"
        else -> "Cuộc gọi"
    }
}
