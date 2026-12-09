package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.AlertEventType
import com.example.domain.RiskLevel
import com.example.domain.ScamCategory

object ScamNotificationHelper {
    const val CHANNEL_SCAM_ALERTS = "khien_so_scam_alerts"
    const val CHANNEL_COMMUNITY_UPDATES = "khien_so_community_updates"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val alertChannel = NotificationChannel(
                CHANNEL_SCAM_ALERTS,
                context.getString(R.string.notif_channel_scam_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_scam_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 260, 120, 260)
            }

            val communityChannel = NotificationChannel(
                CHANNEL_COMMUNITY_UPDATES,
                context.getString(R.string.notif_channel_community_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_community_desc)
            }

            manager.createNotificationChannel(alertChannel)
            manager.createNotificationChannel(communityChannel)
        }
    }

    fun postScamAlertNotification(
        context: Context,
        phoneDisplay: String,
        eventType: AlertEventType,
        riskLevel: RiskLevel,
        category: ScamCategory,
        reasonSummary: String
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return

        val title = when (eventType) {
            AlertEventType.CALL_BLOCKED -> "Đã chặn cuộc gọi lừa đảo: $phoneDisplay"
            AlertEventType.CALL_ALERT -> "Cảnh báo cuộc gọi nghi ngờ: $phoneDisplay"
            AlertEventType.SMS_ALERT -> if (riskLevel == RiskLevel.DANGER) {
                "Cảnh báo SMS nguy hiểm từ $phoneDisplay"
            } else {
                "Tin nhắn có dấu hiệu nghi ngờ từ $phoneDisplay"
            }
        }

        val detailText = "[${category.shortLabelVi}] $reasonSummary"

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (phoneDisplay.hashCode() and 0x7FFF),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SCAM_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(detailText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notifId = ((System.currentTimeMillis() and 0x7FFFFFFF).toInt()).coerceAtLeast(1000)
        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun postCommunityBlacklistAlert(
        context: Context,
        phoneDisplay: String,
        category: ScamCategory,
        reportCount: Long
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return

        val title = "Cập nhật danh sách đen cộng đồng"
        val body = "Số $phoneDisplay vừa bị cảnh báo (${category.shortLabelVi}, $reportCount lượt báo cáo). Cơ sở dữ liệu đã tự động cập nhật."

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2048,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_COMMUNITY_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notifId = (phoneDisplay.hashCode() and 0x7FFF) + 50000
        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
