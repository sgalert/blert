package com.example.telegramalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class TelegramAlarmListenerService : NotificationListenerService() {

    companion object {
        const val CHANNEL_ID = "telegram_alarm_channel"
        const val ALARM_NOTIFICATION_ID = 1002

        private val TELEGRAM_PACKAGES = setOf(
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "org.telegram.plus",
            "org.thunderdog.challegram"
        )
    }

    private var lastTrigger = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in TELEGRAM_PACKAGES) return

        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val target = prefs.getString("chat_name", "")?.trim().orEmpty()
        if (target.isEmpty()) return

        val names = target.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        val extras = sbn.notification.extras
        val fields = mutableListOf<String>()

        extras.getCharSequence(Notification.EXTRA_TITLE)?.let { fields.add(it.toString()) }
        extras.getCharSequence(Notification.EXTRA_TEXT)?.let { fields.add(it.toString()) }
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let { fields.add(it.toString()) }
        extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.let { fields.add(it.toString()) }
        extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.let { fields.add(it.toString()) }

        if (Build.VERSION.SDK_INT >= 24) {
            val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            messages?.forEach { msg ->
                if (msg is android.os.Bundle) {
                    msg.getCharSequence("text")?.let { fields.add(it.toString()) }
                }
            }
        }

        val haystack = fields.joinToString(" ")
        val matched = names.any { haystack.contains(it, ignoreCase = true) }
        if (!matched) return

        val now = System.currentTimeMillis()
        if (now - lastTrigger < 5000) return
        lastTrigger = now

        val chatLabel = names.firstOrNull { haystack.contains(it, ignoreCase = true) } ?: target
        val messageText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""

        triggerAlarm(chatLabel, messageText)
    }

    private fun triggerAlarm(chat: String, message: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nm = getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Telegram Alarm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alarm for a Telegram chat"
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(this, AlarmActivity::class.java).apply {
            putExtra("chat", chat)
            putExtra("message", message)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        val pi = PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Telegram alarm: $chat")
            .setContentText(message)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .build()

        nm.notify(ALARM_NOTIFICATION_ID, notification)
    }
}
