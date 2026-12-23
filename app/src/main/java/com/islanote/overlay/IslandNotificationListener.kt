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
                    contentIntents.remove(key)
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
        notifyXiaomiIslandState()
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
        notifyXiaomiIslandState()
        forwardNotification(sbn, popBanner = true)
    }

    private fun forwardNotification(sbn: StatusBarNotification, popBanner: Boolean) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (sbn.isOngoing) return
        if (IslandDefaults.EXCLUDED_PACKAGES.contains(pkg)) return

        val rule = resolveLiveRule(pkg)
        if (rule != null && (!rule.enabled || rule.style == "silent")) return

        val extras = sbn.notification.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && body.isEmpty()) return

        val appName = rule?.appName?.ifEmpty { resolveAppLabel(pkg) } ?: resolveAppLabel(pkg)
        val colorHex = rule?.colorHex?.ifEmpty { "#E5732D" } ?: "#E5732D"
        val style = rule?.style?.ifEmpty { "expanded" } ?: "expanded"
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

    private fun resolveLiveRule(pkg: String): AppTagRule? {
        try {
            val prefs = getSharedPreferences(IslandOverlayService.PREFS_NAME, Context.MODE_PRIVATE)
            val tagsRaw = prefs.getString("customTagsJson", null)
            val tagColors = mutableMapOf<String, String>()
            val tagStyles = mutableMapOf<String, String>()
            val tagNames = mutableMapOf<String, String>()
            if (!tagsRaw.isNullOrEmpty()) {
                val tArr = org.json.JSONArray(tagsRaw)
                for (i in 0 until tArr.length()) {
                    val o = tArr.getJSONObject(i)
                    val id = o.optString("id", "")
                    if (id.isNotEmpty()) {
                        tagNames[id] = o.optString("name", "")
                        tagColors[id] = o.optString("color", "#E5732D")
                        tagStyles[id] = o.optString("style", "expanded")
                    }
                }
            }
            val rulesRaw = prefs.getString("appRulesJson", null)
            if (!rulesRaw.isNullOrEmpty()) {
                val rArr = org.json.JSONArray(rulesRaw)
                for (i in 0 until rArr.length()) {
                    val o = rArr.getJSONObject(i)
                    val rPkg = o.optString("pkg", "").trim()
                    val rName = o.optString("appName", "").trim().lowercase(Locale.ROOT)
                    val matchesPkg = rPkg.isNotEmpty() && rPkg.equals(pkg, ignoreCase = true)
                    val matchesName = rPkg.isEmpty() && rName.isNotEmpty() && pkg.lowercase(Locale.ROOT).contains(rName)
                    if (matchesPkg || matchesName) {
                        val tid = o.optString("tagId", "")
                        return AppTagRule(
                            appId = rPkg.ifEmpty { rName },
                            appName = o.optString("appName", resolveAppLabel(pkg)),
                            tagName = tagNames[tid] ?: "",
                            colorHex = o.optString("color", "").ifEmpty { tagColors[tid] ?: "#E5732D" },
                            style = o.optString("style", "").ifEmpty { tagStyles[tid] ?: "expanded" },
                            enabled = o.optBoolean("enabled", true),
                            pkg = pkg
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }
        return IslandDefaults.APP_RULES[pkg]
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        replyTargets.remove(sbn.key)
        contentIntents.remove(sbn.key)
        notifyXiaomiIslandState()
    }

    private fun isXiaomiIslandNotification(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName ?: return false
        if (pkg == packageName) return false
        val notif = sbn.notification ?: return false
        val extras = notif.extras
        if (extras != null) {
            try {
                for (k in extras.keySet()) {
                    val lk = k.lowercase(Locale.ROOT)
                    if (lk.contains("miui.focus") || lk.contains("hyperisland") || lk.contains("miui_island") || lk.contains("focus.param")) {
                        return true
                    }
                }
            } catch (_: Exception) {
            }
        }
        val cat = notif.category
        val isOngoingOrLive = sbn.isOngoing || (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (isOngoingOrLive) {
            if (cat == Notification.CATEGORY_CALL ||
                cat == Notification.CATEGORY_ALARM ||
                cat == Notification.CATEGORY_STOPWATCH ||
                cat == Notification.CATEGORY_NAVIGATION ||
                cat == Notification.CATEGORY_TRANSPORT
            ) {
                return true
            }
            if (XIAOMI_ISLAND_PACKAGES.contains(pkg) || IslandDefaults.EXCLUDED_PACKAGES.contains(pkg)) {
                return true
            }
        }
        return false
    }

    private fun detectXiaomiIslandActive(): Boolean {
        return try {
            val list = activeNotifications ?: return false
            list.any { isXiaomiIslandNotification(it) }
        } catch (_: Exception) {
            false
        }
    }

    private fun notifyXiaomiIslandState() {
        val active = detectXiaomiIslandActive()
        if (active == lastXiaomiIslandActive) return
        lastXiaomiIslandActive = active
        if (!IslandOverlayService.isRunning) return
        try {
            startService(Intent(this, IslandOverlayService::class.java).apply {
                action = IslandOverlayService.ACTION_XIAOMI_ISLAND_STATE
                putExtra("active", active)
            })
        } catch (_: Exception) {
        }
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

        @Volatile var lastXiaomiIslandActive: Boolean = false
        private val XIAOMI_ISLAND_PACKAGES = setOf(
            "com.android.incallui",
            "com.google.android.dialer",
            "com.android.deskclock",
            "com.android.soundrecorder",
            "com.miui.screenrecorder",
            "com.spotify.music",
            "com.google.android.apps.maps",
            "com.miui.securitycenter",
            "com.miui.player"
        )

        fun isXiaomiIslandActive(): Boolean = instance?.detectXiaomiIslandActive() ?: false

        fun replyDirectly(key: String, text: String) {
            instance?.sendInlineReply(key, text)
        }

        fun dismissDirectly(key: String) {
            instance?.let {
                it.replyTargets.remove(key)
                it.contentIntents.remove(key)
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
