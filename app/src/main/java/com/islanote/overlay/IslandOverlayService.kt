package com.islanote.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.sin

class IslandOverlayService : Service() {

    private data class SavedNotif(
        val key: String,
        val appName: String,
        val title: String,
        val body: String,
        val colorHex: String,
        val style: String,
        val tagName: String,
        val time: String,
        val canReply: Boolean,
        var unread: Boolean = true,
        var replyText: String? = null
    )

    private lateinit var windowManager: WindowManager
    private lateinit var rootContainer: IslandFrameView
    private lateinit var contentHolder: FrameLayout
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var dismissBackdrop: View? = null

    private val handler = Handler(Looper.getMainLooper())
    private val history = mutableListOf<SavedNotif>()
    private var activeBanner: SavedNotif? = null
    private var isExpanded = false
    private var pendingAckOnCollapse = false
    private var isLandscape = false
    private var powerSaverActive = IslandDefaults.POWER_SAVER_MANUAL
    private var currentBatteryPct = 100
    private var typingActive = false

    private var offsetX = IslandDefaults.OFFSET_X_DP
    private var offsetY = IslandDefaults.OFFSET_Y_DP
    private var widthScale = IslandDefaults.WIDTH_SCALE
    private var heightScale = IslandDefaults.HEIGHT_SCALE
    private var mountStyle = IslandDefaults.MOUNT_STYLE

    private var spinAnimator: ValueAnimator? = null
    private var breathAnimator: ValueAnimator? = null
    private var widthAnimator: ValueAnimator? = null
    private var currentBannerRunnable: Runnable? = null

    private val eventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_INCOMING_NOTIF -> handleIncomingNotification(intent)
                ACTION_RELOAD_PREFS -> {
                    loadSavedPreferences()
                    renderState(animate = false)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    currentBatteryPct = if (scale > 0) (level * 100) / scale else 100
                    recomputePowerSaver()
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> recomputePowerSaver()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        loadSavedPreferences()
        startAsForeground()
        buildOverlayViews()
        registerReceivers()
        startBorderAnimations()
        recomputePowerSaver()
        renderState(animate = false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        spinAnimator?.cancel()
        breathAnimator?.cancel()
        widthAnimator?.cancel()
        try {
            unregisterReceiver(eventReceiver)
        } catch (_: Exception) {
        }
        removeBackdrop()
        if (::rootContainer.isInitialized) {
            try {
                windowManager.removeView(rootContainer)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nowLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (nowLandscape != isLandscape) {
            isLandscape = nowLandscape
            if (isLandscape) {
                // Static camera-locked behavior in landscape
                collapseIsland(clearPending = false)
            }
            renderState(animate = false)
        }
    }

    private fun startAsForeground() {
        val channelId = "isla_note_service"
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            channelId,
            "Isla Note Overlay",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Isla Note activa")
            .setContentText("Superposición sobre la cámara activa en tu Xiaomi.")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notification)
        }
    }

    private fun loadSavedPreferences() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        offsetX = prefs.getInt("offsetX", IslandDefaults.OFFSET_X_DP)
        offsetY = prefs.getInt("offsetY", IslandDefaults.OFFSET_Y_DP)
        widthScale = prefs.getInt("widthScale", IslandDefaults.WIDTH_SCALE)
        heightScale = prefs.getInt("heightScale", IslandDefaults.HEIGHT_SCALE)
        mountStyle = prefs.getString("mountStyle", IslandDefaults.MOUNT_STYLE) ?: IslandDefaults.MOUNT_STYLE
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(ACTION_INCOMING_NOTIF)
            addAction(ACTION_RELOAD_PREFS)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(this, eventReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun recomputePowerSaver() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val systemSaver = pm.isPowerSaveMode
        val autoActive = IslandDefaults.AUTO_SAVER_ENABLED && when (IslandDefaults.AUTO_SAVER_TRIGGER) {
            "system" -> systemSaver
            else -> currentBatteryPct <= IslandDefaults.LOW_BATTERY_THRESHOLD
        }
        powerSaverActive = IslandDefaults.POWER_SAVER_MANUAL || autoActive
        updateIslandColors()
    }

    private fun buildOverlayViews() {
        rootContainer = IslandFrameView(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        contentHolder = FrameLayout(this)
        rootContainer.addView(
            contentHolder,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        rootContainer.setOnClickListener {
            if (isLandscape) return@setOnClickListener
            if (!isExpanded && activeBanner == null) {
                if (hasUnread()) pendingAckOnCollapse = true
                isExpanded = true
                renderState(animate = true)
            } else if (!typingActive) {
                collapseIsland(clearPending = true)
            }
        }

        val widthPx = dp(142)
        val heightPx = dp(28)
        layoutParams = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dp(offsetX)
            y = if (mountStyle == "top-attached") 0 else dp(offsetY)
        }

        windowManager.addView(rootContainer, layoutParams)
    }

    private fun setOverlayFocusable(focusable: Boolean) {
        typingActive = focusable
        val flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        layoutParams.flags = if (focusable) {
            layoutParams.flags and flag.inv()
        } else {
            layoutParams.flags or flag
        }
        try {
            windowManager.updateViewLayout(rootContainer, layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun ensureBackdrop() {
        if (dismissBackdrop != null || isLandscape) return
        val view = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { collapseIsland(clearPending = true) }
        }
        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        dismissBackdrop = view
        try {
            windowManager.addView(view, params)
            // Keep island above transparent click-outside layer
            windowManager.removeView(rootContainer)
            windowManager.addView(rootContainer, layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun removeBackdrop() {
        val v = dismissBackdrop ?: return
        dismissBackdrop = null
        try {
            windowManager.removeView(v)
        } catch (_: Exception) {
        }
    }

    private fun handleIncomingNotification(intent: Intent) {
        val key = intent.getStringExtra(IslandNotificationListener.EXTRA_KEY) ?: return
        val notif = SavedNotif(
            key = key,
            appName = intent.getStringExtra(IslandNotificationListener.EXTRA_APP_NAME) ?: "App",
            title = intent.getStringExtra(IslandNotificationListener.EXTRA_TITLE) ?: "",
            body = intent.getStringExtra(IslandNotificationListener.EXTRA_BODY) ?: "",
            colorHex = intent.getStringExtra(IslandNotificationListener.EXTRA_COLOR) ?: "#FF6900",
            style = intent.getStringExtra(IslandNotificationListener.EXTRA_STYLE) ?: "expanded",
            tagName = intent.getStringExtra(IslandNotificationListener.EXTRA_TAG_NAME) ?: "",
            time = intent.getStringExtra(IslandNotificationListener.EXTRA_TIME) ?: "",
            canReply = intent.getBooleanExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false),
            unread = true
        )
        history.removeAll { it.key == key }
        history.add(0, notif)
        if (history.size > 20) history.removeAt(history.lastIndex)

        if (!isLandscape && !isExpanded && notif.style == "expanded") {
            activeBanner = notif
            scheduleBannerTimeout()
        }
        renderState(animate = true)
    }

    private fun scheduleBannerTimeout() {
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            if (!typingActive) {
                activeBanner = null
                renderState(animate = true)
            }
        }
        currentBannerRunnable = r
        handler.postDelayed(r, IslandDefaults.BANNER_DURATION_SEC * 1000L)
    }

    private fun collapseIsland(clearPending: Boolean) {
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        setOverlayFocusable(false)
        hideKeyboard()
        if (clearPending && (pendingAckOnCollapse || hasUnread())) {
            pendingAckOnCollapse = false
            history.forEach { it.unread = false }
        }
        isExpanded = false
        activeBanner = null
        removeBackdrop()
        renderState(animate = true)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(rootContainer.windowToken, 0)
    }

    private fun hasUnread(): Boolean = history.any { it.unread }

    private fun latestUnread(): SavedNotif? = history.firstOrNull { it.unread }

    private fun updateIslandColors() {
        // Restore user's custom background color automatically outside power saver
        val baseHex = if (IslandDefaults.AMOLED_BLACK_IN_SAVER && powerSaverActive) {
            "#000000"
        } else {
            IslandDefaults.BACKGROUND_COLOR
        }
        val rawColor = safeParseColor(baseHex, Color.parseColor("#050507"))
        val alpha = ((IslandDefaults.BACKGROUND_OPACITY.coerceIn(0, 100) / 100f) * 255).toInt()
        rootContainer.bgFillColor = Color.argb(alpha, Color.red(rawColor), Color.green(rawColor), Color.blue(rawColor))

        val unread = latestUnread()
        val showNotifBorder = IslandDefaults.NOTIFY_OVERRIDE_BORDER &&
            ((activeBanner != null && !isExpanded) ||
                (unread != null && unread.style != "dot-only"))

        rootContainer.isTopAttached = !isLandscape && mountStyle == "top-attached"
        rootContainer.borderStrokePx = dpF(IslandDefaults.BORDER_THICKNESS_DP)
        rootContainer.glowFraction = if (powerSaverActive) {
            (IslandDefaults.GLOW_INTENSITY.coerceAtMost(28)) / 100f
        } else {
            IslandDefaults.GLOW_INTENSITY / 100f
        }

        when {
            showNotifBorder -> {
                val colorStr = activeBanner?.colorHex ?: unread?.colorHex ?: IslandDefaults.IDLE_BORDER_COLOR
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = safeParseColor(colorStr, Color.parseColor("#FF6900"))
            }
            IslandDefaults.IDLE_BORDER_MODE == "rgb" || IslandDefaults.IDLE_BORDER_MODE == "aurora" -> {
                rootContainer.borderMode = IslandDefaults.IDLE_BORDER_MODE
            }
            IslandDefaults.IDLE_BORDER_MODE == "breathing" -> {
                rootContainer.borderMode = "breathing"
                rootContainer.borderColor = safeParseColor(IslandDefaults.IDLE_BORDER_COLOR, Color.parseColor("#FF6900"))
            }
            IslandDefaults.IDLE_BORDER_MODE == "solid" -> {
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = safeParseColor(IslandDefaults.IDLE_BORDER_COLOR, Color.parseColor("#FF6900"))
            }
            else -> {
                rootContainer.borderMode = "off"
            }
        }

        rootContainer.invalidate()
    }

    private fun startBorderAnimations() {
        spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = if (IslandDefaults.IDLE_BORDER_MODE == "aurora") 5200L else 3400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                if (rootContainer.borderMode == "rgb" || rootContainer.borderMode == "aurora") {
                    rootContainer.spinAngle = it.animatedValue as Float
                    rootContainer.invalidate()
                }
            }
            start()
        }

        breathAnimator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
            duration = 6400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                if (rootContainer.borderMode == "breathing") {
                    val phase = it.animatedValue as Float
                    rootContainer.breathAlpha = 0.14f + ((sin(phase) + 1f) / 2f) * 0.86f
                    rootContainer.invalidate()
                }
            }
            start()
        }
    }

    private fun getMorphInterpolator() = when (IslandDefaults.ANIMATION_PRESET) {
        "elastic" -> OvershootInterpolator(1.9f)
        "liquid" -> PathInterpolator(0.16f, 1f, 0.3f, 1f)
        "pulse" -> PathInterpolator(0.34f, 1.56f, 0.64f, 1f)
        "instant" -> AccelerateDecelerateInterpolator()
        else -> OvershootInterpolator(1.1f)
    }

    private fun getMorphDurationMs() = when (IslandDefaults.ANIMATION_PRESET) {
        "liquid" -> 680L
        "pulse" -> 340L
        "instant" -> 220L
        "elastic" -> 460L
        else -> 360L
    }

    private fun animateWindowSize(targetW: Int, targetH: Int, targetX: Int, targetY: Int, targetR: Float, animate: Boolean) {
        widthAnimator?.cancel()
        layoutParams.gravity = if (isLandscape) {
            Gravity.START or Gravity.CENTER_VERTICAL
        } else {
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        if (!animate) {
            layoutParams.width = targetW
            layoutParams.height = targetH
            layoutParams.x = targetX
            layoutParams.y = targetY
            rootContainer.cornerRadiusPx = targetR
            try {
                windowManager.updateViewLayout(rootContainer, layoutParams)
            } catch (_: Exception) {
            }
            return
        }

        val startW = layoutParams.width
        val startH = layoutParams.height
        val startX = layoutParams.x
        val startY = layoutParams.y
        val startR = rootContainer.cornerRadiusPx

        widthAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = getMorphDurationMs()
            interpolator = getMorphInterpolator()
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                layoutParams.width = (startW + (targetW - startW) * f).toInt().coerceAtLeast(dp(18))
                layoutParams.height = (startH + (targetH - startH) * f).toInt().coerceAtLeast(dp(12))
                layoutParams.x = (startX + (targetX - startX) * f).toInt()
                layoutParams.y = (startY + (targetY - startY) * f).toInt()
                rootContainer.cornerRadiusPx = (startR + (targetR - startR) * f).coerceAtLeast(0f)
                rootContainer.invalidate()
                try {
                    windowManager.updateViewLayout(rootContainer, layoutParams)
                } catch (_: Exception) {
                }
            }
            start()
        }
    }

    private fun renderState(animate: Boolean) {
        contentHolder.removeAllViews()
        updateIslandColors()

        // Landscape: static vertical capsule locked centered on camera punch-hole
        if (isLandscape) {
            removeBackdrop()
            val unread = latestUnread()
            val w = dp(32)
            val h = dp(if (unread != null) 58 else 46)
            if (unread != null) {
                val dot = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(safeParseColor(unread.colorHex, Color.parseColor("#FF6900")))
                    }
                }
                contentHolder.addView(
                    dot,
                    FrameLayout.LayoutParams(dp(10), dp(10), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                        bottomMargin = dp(8)
                    }
                )
            }
            animateWindowSize(w, h, dp(9), 0, dpF(18f), animate = false)
            return
        }

        val banner = activeBanner
        when {
            isExpanded -> {
                ensureBackdrop()
                val panelView = buildExpandedPanel()
                contentHolder.addView(panelView)
                val targetW = dp(if (mountStyle == "top-attached") 328 else 318)
                val targetH = dp(if (history.isEmpty()) 88 else 280)
                val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY)
                animateWindowSize(targetW, targetH, 0, targetY, dpF(28f), animate)
            }
            banner != null -> {
                ensureBackdrop()
                val card = buildIncomingBanner(banner)
                contentHolder.addView(card)
                val targetW = dp(if (mountStyle == "top-attached") 296 else 264)
                val targetH = dp(108)
                val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY)
                animateWindowSize(targetW, targetH, 0, targetY, dpF(30f), animate)
            }
            else -> {
                removeBackdrop()
                val unread = latestUnread()
                val baseW = dp((142 * (widthScale / 100f)).toInt().coerceAtLeast(22))
                val baseH = dp((28 * (heightScale / 100f)).toInt().coerceAtLeast(12))
                if (unread != null) {
                    val dotPx = dp(if (baseH < dp(20)) 6 else 10)
                    val dot = View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(safeParseColor(unread.colorHex, Color.parseColor("#FF6900")))
                        }
                    }
                    contentHolder.addView(
                        dot,
                        FrameLayout.LayoutParams(
                            dotPx,
                            dotPx,
                            if (widthScale < 45) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
                        ).apply {
                            if (widthScale >= 45) leftMargin = dp(10)
                        }
                    )
                }
                val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY)
                animateWindowSize(baseW, baseH, dp(offsetX), targetY, dpF(18f), animate)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildIncomingBanner(notif: SavedNotif): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(safeParseColor(notif.colorHex, Color.parseColor("#FF6900")))
            }
        }
        header.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(6) })
        header.addView(TextView(this).apply {
            text = notif.appName
            setTextColor(safeParseColor(notif.colorHex, Color.parseColor("#FF6900")))
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = notif.time
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
        })
        wrapper.addView(header)

        wrapper.addView(TextView(this).apply {
            text = notif.title
            setTextColor(Color.WHITE)
            textSize = 12f
            maxLines = 1
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2)
        })

        wrapper.addView(TextView(this).apply {
            text = notif.body
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            maxLines = 1
        })

        wrapper.addView(buildReplyRow(notif))

        // Swipe left/right to dismiss from island AND system shade
        var startX = 0f
        wrapper.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    if (abs(dx) > dp(12)) {
                        v.translationX = dx
                        true
                    } else false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = event.rawX - startX
                    if (abs(dx) > dp(72)) {
                        dismissSingle(notif)
                        true
                    } else {
                        v.animate().translationX(0f).setDuration(180).start()
                        false
                    }
                }
                else -> false
            }
        }
        return wrapper
    }

    private fun buildExpandedPanel(): View {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(TextView(this).apply {
            text = "Panel rápido"
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (history.isNotEmpty()) {
            topBar.addView(TextView(this).apply {
                text = "Borrar todas (${history.size})"
                setTextColor(Color.parseColor("#FCA5A5"))
                textSize = 11f
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(8f)
                    setColor(Color.parseColor("#33EF4444"))
                }
                setOnClickListener { dismissAll() }
            })
        }
        outer.addView(topBar)

        if (history.isEmpty()) {
            outer.addView(TextView(this).apply {
                text = "Sin notificaciones acumuladas. Toca afuera para cerrar."
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 11f
                setPadding(0, dp(14), 0, dp(6))
            })
            return outer
        }

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val cardAlpha = ((IslandDefaults.NOTIFICATION_OPACITY.coerceIn(10, 100) / 100f) * 255).toInt()
        history.take(5).forEach { notif ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(14f)
                    setColor(Color.argb(cardAlpha, 22, 26, 36))
                    setStroke(dp(1), Color.parseColor("#26FFFFFF"))
                }
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(TextView(this).apply {
                text = "● ${notif.appName}"
                setTextColor(safeParseColor(notif.colorHex, Color.parseColor("#FF6900")))
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this).apply {
                text = notif.time
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 10f
            })
            card.addView(row)
            card.addView(TextView(this).apply {
                text = notif.title
                setTextColor(Color.WHITE)
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = notif.body
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 11f
            })
            notif.replyText?.let { sent ->
                card.addView(TextView(this).apply {
                    text = "Respondido: \"$sent\""
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 10f
                })
            }
            card.addView(buildReplyRow(notif))
            list.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
        scroll.addView(list)
        outer.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    private fun buildReplyRow(notif: SavedNotif): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "Escribe un mensaje..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 11f
            maxLines = 1
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setColor(Color.parseColor("#24FFFFFF"))
            }
            setOnFocusChangeListener { _, hasFocus -> setOverlayFocusable(hasFocus) }
            setOnClickListener {
                setOverlayFocusable(true)
                requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendReply(notif, text.toString())
                    setText("")
                    true
                } else false
            }
        }
        val sendBtn = TextView(this).apply {
            text = "Enviar"
            setTextColor(Color.BLACK)
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setColor(safeParseColor(notif.colorHex, Color.parseColor("#FF6900")))
            }
            setOnClickListener {
                sendReply(notif, input.text.toString())
                input.setText("")
            }
        }
        row.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = dp(6)
        })
        row.addView(sendBtn)
        return row.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
    }

    private fun sendReply(notif: SavedNotif, raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        notif.replyText = text
        val intent = Intent(IslandNotificationListener.ACTION_SEND_REPLY).apply {
            setPackage(packageName)
            putExtra(IslandNotificationListener.EXTRA_KEY, notif.key)
            putExtra(IslandNotificationListener.EXTRA_REPLY_TEXT, text)
        }
        sendBroadcast(intent)
        setOverlayFocusable(false)
        hideKeyboard()
        renderState(animate = false)
    }

    private fun dismissSingle(notif: SavedNotif) {
        history.removeAll { it.key == notif.key }
        if (activeBanner?.key == notif.key) activeBanner = null
        sendBroadcast(Intent(IslandNotificationListener.ACTION_DISMISS_NOTIF).apply {
            setPackage(packageName)
            putExtra(IslandNotificationListener.EXTRA_KEY, notif.key)
        })
        if (!isExpanded) removeBackdrop()
        renderState(animate = true)
    }

    private fun dismissAll() {
        val keys = ArrayList(history.map { it.key })
        history.clear()
        activeBanner = null
        sendBroadcast(Intent(IslandNotificationListener.ACTION_DISMISS_ALL).apply {
            setPackage(packageName)
            putStringArrayListExtra(IslandNotificationListener.EXTRA_KEYS, keys)
        })
        collapseIsland(clearPending = true)
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun dpF(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics
    )

    private fun safeParseColor(hex: String, fallback: Int): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        fallback
    }

    private class IslandFrameView(context: Context) : FrameLayout(context) {
        var bgFillColor: Int = Color.parseColor("#E6050507")
        var borderColor: Int = Color.parseColor("#FF6900")
        var borderMode: String = "off"
        var borderStrokePx: Float = 4f
        var cornerRadiusPx: Float = 36f
        var isTopAttached: Boolean = false
        var glowFraction: Float = 0.7f
        var spinAngle: Float = 0f
        var breathAlpha: Float = 1f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val path = Path()
        private val rect = RectF()
        private val shaderMatrix = Matrix()
        private val rgbColors = intArrayOf(
            Color.parseColor("#FF0055"),
            Color.parseColor("#FF8800"),
            Color.parseColor("#FFEE00"),
            Color.parseColor("#00E676"),
            Color.parseColor("#00B0FF"),
            Color.parseColor("#7C4DFF"),
            Color.parseColor("#FF00CC"),
            Color.parseColor("#FF0055")
        )
        private val auroraColors = intArrayOf(
            Color.parseColor("#06B6D4"),
            Color.parseColor("#6366F1"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#10B981"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#06B6D4")
        )

        init {
            setWillNotDraw(false)
        }

        override fun dispatchDraw(canvas: Canvas) {
            val inset = borderStrokePx / 2f
            rect.set(inset, if (isTopAttached) -borderStrokePx else inset, width - inset, height - inset)
            val topR = if (isTopAttached) 0f else cornerRadiusPx
            val radii = floatArrayOf(topR, topR, topR, topR, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx)
            path.reset()
            path.addRoundRect(rect, radii, Path.Direction.CW)

            if (borderMode != "off" && glowFraction > 0f) {
                glowPaint.strokeWidth = borderStrokePx + glowFraction * 12f
                glowPaint.alpha = (glowFraction * 110).toInt().coerceIn(0, 140)
                glowPaint.color = borderColor
                glowPaint.shader = null
                if (borderMode == "breathing") {
                    glowPaint.alpha = (glowPaint.alpha * breathAlpha).toInt()
                }
                canvas.drawPath(path, glowPaint)
            }

            bgPaint.color = bgFillColor
            canvas.drawPath(path, bgPaint)

            val save = canvas.save()
            canvas.clipPath(path)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)

            if (borderMode != "off") {
                borderPaint.strokeWidth = borderStrokePx
                when (borderMode) {
                    "rgb", "aurora" -> {
                        val shader = SweepGradient(
                            width / 2f,
                            height / 2f,
                            if (borderMode == "rgb") rgbColors else auroraColors,
                            null
                        )
                        shaderMatrix.setRotate(spinAngle, width / 2f, height / 2f)
                        shader.setLocalMatrix(shaderMatrix)
                        borderPaint.shader = shader
                        borderPaint.alpha = 255
                    }
                    "breathing" -> {
                        borderPaint.shader = null
                        borderPaint.color = borderColor
                        borderPaint.alpha = (255 * breathAlpha).toInt().coerceIn(25, 255)
                    }
                    else -> {
                        borderPaint.shader = null
                        borderPaint.color = borderColor
                        borderPaint.alpha = 255
                    }
                }
                canvas.drawPath(path, borderPaint)
            }
        }
    }

    companion object {
        const val PREFS_NAME = "isla_note_prefs"
        const val ACTION_INCOMING_NOTIF = "com.islanote.overlay.ACTION_INCOMING_NOTIF"
        const val ACTION_RELOAD_PREFS = "com.islanote.overlay.ACTION_RELOAD_PREFS"
        const val ACTION_STOP = "com.islanote.overlay.ACTION_STOP"
    }
}
