package com.beispiel.chathub

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class LMailNotificationListener : NotificationListenerService() {

    private val supportedApps = mapOf(
        "com.discord" to ("Discord" to "listen_discord"),
        "com.whatsapp" to ("WhatsApp" to "listen_whatsapp"),
        "org.thoughtcrime.securesms" to ("Signal" to "listen_signal"),
        "com.google.android.apps.messaging" to ("Messages" to "listen_messages"),
        "com.samsung.android.messaging" to ("Messages" to "listen_messages"),
        "com.google.android.gm" to ("Gmail" to "listen_gmail")
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        MessageStore.loadFromStorage(applicationContext)
        activeNotifications?.forEach { sbn -> processNotification(sbn) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        processNotification(sbn)
    }

    private fun processNotification(sbn: StatusBarNotification) {
        val (appLabel, prefKey) = supportedApps[sbn.packageName] ?: return

        val prefs = getSharedPreferences("lmail_prefs", Context.MODE_PRIVATE)
        val defaultEnabled = prefKey in listOf("listen_discord", "listen_whatsapp", "listen_signal")
        if (!prefs.getBoolean(prefKey, defaultEnabled)) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return
        if (sender.isBlank() || text.isBlank()) return

        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.lowercase() ?: ""
        val isChannel = when (sbn.packageName) {
            "com.discord" -> sender.contains("#") || subText.contains("#") || sender.contains(" (")
            "com.whatsapp" -> subText.contains("kanal") || subText.contains("channel") || subText.contains("status")
            else -> false
        }

        val largeIcon = notification.getLargeIcon()
        val avatarBitmap: Bitmap? = try {
            largeIcon?.let { iconToBitmap(it) }
                ?: @Suppress("DEPRECATION") (extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap)
        } catch (_: Exception) {
            null
        }

        val replyAction = notification.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true
        }

        MessageStore.addOrUpdate(
            applicationContext,
            HubMessage(
                id = "${sbn.packageName}|$sender",
                sourcePackage = sbn.packageName,
                appLabel = appLabel,
                sender = sender,
                text = text,
                timestamp = sbn.postTime,
                isChannel = isChannel,
                avatar = avatarBitmap,
                replyAction = replyAction,
                contentIntent = notification.contentIntent
            )
        )
    }

    private fun iconToBitmap(icon: Icon): Bitmap? {
        val drawable = icon.loadDrawable(this) ?: return null
        return if (drawable is BitmapDrawable) drawable.bitmap else null
    }
}
