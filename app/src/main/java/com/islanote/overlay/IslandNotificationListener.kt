package com.islanote.overlay

import android.app.Notification
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class IslandNotificationListener : NotificationListenerService() {

    private data class ReplyActionTarget(
        val pendingIntent: android.app.PendingIntent,
        val remoteInput: RemoteInput
    )

    private val replyTargets = ConcurrentHashMap<String, ReplyActionTarget>()
    private val contentIntents = ConcurrentHashMap<String, android.app.PendingIntent>()

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_SEND_REPLY -> {
                    val key = intent.getStringExtra(EXTRA_KEY) ?: return
                    val text = intent.getStringExtra(EXTRA_REPLY_TEXT)?.trim() ?: return
                    if (text.isEmpty()) return
                    sendInlineReply(key, text)
                }
                ACTION_DISMISS_NOTIF -> {
                    val key = intent.getStringExtra(EXTRA_KEY) ?: return
                    replyTargets.remove(key)
                    try {
                        cancelNotification(key)
                    } catch (_: Exception) {
                    }
                }
                ACTION_DISMISS_ALL -> {
                    val keys = intent.getStringArrayListExtra(EXTRA_KEYS) ?: return
                    keys.forEach { key ->
                        replyTargets.remove(key)
                        try {
                            cancelNotification(key)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        val filter = IntentFilter().apply {
            addAction(ACTION_SEND_REPLY)
            addAction(ACTION_DISMISS_NOTIF)
            addAction(ACTION_DISMISS_ALL)
        }
        ContextCompat.registerReceiver(this, commandReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        // Push already-unread notifications sitting in the shade when connected
        try {
            activeNotifications?.take(5)?.forEach { sbn ->
                forwardNotification(sbn, popBanner = false)
            }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        try {
            unregisterReceiver(commandReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        forwardNotification(sbn, popBanner = true)
    }

    private fun forwardNotification(sbn: StatusBarNotification, popBanner: Boolean) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (sbn.isOngoing) return
        if (IslandDefaults.EXCLUDED_PACKAGES.contains(pkg)) return

        val rule = IslandDefaults.APP_RULES[pkg]
        if (rule != null && (!rule.enabled || rule.style == "silent")) return

        val extras = sbn.notification.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && body.isEmpty()) return

        val appName = rule?.appName ?: resolveAppLabel(pkg)
        val colorHex = rule?.colorHex ?: "#FF6900"
        val style = rule?.style ?: "expanded"
        val tagName = rule?.tagName ?: ""

        findReplyTarget(sbn.notification)?.let { target ->
            replyTargets[sbn.key] = target
        }
        sbn.notification.contentIntent?.let { ci ->
            contentIntents[sbn.key] = ci
        }

        val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val serviceIntent = Intent(this, IslandOverlayService::class.java).apply {
            action = IslandOverlayService.ACTION_INCOMING_NOTIF
            putExtra(EXTRA_KEY, sbn.key)
            putExtra(EXTRA_PKG, pkg)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_TITLE, title.ifEmpty { appName })
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_COLOR, colorHex)
            putExtra(EXTRA_STYLE, style)
            putExtra(EXTRA_TAG_NAME, tagName)
            putExtra(EXTRA_TIME, timeLabel)
            putExtra(EXTRA_CAN_REPLY, replyTargets.containsKey(sbn.key))
            putExtra(EXTRA_POP_BANNER, popBanner)
        }
        try {
            if (IslandOverlayService.isRunning) {
                startService(serviceIntent)
            }
        } catch (_: Exception) {
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        replyTargets.remove(sbn.key)
        contentIntents.remove(sbn.key)
    }

    private fun findReplyTarget(notification: Notification): ReplyActionTarget? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val pi = action.actionIntent ?: continue
            val textInput = inputs.firstOrNull { it.allowFreeFormInput }
            if (textInput != null) {
                return ReplyActionTarget(pi, textInput)
            }
        }
        return null
    }

    private fun sendInlineReply(key: String, replyText: String) {
        val target = replyTargets[key] ?: return
        try {
            val intent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(target.remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(target.remoteInput), intent, bundle)
            target.pendingIntent.send(this, 0, intent)
        } catch (_: Exception) {
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    companion object {
        @Volatile var instance: IslandNotificationListener? = null
        const val ACTION_SEND_REPLY = "com.islanote.overlay.ACTION_SEND_REPLY"
        const val ACTION_DISMISS_NOTIF = "com.islanote.overlay.ACTION_DISMISS_NOTIF"
        const val ACTION_DISMISS_ALL = "com.islanote.overlay.ACTION_DISMISS_ALL"
        const val EXTRA_KEY = "key"
        const val EXTRA_KEYS = "keys"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_APP_NAME = "appName"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_COLOR = "color"
        const val EXTRA_STYLE = "style"
        const val EXTRA_TAG_NAME = "tagName"
        const val EXTRA_TIME = "time"
        const val EXTRA_CAN_REPLY = "canReply"
        const val EXTRA_POP_BANNER = "popBanner"
        const val EXTRA_REPLY_TEXT = "replyText"

        fun replyDirectly(key: String, text: String) {
            instance?.sendInlineReply(key, text)
        }

        fun dismissDirectly(key: String) {
            instance?.let {
                it.replyTargets.remove(key)
                try { it.cancelNotification(key) } catch (_: Exception) {}
            }
        }

        fun dismissAllDirectly(keys: List<String>) {
            instance?.let { svc ->
                keys.forEach { k ->
                    svc.replyTargets.remove(k)
                    svc.contentIntents.remove(k)
                    try { svc.cancelNotification(k) } catch (_: Exception) {}
                }
            }
        }

        fun openNotificationDirectly(context: Context, key: String, pkg: String) {
            val pi = instance?.contentIntents?.get(key)
            if (pi != null) {
                try {
                    pi.send()
                    return
                } catch (_: Exception) {
                }
            }
            if (pkg.isNotEmpty()) {
                try {
                    val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }
}
