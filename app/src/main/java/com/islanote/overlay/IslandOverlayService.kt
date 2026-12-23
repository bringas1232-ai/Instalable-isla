package com.islanote.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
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
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

class IslandOverlayService : Service() {

    private data class SavedNotif(
        val key: String,
        val pkg: String,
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
    private lateinit var dismissBackdrop: View
    private lateinit var rootContainer: IslandFrameView
    private lateinit var contentHolder: FrameLayout
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var backdropParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private val history = mutableListOf<SavedNotif>()
    private var activeBanner: SavedNotif? = null
    private var isExpanded = false
    private var pendingAckOnCollapse = false
    private var isLandscape = false
    private var powerSaverActive = false
    private var currentBatteryPct = 100
    private var typingActive = false
    private var torchOn = false
    private var adaptiveAppColorHex: String? = null
    private var lastForegroundPkg: String? = null
    private val appColorCache = mutableMapOf<String, Int>()
    private val launcherPackages = mutableSetOf<String>()

    // Voice assistant state
    private var voicePanelOpen = false
    private var isVoiceListening = false
    private var voiceStatusText = "Pulsa el botón para hablar"
    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var voiceEnabled = VoiceDefaults.ENABLED
    private var voiceWakeWord = VoiceDefaults.WAKE_WORD
    private var voiceWakeEnabled = VoiceDefaults.WAKE_WORD_ENABLED
    private var voiceStrictNoiseFilter = true
    private var voiceGender = VoiceDefaults.VOICE_GENDER
    private val voiceCommands = mutableListOf<VoiceCmdDefault>()
    private var haloAnimator: ValueAnimator? = null
    private var wakeRetryRunnable: Runnable? = null

    // Xiaomi HyperOS native island collision state
    private var avoidHyperIsland = IslandDefaults.AVOID_HYPER_ISLAND
    private var hyperCollisionMode = "right" // "hide" | "right" | "left"
    private var hyperSideWidthDp = 34
    private var hyperSideHeightDp = 34
    private var hyperSideRadiusPct = 100
    private var hyperSideOffsetXDp = 108
    private var hyperSideOffsetYDp = 8
    private var xiaomiIslandActive = false
    private var testCollisionActive = false
    private var testCollisionRunnable: Runnable? = null

    private var activeWindowManager: WindowManager? = null
    private var currentWindowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    // Horizontal draggable bubble / top-bar state
    private var hMode = "camera" // camera | bubble | top-bar
    private var hBubbleX = 10
    private var hBubbleY = 120

    // Live customizable preferences
    private var offsetX = IslandDefaults.OFFSET_X_DP
    private var offsetY = IslandDefaults.OFFSET_Y_DP
    private var widthScale = IslandDefaults.WIDTH_SCALE
    private var heightScale = IslandDefaults.HEIGHT_SCALE
    private var mountStyle = IslandDefaults.MOUNT_STYLE
    private var shape = IslandDefaults.SHAPE
    private var animPreset = IslandDefaults.ANIMATION_PRESET
    private var bgColorHex = IslandDefaults.BACKGROUND_COLOR
    private var bgOpacity = IslandDefaults.BACKGROUND_OPACITY
    private var notifOpacity = IslandDefaults.NOTIFICATION_OPACITY
    private var borderThicknessDp = IslandDefaults.BORDER_THICKNESS_DP
    private var glowIntensity = IslandDefaults.GLOW_INTENSITY
    private var bannerDurationSec = IslandDefaults.BANNER_DURATION_SEC
    private var idleBorderMode = IslandDefaults.IDLE_BORDER_MODE
    private var idleBorderColor = IslandDefaults.IDLE_BORDER_COLOR
    private var notifyOverrideBorder = IslandDefaults.NOTIFY_OVERRIDE_BORDER
    private var adaptiveAppColorEnabled = IslandDefaults.ADAPTIVE_APP_COLOR
    private var manualPowerSaver = IslandDefaults.POWER_SAVER_MANUAL
    private var amoledInSaver = IslandDefaults.AMOLED_BLACK_IN_SAVER
    private var autoSaverEnabled = IslandDefaults.AUTO_SAVER_ENABLED
    private var autoSaverTrigger = IslandDefaults.AUTO_SAVER_TRIGGER
    private var lowBatteryThreshold = IslandDefaults.LOW_BATTERY_THRESHOLD

    private var spinAnimator: ValueAnimator? = null
    private var breathAnimator: ValueAnimator? = null
    private var morphAnimator: ValueAnimator? = null
    private var currentBannerRunnable: Runnable? = null
    private val appPollRunnable = object : Runnable {
        override fun run() {
            pollForegroundAppColor()
            val detected = IslandNotificationListener.isXiaomiIslandActive()
            if (detected != xiaomiIslandActive && !testCollisionActive) {
                xiaomiIslandActive = detected
                applyXiaomiCollisionVisuals()
            }
            handler.postDelayed(this, 1400L)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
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
        isRunning = true
        liveInstance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        loadSavedPreferences()
        loadVoicePreferences()
        initTts()
        startAsForeground()
        buildOverlayViews()
        registerSystemReceivers()
        loadLauncherPackages()
        startBorderAnimations()
        recomputePowerSaver()
        renderState(animate = false)
        handler.postDelayed(appPollRunnable, 1400L)
        if (voiceEnabled && voiceWakeEnabled) {
            scheduleWakeListening(2200L)
        }
    }

    fun reloadNow(directBgHex: String? = null) {
        handler.post {
            loadSavedPreferences()
            loadVoicePreferences()
            if (directBgHex != null && Regex("^#[0-9a-fA-F]{6}$").matches(directBgHex)) {
                bgColorHex = directBgHex.uppercase(Locale.ROOT)
            }
            if (!adaptiveAppColorEnabled) {
                adaptiveAppColorHex = null
                lastForegroundPkg = null
            }
            if (voiceEnabled && voiceWakeEnabled) {
                scheduleWakeListening(1800L)
            } else {
                stopWakeListeningLoop()
            }
            recomputePowerSaver()
            restartSpinSpeed()
            applyXiaomiCollisionVisuals()
            renderState(animate = false)
            if (::rootContainer.isInitialized) {
                rootContainer.invalidate()
                rootContainer.postInvalidateOnAnimation()
            }
        }
    }

    fun onAccessibilityOverlayChanged() {
        handler.post {
            if (!isRunning || !::rootContainer.isInitialized) return@post
            val wantType = if (IslandAccessibilityService.instance != null) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            if (wantType != currentWindowType) {
                removeOverlayViewsSafe()
                buildOverlayViews()
                renderState(animate = false)
            }
        }
    }

    private fun removeOverlayViewsSafe() {
        val wm = activeWindowManager ?: windowManager
        if (::rootContainer.isInitialized) {
            try { wm.removeView(rootContainer) } catch (_: Exception) {}
        }
        if (::dismissBackdrop.isInitialized) {
            try { wm.removeView(dismissBackdrop) } catch (_: Exception) {}
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD_PREFS -> {
                loadSavedPreferences()
                loadVoicePreferences()
                intent?.getStringExtra("bgColorHex")?.let { directHex ->
                    if (Regex("^#[0-9a-fA-F]{6}$").matches(directHex)) {
                        bgColorHex = directHex.uppercase(Locale.ROOT)
                    }
                }
                if (!adaptiveAppColorEnabled) {
                    adaptiveAppColorHex = null
                    lastForegroundPkg = null
                }
                if (voiceEnabled && voiceWakeEnabled) {
                    scheduleWakeListening(1800L)
                } else {
                    stopWakeListeningLoop()
                }
                recomputePowerSaver()
                restartSpinSpeed()
                applyXiaomiCollisionVisuals()
                renderState(animate = false)
                if (::rootContainer.isInitialized) {
                    rootContainer.invalidate()
                    rootContainer.postInvalidateOnAnimation()
                }
            }
            ACTION_XIAOMI_ISLAND_STATE -> {
                val active = intent?.getBooleanExtra("active", false) ?: false
                if (!testCollisionActive && active != xiaomiIslandActive) {
                    xiaomiIslandActive = active
                    applyXiaomiCollisionVisuals()
                }
            }
            ACTION_TEST_COLLISION -> {
                testCollisionRunnable?.let { handler.removeCallbacks(it) }
                testCollisionActive = true
                xiaomiIslandActive = true
                applyXiaomiCollisionVisuals()
                val r = Runnable {
                    testCollisionActive = false
                    xiaomiIslandActive = IslandNotificationListener.isXiaomiIslandActive()
                    applyXiaomiCollisionVisuals()
                }
                testCollisionRunnable = r
                handler.postDelayed(r, 5000L)
            }
            ACTION_RESET_H -> {
                hMode = "camera"
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString("hMode", "camera")
                    .apply()
                renderState(animate = true)
            }
            ACTION_EXPAND_TOGGLE -> {
                if (isExpanded) {
                    collapseIsland(clearPending = true)
                } else {
                    openExpandedPanel()
                }
            }
            ACTION_INCOMING_NOTIF -> intent?.let { handleIncomingNotification(it) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        if (liveInstance === this) liveInstance = null
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        testCollisionRunnable?.let { handler.removeCallbacks(it) }
        wakeRetryRunnable?.let { handler.removeCallbacks(it) }
        handler.removeCallbacks(appPollRunnable)
        stopManualVoice()
        stopWakeListeningLoop()
        tts?.shutdown()
        spinAnimator?.cancel()
        breathAnimator?.cancel()
        haloAnimator?.cancel()
        morphAnimator?.cancel()
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
        removeOverlayViewsSafe()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nowLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (nowLandscape != isLandscape) {
            isLandscape = nowLandscape
            if (isLandscape) {
                // Always reset back to punch-hole camera whenever entering horizontal mode
                hMode = "camera"
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString("hMode", "camera")
                    .apply()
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
        ).apply { setShowBadge(false) }
        nm.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Isla Note activa")
            .setContentText("Toca la isla superior para abrir el panel rápido.")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notification)
        }
    }

    private fun loadSavedPreferences() {
        val p = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        offsetX = p.getInt("offsetX", IslandDefaults.OFFSET_X_DP)
        offsetY = p.getInt("offsetY", IslandDefaults.OFFSET_Y_DP)
        widthScale = p.getInt("widthScale", IslandDefaults.WIDTH_SCALE)
        heightScale = p.getInt("heightScale", IslandDefaults.HEIGHT_SCALE)
        mountStyle = p.getString("mountStyle", IslandDefaults.MOUNT_STYLE) ?: IslandDefaults.MOUNT_STYLE
        val savedShape = p.getString("shape", IslandDefaults.SHAPE) ?: IslandDefaults.SHAPE
        shape = if (savedShape == "hyperbar") "hyperbar" else "capsule"
        animPreset = p.getString("animPreset", IslandDefaults.ANIMATION_PRESET) ?: IslandDefaults.ANIMATION_PRESET
        bgColorHex = p.getString("bgColorHex", IslandDefaults.BACKGROUND_COLOR) ?: IslandDefaults.BACKGROUND_COLOR
        bgOpacity = p.getInt("bgOpacity", IslandDefaults.BACKGROUND_OPACITY)
        notifOpacity = p.getInt("notifOpacity", IslandDefaults.NOTIFICATION_OPACITY)
        borderThicknessDp = p.getFloat("borderThicknessDp", IslandDefaults.BORDER_THICKNESS_DP)
        glowIntensity = p.getInt("glowIntensity", IslandDefaults.GLOW_INTENSITY)
        bannerDurationSec = p.getInt("bannerDurationSec", IslandDefaults.BANNER_DURATION_SEC).coerceIn(1, 10)
        idleBorderMode = p.getString("idleBorderMode", IslandDefaults.IDLE_BORDER_MODE) ?: IslandDefaults.IDLE_BORDER_MODE
        idleBorderColor = p.getString("idleBorderColor", IslandDefaults.IDLE_BORDER_COLOR) ?: IslandDefaults.IDLE_BORDER_COLOR
        notifyOverrideBorder = p.getBoolean("notifyOverrideBorder", IslandDefaults.NOTIFY_OVERRIDE_BORDER)
        adaptiveAppColorEnabled = p.getBoolean("adaptiveAppColor", IslandDefaults.ADAPTIVE_APP_COLOR)
        hMode = p.getString("hMode", "camera") ?: "camera"
        hBubbleX = p.getInt("hBubbleX", 10)
        hBubbleY = p.getInt("hBubbleY", 120)
        avoidHyperIsland = p.getBoolean("avoidHyperIsland", IslandDefaults.AVOID_HYPER_ISLAND)
        val rawColMode = p.getString("hyperCollisionMode", "right") ?: "right"
        hyperCollisionMode = if (rawColMode == "hide" || rawColMode == "left" || rawColMode == "right") rawColMode else "right"
        hyperSideWidthDp = p.getInt("hyperSideWidthDp", 34).coerceIn(18, 140)
        hyperSideHeightDp = p.getInt("hyperSideHeightDp", 34).coerceIn(18, 56)
        hyperSideRadiusPct = p.getInt("hyperSideRadiusPct", 100).coerceIn(15, 100)
        hyperSideOffsetXDp = p.getInt("hyperSideOffsetXDp", 108).coerceIn(40, 185)
        hyperSideOffsetYDp = p.getInt("hyperSideOffsetYDp", 8).coerceIn(0, 72)
        manualPowerSaver = p.getBoolean("manualPowerSaver", IslandDefaults.POWER_SAVER_MANUAL)
        amoledInSaver = p.getBoolean("amoledInSaver", IslandDefaults.AMOLED_BLACK_IN_SAVER)
        autoSaverEnabled = p.getBoolean("autoSaverEnabled", IslandDefaults.AUTO_SAVER_ENABLED)
        autoSaverTrigger = p.getString("autoSaverTrigger", IslandDefaults.AUTO_SAVER_TRIGGER) ?: IslandDefaults.AUTO_SAVER_TRIGGER
        lowBatteryThreshold = p.getInt("lowBatteryThreshold", IslandDefaults.LOW_BATTERY_THRESHOLD)
    }

    private fun isCollisionTriggered(): Boolean = avoidHyperIsland && (xiaomiIslandActive || testCollisionActive)

    private fun applyXiaomiCollisionVisuals() {
        if (!::rootContainer.isInitialized) return
        if (isCollisionTriggered() && hyperCollisionMode == "hide" && !isExpanded && !typingActive) {
            rootContainer.visibility = View.GONE
            setBackdropActive(false)
            stopWakeListeningLoop()
        } else {
            rootContainer.visibility = View.VISIBLE
            renderState(animate = true)
            if (voiceEnabled && voiceWakeEnabled && !isVoiceListening) {
                scheduleWakeListening(2500L)
            }
        }
    }

    private fun loadLauncherPackages() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(homeIntent, 0).forEach {
                launcherPackages.add(it.activityInfo.packageName)
            }
        } catch (_: Exception) {
        }
        launcherPackages.add("com.miui.home")
    }

    private fun pollForegroundAppColor() {
        if (!adaptiveAppColorEnabled) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return
        try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
            val end = System.currentTimeMillis()
            val events = usm.queryEvents(end - 5000L, end)
            val event = UsageEvents.Event()
            var fgPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        event.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
                ) {
                    fgPkg = event.packageName
                }
            }
            if (fgPkg == null || fgPkg == lastForegroundPkg) return
            lastForegroundPkg = fgPkg
            if (fgPkg == packageName || launcherPackages.contains(fgPkg)) {
                adaptiveAppColorHex = null
            } else {
                val color = resolveAppDominantColor(fgPkg)
                adaptiveAppColorHex = String.format("#%06X", 0xFFFFFF and color)
            }
            updateIslandColors()
        } catch (_: Exception) {
        }
    }

    private fun resolveAppDominantColor(pkg: String): Int {
        appColorCache[pkg]?.let { return it }
        val curated = when (pkg) {
            "com.whatsapp" -> "#25D366"
            "com.google.android.youtube" -> "#DC2626"
            "com.spotify.music" -> "#1DB954"
            "com.instagram.android" -> "#E1306C"
            "org.telegram.messenger" -> "#229ED9"
            "com.google.android.gm" -> "#EA4335"
            "com.android.chrome" -> "#2563EB"
            "com.zhiliaoapp.musically" -> "#EC4899"
            else -> null
        }
        if (curated != null) {
            val c = safeParseColor(curated, Color.parseColor("#0E7490"))
            appColorCache[pkg] = c
            return c
        }
        val extracted = try {
            val d = packageManager.getApplicationIcon(pkg)
            val bmp = drawableToSmallBitmap(d)
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
            for (x in 0 until bmp.width) {
                for (y in 0 until bmp.height) {
                    val px = bmp.getPixel(x, y)
                    if (Color.alpha(px) < 160) continue
                    val r = Color.red(px); val g = Color.green(px); val b = Color.blue(px)
                    val lum = (r * 299 + g * 587 + b * 114) / 1000
                    if (lum < 28 || lum > 238) continue
                    rSum += r; gSum += g; bSum += b; count++
                }
            }
            if (count > 0) Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
            else Color.parseColor("#0E7490")
        } catch (_: Exception) {
            Color.parseColor("#0E7490")
        }
        appColorCache[pkg] = extracted
        return extracted
    }

    private fun drawableToSmallBitmap(d: Drawable): Bitmap {
        if (d is BitmapDrawable && d.bitmap != null) {
            return Bitmap.createScaledBitmap(d.bitmap, 16, 16, true)
        }
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        d.setBounds(0, 0, canvas.width, canvas.height)
        d.draw(canvas)
        return bmp
    }

    private fun registerSystemReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun recomputePowerSaver() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val systemSaver = pm.isPowerSaveMode
        val autoActive = autoSaverEnabled && when (autoSaverTrigger) {
            "system" -> systemSaver
            else -> currentBatteryPct <= lowBatteryThreshold
        }
        powerSaverActive = manualPowerSaver || autoActive
        updateIslandColors()
    }

    private fun resolveOverlayWm(): Pair<WindowManager, Int> {
        val a11y = IslandAccessibilityService.instance
        if (a11y != null) {
            val a11yWm = a11y.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            return a11yWm to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
        return windowManager to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlayViews() {
        val (wm, winType) = resolveOverlayWm()
        activeWindowManager = wm
        currentWindowType = winType

        // 1. Add transparent click-outside backdrop FIRST so it stays permanently BELOW the island!
        dismissBackdrop = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            visibility = View.GONE
            setOnClickListener { collapseIsland(clearPending = true) }
        }
        backdropParams = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            winType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            wm.addView(dismissBackdrop, backdropParams)
        } catch (_: Exception) {
            activeWindowManager = windowManager
            currentWindowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            backdropParams.type = currentWindowType
            try { windowManager.addView(dismissBackdrop, backdropParams) } catch (_: Exception) {}
        }

        // 2. Add the Dynamic Island container ONCE permanently on top
        rootContainer = IslandFrameView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            isClickable = true
            isFocusable = false
        }
        contentHolder = FrameLayout(this).apply {
            isClickable = false
            isFocusable = false
        }
        rootContainer.addView(
            contentHolder,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        var downRawX = 0f
        var downRawY = 0f
        var origWinX = 0
        var origWinY = 0
        var draggingH = false

        rootContainer.setOnTouchListener { v, event ->
            if (isExpanded || activeBanner != null || typingActive) {
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    origWinX = layoutParams.x
                    origWinY = layoutParams.y
                    draggingH = false
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (isLandscape && !draggingH && hypot(dx.toDouble(), dy.toDouble()) > dp(6)) {
                        draggingH = true
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                        val wasTopBar = hMode == "top-bar"
                        val dm = resources.displayMetrics
                        if (hMode == "camera") {
                            origWinX = dp(9)
                            origWinY = (dm.heightPixels / 2) - (layoutParams.height / 2)
                        } else if (wasTopBar) {
                            origWinX = (dm.widthPixels / 2) - (layoutParams.width / 2)
                            origWinY = layoutParams.y
                        }
                        hMode = "bubble"
                        layoutParams.gravity = Gravity.TOP or Gravity.START
                    }
                    if (draggingH) {
                        val dm = resources.displayMetrics
                        val nx = (origWinX + dx.toInt()).coerceIn(dp(4), (dm.widthPixels - layoutParams.width - dp(4)).coerceAtLeast(dp(4)))
                        val ny = (origWinY + dy.toInt()).coerceIn(0, (dm.heightPixels - layoutParams.height - dp(4)).coerceAtLeast(0))
                        layoutParams.x = nx
                        layoutParams.y = ny
                        hBubbleX = nx
                        hBubbleY = ny
                        try { (activeWindowManager ?: windowManager).updateViewLayout(rootContainer, layoutParams) } catch (_: Exception) {}
                        true
                    } else true
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    if (draggingH) {
                        draggingH = false
                        val dm = resources.displayMetrics
                        val nearTop = layoutParams.y <= dp(18)
                        val nearCam = layoutParams.x <= dp(24) && abs(layoutParams.y + layoutParams.height / 2 - dm.heightPixels / 2) <= dp(44)
                        hMode = when {
                            nearTop -> "top-bar"
                            nearCam -> "camera"
                            else -> "bubble"
                        }
                        if (hMode == "top-bar") hBubbleY = if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) 0 else dp(10)
                        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                            .putString("hMode", hMode)
                            .putInt("hBubbleX", hBubbleX)
                            .putInt("hBubbleY", hBubbleY)
                            .apply()
                        renderState(animate = true)
                    } else {
                        val dist = hypot((event.rawX - downRawX).toDouble(), (event.rawY - downRawY).toDouble())
                        if (dist <= dp(18)) {
                            v.performClick()
                            openExpandedPanel()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    draggingH = false
                    true
                }
                else -> false
            }
        }

        layoutParams = WindowManager.LayoutParams(
            dp(142),
            dp(36),
            currentWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dp(offsetX)
            y = effectiveTargetY(isTop = mountStyle == "top-attached")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        try {
            (activeWindowManager ?: windowManager).addView(rootContainer, layoutParams)
        } catch (_: Exception) {
            currentWindowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            activeWindowManager = windowManager
            layoutParams.type = currentWindowType
            try { windowManager.addView(rootContainer, layoutParams) } catch (_: Exception) {}
        }
    }

    private fun effectiveTargetY(isTop: Boolean): Int {
        val base = if (isTop) 0 else dp(offsetY.coerceAtLeast(0))
        return if (!isLandscape && isCollisionTriggered() && (hyperCollisionMode == "left" || hyperCollisionMode == "right")) {
            dp(hyperSideOffsetYDp)
        } else base
    }

    private fun openExpandedPanel() {
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        morphAnimator?.cancel()
        typingActive = false
        setOverlayFocusable(false)
        if (hasUnread()) pendingAckOnCollapse = true
        activeBanner = null
        voicePanelOpen = false
        isExpanded = true
        rootContainer.visibility = View.VISIBLE
        renderState(animate = true)
    }

    private fun setBackdropActive(active: Boolean) {
        if (!::dismissBackdrop.isInitialized) return
        val shouldShow = active
        dismissBackdrop.visibility = if (shouldShow) View.VISIBLE else View.GONE
        val nt = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        backdropParams.flags = if (shouldShow) {
            backdropParams.flags and nt.inv()
        } else {
            backdropParams.flags or nt
        }
        try {
            (activeWindowManager ?: windowManager).updateViewLayout(dismissBackdrop, backdropParams)
        } catch (_: Exception) {
        }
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
            (activeWindowManager ?: windowManager).updateViewLayout(rootContainer, layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun handleIncomingNotification(intent: Intent) {
        val key = intent.getStringExtra(IslandNotificationListener.EXTRA_KEY) ?: return
        val popBanner = intent.getBooleanExtra(IslandNotificationListener.EXTRA_POP_BANNER, true)
        val notif = SavedNotif(
            key = key,
            pkg = intent.getStringExtra(IslandNotificationListener.EXTRA_PKG) ?: "",
            appName = intent.getStringExtra(IslandNotificationListener.EXTRA_APP_NAME) ?: "App",
            title = intent.getStringExtra(IslandNotificationListener.EXTRA_TITLE) ?: "",
            body = intent.getStringExtra(IslandNotificationListener.EXTRA_BODY) ?: "",
            colorHex = intent.getStringExtra(IslandNotificationListener.EXTRA_COLOR) ?: "#FF6900",
            style = intent.getStringExtra(IslandNotificationListener.EXTRA_STYLE) ?: "expanded",
            tagName = intent.getStringExtra(IslandNotificationListener.EXTRA_TAG_NAME) ?: "",
            time = intent.getStringExtra(IslandNotificationListener.EXTRA_TIME) ?: "Ahora",
            canReply = intent.getBooleanExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false),
            unread = true
        )
        history.removeAll { it.key == key }
        history.add(0, notif)
        if (history.size > 20) history.removeAt(history.lastIndex)

        if (popBanner && !isExpanded && notif.style == "expanded") {
            activeBanner = notif
            scheduleBannerTimeout()
        }
        renderState(animate = popBanner)
    }

    private fun scheduleBannerTimeout() {
        currentBannerRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            if (!typingActive) {
                activeBanner = null
                setBackdropActive(isExpanded)
                renderState(animate = true)
            }
        }
        currentBannerRunnable = r
        handler.postDelayed(r, bannerDurationSec.coerceIn(1, 10) * 1000L)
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
        setBackdropActive(false)
        renderState(animate = true)
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(rootContainer.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    private fun hasUnread(): Boolean = history.any { it.unread }
    private fun latestUnread(): SavedNotif? = history.firstOrNull { it.unread }

    private fun updateIslandColors() {
        val adaptiveHex = if (adaptiveAppColorEnabled) adaptiveAppColorHex else null
        val baseHex = if (amoledInSaver && powerSaverActive) "#000000" else bgColorHex
        val rawColor = safeParseColor(baseHex, Color.parseColor("#050507"))
        val alpha = ((bgOpacity.coerceIn(0, 100) / 100f) * 255).toInt()
        rootContainer.bgFillColor = Color.argb(alpha, Color.red(rawColor), Color.green(rawColor), Color.blue(rawColor))

        val unread = latestUnread()
        val showNotifBorder = notifyOverrideBorder &&
            ((activeBanner != null && !isExpanded) ||
                (unread != null && unread.style != "dot-only"))

        rootContainer.isTopAttached =
            (isLandscape && hMode == "top-bar") || (!isLandscape && mountStyle == "top-attached")
        rootContainer.borderStrokePx = dpF(borderThicknessDp)
        rootContainer.isVoiceListening = isVoiceListening
        val baseGlow = if (powerSaverActive) {
            (glowIntensity.coerceAtMost(28)) / 100f
        } else {
            glowIntensity / 100f
        }
        // Keep open-app adaptive border noticeably softer than normal notification glow
        rootContainer.glowFraction = when {
            isVoiceListening -> 0.85f
            !showNotifBorder && adaptiveHex != null -> baseGlow * 0.25f
            else -> baseGlow
        }

        when {
            isVoiceListening -> {
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = Color.parseColor("#38BDF8")
            }
            showNotifBorder -> {
                val colorStr = activeBanner?.colorHex ?: unread?.colorHex ?: idleBorderColor
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = safeParseColor(colorStr, Color.parseColor("#FF6900"))
            }
            adaptiveHex != null -> {
                val c = safeParseColor(adaptiveHex, Color.parseColor("#0E7490"))
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = Color.argb(128, Color.red(c), Color.green(c), Color.blue(c))
            }
            idleBorderMode == "rgb" || idleBorderMode == "aurora" -> {
                rootContainer.borderMode = idleBorderMode
            }
            idleBorderMode == "breathing" -> {
                rootContainer.borderMode = "breathing"
                rootContainer.borderColor = safeParseColor(idleBorderColor, Color.parseColor("#FF6900"))
            }
            idleBorderMode == "solid" -> {
                rootContainer.borderMode = "solid"
                rootContainer.borderColor = safeParseColor(idleBorderColor, Color.parseColor("#FF6900"))
            }
            else -> rootContainer.borderMode = "off"
        }
        rootContainer.invalidate()
    }

    private fun startBorderAnimations() {
        spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = if (idleBorderMode == "aurora") 5200L else 3400L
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

    private fun restartSpinSpeed() {
        spinAnimator?.duration = if (idleBorderMode == "aurora") 5200L else 3400L
    }

    private fun getMorphInterpolator() = when (animPreset) {
        "elastic" -> OvershootInterpolator(1.9f)
        "liquid" -> PathInterpolator(0.16f, 1f, 0.3f, 1f)
        "pulse" -> PathInterpolator(0.34f, 1.56f, 0.64f, 1f)
        "instant" -> AccelerateDecelerateInterpolator()
        else -> OvershootInterpolator(1.1f)
    }

    private fun getMorphDurationMs() = when (animPreset) {
        "liquid" -> 680L
        "pulse" -> 340L
        "instant" -> 220L
        "elastic" -> 460L
        else -> 360L
    }

    private fun getShapeRadiusDp(mode: String): Float = when (mode) {
        "expanded" -> if (shape == "hyperbar") 16f else 28f
        "notif" -> if (shape == "hyperbar") 12f else 30f
        else -> if (shape == "hyperbar") 8f else 999f
    }

    private fun animateWindowSize(targetW: Int, targetH: Int, targetX: Int, targetY: Int, targetR: Float, animate: Boolean) {
        morphAnimator?.cancel()
        layoutParams.gravity = if (isLandscape) {
            when (hMode) {
                "bubble" -> Gravity.TOP or Gravity.START
                "top-bar" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                else -> Gravity.START or Gravity.CENTER_VERTICAL
            }
        } else {
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        if (!animate) {
            layoutParams.width = targetW
            layoutParams.height = targetH
            layoutParams.x = targetX
            layoutParams.y = targetY
            rootContainer.cornerRadiusPx = targetR
            rootContainer.invalidate()
            try {
                (activeWindowManager ?: windowManager).updateViewLayout(rootContainer, layoutParams)
            } catch (_: Exception) {
            }
            return
        }

        val startW = layoutParams.width
        val startH = layoutParams.height
        val startX = layoutParams.x
        val startY = layoutParams.y
        val startR = rootContainer.cornerRadiusPx

        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = getMorphDurationMs()
            interpolator = getMorphInterpolator()
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                layoutParams.width = (startW + (targetW - startW) * f).toInt().coerceAtLeast(dp(22))
                layoutParams.height = (startH + (targetH - startH) * f).toInt().coerceAtLeast(dp(14))
                layoutParams.x = (startX + (targetX - startX) * f).toInt()
                layoutParams.y = (startY + (targetY - startY) * f).toInt()
                rootContainer.cornerRadiusPx = (startR + (targetR - startR) * f).coerceAtLeast(0f)
                rootContainer.invalidate()
                try {
                    (activeWindowManager ?: windowManager).updateViewLayout(rootContainer, layoutParams)
                } catch (_: Exception) {
                }
            }
            start()
        }
    }

    private fun renderState(animate: Boolean) {
        contentHolder.removeAllViews()
        updateIslandColors()

        // Landscape: starts static on camera, drags into floating bubble or snaps to top bar,
        // AND deploys real notification banners + quick panel!
        if (isLandscape) {
            val dm = resources.displayMetrics
            val banner = activeBanner
            when {
                isExpanded -> {
                    rootContainer.pillVisualHeightPx = 0f
                    rootContainer.alignPillTop = false
                    setBackdropActive(true)
                    contentHolder.addView(buildExpandedPanel())
                    val targetW = dp(316).coerceAtMost(dm.widthPixels - dp(24))
                    val targetH = dp(if (history.isEmpty()) 164 else 248).coerceAtMost(dm.heightPixels - dp(20))
                    val targetX = when (hMode) {
                        "bubble" -> (hBubbleX - targetW / 2 + dp(34)).coerceIn(dp(8), (dm.widthPixels - targetW - dp(8)).coerceAtLeast(dp(8)))
                        "top-bar" -> 0
                        else -> dp(9)
                    }
                    val targetY = when (hMode) {
                        "bubble" -> hBubbleY.coerceIn(dp(8), (dm.heightPixels - targetH - dp(8)).coerceAtLeast(dp(8)))
                        "top-bar" -> 0
                        else -> 0
                    }
                    animateWindowSize(targetW, targetH, targetX, targetY, dpF(getShapeRadiusDp("expanded")), animate)
                }
                banner != null -> {
                    rootContainer.pillVisualHeightPx = 0f
                    rootContainer.alignPillTop = false
                    setBackdropActive(true)
                    contentHolder.addView(buildIncomingBanner(banner))
                    val targetW = dp(296).coerceAtMost(dm.widthPixels - dp(24))
                    val targetH = dp(116)
                    val targetX = when (hMode) {
                        "bubble" -> (hBubbleX - targetW / 2 + dp(34)).coerceIn(dp(8), (dm.widthPixels - targetW - dp(8)).coerceAtLeast(dp(8)))
                        "top-bar" -> 0
                        else -> dp(9)
                    }
                    val targetY = when (hMode) {
                        "bubble" -> hBubbleY.coerceIn(dp(8), (dm.heightPixels - targetH - dp(8)).coerceAtLeast(dp(8)))
                        "top-bar" -> 0
                        else -> 0
                    }
                    animateWindowSize(targetW, targetH, targetX, targetY, dpF(getShapeRadiusDp("notif")), animate)
                }
                else -> {
                    setBackdropActive(false)
                    val unread = latestUnread()
                    val (w, h, x, y) = when (hMode) {
                        "bubble" -> arrayOf(dp(68), dp(30), hBubbleX.coerceIn(dp(4), dm.widthPixels - dp(72)), hBubbleY.coerceIn(dp(4), dm.heightPixels - dp(34)))
                        "top-bar" -> arrayOf(
                            dp(120),
                            dp(if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) 22 else 40),
                            0,
                            if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) 0 else dp(10)
                        )
                        else -> arrayOf(dp(32), dp(if (unread != null) 58 else 46), dp(9), 0)
                    }
                    rootContainer.pillVisualHeightPx = if (hMode == "top-bar" && currentWindowType != WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) dpF(20f) else 0f
                    rootContainer.alignPillTop = (hMode == "top-bar")
                    if (unread != null) {
                        val dot = View(this).apply {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(safeParseColor(unread.colorHex, Color.parseColor("#E5732D")))
                            }
                        }
                        val grav = if (hMode == "camera") Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.CENTER
                        contentHolder.addView(
                            dot,
                            FrameLayout.LayoutParams(dp(10), dp(10), grav).apply {
                                if (hMode == "camera") bottomMargin = dp(8)
                            }
                        )
                    }
                    animateWindowSize(w, h, x, y, dpF(getShapeRadiusDp("collapsed")), animate = false)
                }
            }
            return
        }

        val banner = activeBanner
        when {
            isExpanded -> {
                rootContainer.pillVisualHeightPx = 0f
                rootContainer.alignPillTop = false
                setBackdropActive(true)
                contentHolder.addView(buildExpandedPanel())
                val targetW = dp(if (mountStyle == "top-attached") 336 else 322)
                val targetH = dp(if (history.isEmpty()) 228 else 388)
                val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY.coerceAtLeast(0))
                animateWindowSize(targetW, targetH, 0, targetY, dpF(getShapeRadiusDp("expanded")), animate)
            }
            banner != null -> {
                rootContainer.pillVisualHeightPx = 0f
                rootContainer.alignPillTop = false
                setBackdropActive(true)
                contentHolder.addView(buildIncomingBanner(banner))
                val targetW = dp(if (mountStyle == "top-attached") 304 else 278)
                val targetH = dp(126)
                val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY.coerceAtLeast(0))
                animateWindowSize(targetW, targetH, 0, targetY, dpF(getShapeRadiusDp("notif")), animate)
            }
            else -> {
                setBackdropActive(false)
                val unread = latestUnread()
                val sideModeActive = isCollisionTriggered() && (hyperCollisionMode == "left" || hyperCollisionMode == "right")
                if (sideModeActive) {
                    val sw = hyperSideWidthDp
                    val sh = hyperSideHeightDp
                    val touchH = if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) sh else (sh + 14).coerceAtLeast(36)
                    rootContainer.pillVisualHeightPx = if (touchH > sh) dpF(sh.toFloat()) else 0f
                    rootContainer.alignPillTop = true
                    if (unread != null) {
                        val dotDp = (minOf(sw, sh) * 0.34f).toInt().coerceIn(6, 12)
                        val dotPx = dp(dotDp)
                        contentHolder.addView(
                            View(this).apply {
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor(safeParseColor(unread.colorHex, Color.parseColor("#E5732D")))
                                }
                            },
                            FrameLayout.LayoutParams(dotPx, dotPx, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                                topMargin = dp(((sh - dotDp) / 2).coerceAtLeast(1))
                            }
                        )
                    }
                    val sideSign = if (hyperCollisionMode == "left") -1 else 1
                    val sideR = (minOf(sw, sh) / 2f) * (hyperSideRadiusPct / 100f)
                    animateWindowSize(dp(sw), dp(touchH), dp(sideSign * hyperSideOffsetXDp), dp(hyperSideOffsetYDp), dpF(sideR), animate)
                } else {
                    val visualW = (142 * (widthScale / 100f)).toInt().coerceAtLeast(36)
                    val visualH = (28 * (heightScale / 100f)).toInt().coerceAtLeast(14)
                    val extraLip = if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) 0 else 18
                    val touchH = (visualH + extraLip).coerceAtLeast(if (extraLip > 0) 44 else visualH)
                    rootContainer.pillVisualHeightPx = if (touchH > visualH) dpF(visualH.toFloat()) else 0f
                    rootContainer.alignPillTop = true
                    if (unread != null) {
                        val dotPx = dp(if (visualH < 20) 6 else 10)
                        val dot = View(this).apply {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(safeParseColor(unread.colorHex, Color.parseColor("#E5732D")))
                            }
                        }
                        contentHolder.addView(
                            dot,
                            FrameLayout.LayoutParams(
                                dotPx,
                                dotPx,
                                if (widthScale < 45) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.START
                            ).apply {
                                topMargin = dp(((visualH - (if (visualH < 20) 6 else 10)) / 2).coerceAtLeast(1))
                                if (widthScale >= 45) leftMargin = dp(10)
                            }
                        )
                    }
                    val targetY = if (mountStyle == "top-attached") 0 else dp(offsetY.coerceAtLeast(0))
                    animateWindowSize(dp(visualW), dp(touchH), dp(offsetX), targetY, dpF(getShapeRadiusDp("collapsed")), animate)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildIncomingBanner(notif: SavedNotif): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener {
                if (!typingActive) {
                    notif.unread = false
                    IslandNotificationListener.openNotificationDirectly(this@IslandOverlayService, notif.key, notif.pkg)
                    collapseIsland(clearPending = false)
                }
            }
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
            setTypeface(typeface, Typeface.BOLD)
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
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })

        wrapper.addView(TextView(this).apply {
            text = notif.body
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            maxLines = 1
        })

        wrapper.addView(buildReplyRow(notif))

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

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpandedPanel(): View {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener {
                if (!typingActive) collapseIsland(clearPending = true)
            }
        }

        if (voicePanelOpen) {
            return buildVoiceAssistantView(outer)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(TextView(this).apply {
            text = "Panel rápido"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (voiceEnabled) {
            topBar.addView(TextView(this).apply {
                text = "Voz"
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(999f)
                    setColor(Color.parseColor("#3338BDF8"))
                }
                setOnClickListener {
                    voicePanelOpen = true
                    renderState(animate = false)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                rightMargin = dp(6)
            })
        }

        if (history.isNotEmpty()) {
            topBar.addView(TextView(this).apply {
                text = "Borrar (${history.size})"
                setTextColor(Color.parseColor("#FCA5A5"))
                textSize = 11f
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(8f)
                    setColor(Color.parseColor("#33EF4444"))
                }
                setOnClickListener { dismissAll() }
            })
        }
        outer.addView(topBar)

        // Real interactive Quick Controls on your Xiaomi!
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(8))
        }
        controls.addView(quickTile(if (torchOn) "Linterna ON" else "Linterna", torchOn) {
            toggleTorch()
            renderState(animate = false)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })

        controls.addView(quickTile("Wi-Fi", false) {
            collapseIsland(clearPending = true)
            try {
                val i = Intent(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
                    else Settings.ACTION_WIFI_SETTINGS
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (_: Exception) {
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })

        controls.addView(quickTile("Sonido", false) {
            toggleRinger()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })

        controls.addView(quickTile("Ajustes", false) {
            collapseIsland(clearPending = true)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        outer.addView(controls)

        // User quick app shortcuts inside expanded island
        try {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val scRaw = prefs.getString("shortcutsJson", null)
            val scPairs = mutableListOf<Triple<String, String, String>>()
            if (!scRaw.isNullOrEmpty()) {
                val arr = JSONArray(scRaw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optBoolean("showInPanel", true)) {
                        scPairs.add(Triple(o.optString("label", "App"), o.optString("appName", ""), o.optString("color", "#E5732D")))
                    }
                }
            } else {
                IslandDefaults.DEFAULT_SHORTCUTS.filter { it.showInPanel }.forEach {
                    scPairs.add(Triple(it.label, it.appName, it.colorHex))
                }
            }
            if (scPairs.isNotEmpty()) {
                val scRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(8))
                }
                scPairs.take(4).forEachIndexed { idx, (lbl, app, hex) ->
                    scRow.addView(TextView(this).apply {
                        text = lbl
                        gravity = Gravity.CENTER
                        maxLines = 1
                        textSize = 10f
                        setTextColor(Color.WHITE)
                        setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(6), dp(6), dp(6), dp(6))
                        background = GradientDrawable().apply {
                            cornerRadius = dpF(10f)
                            val c = safeParseColor(hex, Color.parseColor("#E5732D"))
                            setColor(Color.argb(65, Color.red(c), Color.green(c), Color.blue(c)))
                            setStroke(dp(1), Color.argb(140, Color.red(c), Color.green(c), Color.blue(c)))
                        }
                        setOnClickListener {
                            collapseIsland(clearPending = false)
                            if (app.lowercase(Locale.ROOT).contains("linterna")) toggleTorch()
                            else if (!launchAppByName(app.ifEmpty { lbl })) {
                                Toast.makeText(this@IslandOverlayService, "No encontré $lbl", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < minOf(scPairs.size, 4) - 1) rightMargin = dp(5)
                    })
                }
                outer.addView(scRow)
            }
            // Pending reminder / latest note strip
            val remRaw = prefs.getString("remindersJson", null)
            var topRemTitle: String? = null
            if (!remRaw.isNullOrEmpty()) {
                val rArr = JSONArray(remRaw)
                for (i in 0 until rArr.length()) {
                    val o = rArr.getJSONObject(i)
                    if (!o.optBoolean("completed", false)) {
                        topRemTitle = "${o.optString("dueTime", "")} · ${o.optString("title", "")}".trim(' ', '·')
                        break
                    }
                }
            }
            val notesRaw = prefs.getString("quickNotesJson", null)
            var topNote: String? = null
            if (!notesRaw.isNullOrEmpty()) {
                val nArr = JSONArray(notesRaw)
                if (nArr.length() > 0) topNote = nArr.getJSONObject(0).optString("text", "")
            }
            if (!topRemTitle.isNullOrEmpty() || !topNote.isNullOrEmpty()) {
                outer.addView(TextView(this).apply {
                    text = if (!topRemTitle.isNullOrEmpty()) "Tarea: $topRemTitle" else "Nota: $topNote"
                    maxLines = 1
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 10.5f
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        cornerRadius = dpF(10f)
                        setColor(Color.parseColor("#24FFFFFF"))
                    }
                    setOnClickListener {
                        collapseIsland(clearPending = false)
                        startActivity(Intent(this@IslandOverlayService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                })
            }
        } catch (_: Exception) {
        }

        if (history.isEmpty()) {
            outer.addView(TextView(this).apply {
                text = "Sin notificaciones. Toca afuera para cerrar."
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 11f
                setPadding(0, dp(4), 0, dp(2))
            })
            return outer
        }

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val cardAlpha = ((notifOpacity.coerceIn(10, 100) / 100f) * 255).toInt()
        history.take(6).forEach { notif ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(14f)
                    setColor(Color.argb(cardAlpha, 22, 26, 36))
                    setStroke(dp(1), Color.parseColor("#26FFFFFF"))
                }
                // Tap card to open the real app & exact chat!
                setOnClickListener {
                    if (!typingActive) {
                        notif.unread = false
                        IslandNotificationListener.openNotificationDirectly(this@IslandOverlayService, notif.key, notif.pkg)
                        collapseIsland(clearPending = false)
                    }
                }
            }
            var cardStartX = 0f
            card.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { cardStartX = event.rawX; false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - cardStartX
                        if (abs(dx) > dp(14)) { v.translationX = dx; true } else false
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val dx = event.rawX - cardStartX
                        if (abs(dx) > dp(72)) { dismissSingle(notif); true }
                        else { v.animate().translationX(0f).setDuration(160).start(); false }
                    }
                    else -> false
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
                setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this).apply {
                text = "Quitar"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 10f
                setPadding(dp(6), dp(2), dp(2), dp(2))
                setOnClickListener { dismissSingle(notif) }
            })
            card.addView(row)
            card.addView(TextView(this).apply {
                text = notif.title
                setTextColor(Color.WHITE)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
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

    private fun buildVoiceAssistantView(outer: LinearLayout): View {
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = "← Volver"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 11f
            setOnClickListener {
                stopManualVoice()
                voicePanelOpen = false
                renderState(animate = false)
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(TextView(this).apply {
            text = "$voiceWakeWord · Voz"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
        })
        outer.addView(topRow)

        val micBtn = TextView(this).apply {
            text = if (isVoiceListening) "Escuchando... (Toca para detener)" else "Toca para hablar"
            gravity = Gravity.CENTER
            setTextColor(if (isVoiceListening) Color.BLACK else Color.WHITE)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setColor(Color.parseColor(if (isVoiceListening) "#38BDF8" else "#FF6900"))
            }
            setOnClickListener {
                if (isVoiceListening) stopManualVoice() else startManualVoiceListen()
                renderState(animate = false)
            }
        }
        outer.addView(micBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
            bottomMargin = dp(8)
        })

        outer.addView(TextView(this).apply {
            text = voiceStatusText
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 11f
        })

        outer.addView(TextView(this).apply {
            text = "Sugerencias:"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
            setPadding(0, dp(10), 0, dp(4))
        })

        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        voiceCommands.take(6).forEach { cmd ->
            col.addView(TextView(this).apply {
                text = "“${cmd.phrase}”  ·  ${cmd.label}"
                setTextColor(Color.WHITE)
                textSize = 11f
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(10f)
                    setColor(Color.parseColor("#24FFFFFF"))
                }
                setOnClickListener {
                    executeVoiceCommand("$voiceWakeWord ${cmd.phrase}")
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            })
        }
        scroll.addView(col)
        outer.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    private fun loadVoicePreferences() {
        val p = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        voiceEnabled = p.getBoolean("voiceEnabled", VoiceDefaults.ENABLED)
        voiceWakeWord = p.getString("voiceWakeWord", VoiceDefaults.WAKE_WORD) ?: VoiceDefaults.WAKE_WORD
        voiceWakeEnabled = p.getBoolean("voiceWakeEnabled", VoiceDefaults.WAKE_WORD_ENABLED)
        voiceStrictNoiseFilter = p.getBoolean("voiceStrictNoiseFilter", true)
        voiceGender = p.getString("voiceGender", VoiceDefaults.VOICE_GENDER) ?: VoiceDefaults.VOICE_GENDER
        voiceCommands.clear()
        val raw = p.getString("voiceCommandsJson", null)
        if (raw.isNullOrEmpty()) {
            voiceCommands.addAll(VoiceDefaults.COMMANDS)
        } else {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    voiceCommands.add(VoiceCmdDefault(
                        phrase = o.optString("phrase", ""),
                        label = o.optString("label", ""),
                        actionType = o.optString("actionType", "open-app"),
                        targetValue = o.optString("targetValue", "")
                    ))
                }
            } catch (_: Exception) {
                voiceCommands.addAll(VoiceDefaults.COMMANDS)
            }
        }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("es", "MX")
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun speak(text: String) {
        try {
            tts?.setPitch(if (voiceGender == "male") 0.78f else 1.15f)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "isla_tts")
        } catch (_: Exception) {
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun setListeningHalo(active: Boolean) {
        isVoiceListening = active
        if (active) {
            if (haloAnimator == null) {
                haloAnimator = ValueAnimator.ofFloat(0.45f, 1f).apply {
                    duration = 700L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener {
                        rootContainer.haloPulse = it.animatedValue as Float
                        rootContainer.invalidate()
                    }
                    start()
                }
            } else if (haloAnimator?.isRunning != true) {
                haloAnimator?.start()
            }
        } else {
            haloAnimator?.cancel()
            rootContainer.haloPulse = 0f
        }
        updateIslandColors()
    }

    private fun startManualVoiceListen() {
        if (!hasMicPermission()) {
            voiceStatusText = "Concede permiso de micrófono en la pestaña Asistente."
            renderState(animate = false)
            return
        }
        stopWakeListeningLoop()
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        voiceStatusText = "Escuchando..."
                        setListeningHalo(true)
                        renderState(animate = false)
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        voiceStatusText = "No se escuchó. Toca una sugerencia."
                        setListeningHalo(false)
                        if (voiceEnabled && voiceWakeEnabled) scheduleWakeListening(2800L)
                        renderState(animate = false)
                    }
                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = list?.firstOrNull().orEmpty()
                        setListeningHalo(false)
                        if (text.isNotEmpty()) executeVoiceCommand(text)
                        if (voiceEnabled && voiceWakeEnabled) scheduleWakeListening(2800L)
                        renderState(animate = false)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                startListening(intent)
            }
        } catch (_: Exception) {
            setListeningHalo(false)
            voiceStatusText = "Reconocimiento de voz no disponible."
            renderState(animate = false)
        }
    }

    private fun stopManualVoice() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        setListeningHalo(false)
    }

    private fun normalizeVoiceText(raw: String): String {
        val noAccents = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("[\\p{InCombiningDiacriticalMarks}]"), "")
        return noAccents.replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun scheduleWakeListening(delayMs: Long) {
        wakeRetryRunnable?.let { handler.removeCallbacks(it) }
        if (!voiceEnabled || !voiceWakeEnabled || !hasMicPermission() || isVoiceListening) return
        val r = Runnable { startWakeListeningLoop() }
        wakeRetryRunnable = r
        handler.postDelayed(r, delayMs)
    }

    private fun startWakeListeningLoop() {
        if (!isRunning || !voiceEnabled || !voiceWakeEnabled || !hasMicPermission() || isVoiceListening) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive || (isCollisionTriggered() && hyperCollisionMode == "hide")) {
            scheduleWakeListening(5000L)
            return
        }
        try {
            wakeRecognizer?.cancel()
            wakeRecognizer?.destroy()
            wakeRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        val backoff = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> 6000L
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 3200L
                            else -> 4000L
                        }
                        scheduleWakeListening(backoff)
                    }
                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val rawSpoken = list?.firstOrNull().orEmpty()
                        val confidence = if (scores != null && scores.isNotEmpty()) scores[0] else -1f
                        val minConfidence = if (voiceStrictNoiseFilter) 0.72f else 0.56f
                        val confidenceOk = confidence < 0f || confidence >= minConfidence

                        val spokenNorm = normalizeVoiceText(rawSpoken)
                        val wakeNorm = normalizeVoiceText(voiceWakeWord)
                        val wakeMatched = wakeNorm.length >= 2 &&
                            Regex("\\b${Regex.escape(wakeNorm)}\\b").containsMatchIn(spokenNorm)

                        // Anti-noise guard: require exact whole-word wake name + confidence + real command phrase!
                        if (confidenceOk && wakeMatched) {
                            val afterWake = spokenNorm.replace(Regex("\\b${Regex.escape(wakeNorm)}\\b"), " ").trim()
                            val hasCommand = voiceCommands.any { cmd ->
                                val pn = normalizeVoiceText(cmd.phrase)
                                pn.isNotEmpty() && afterWake.contains(pn)
                            }
                            if (hasCommand) {
                                setListeningHalo(true)
                                executeVoiceCommand(rawSpoken)
                                handler.postDelayed({ setListeningHalo(false) }, 1600L)
                            }
                        }
                        scheduleWakeListening(2800L)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
                }
                startListening(intent)
            }
        } catch (_: Exception) {
            scheduleWakeListening(5000L)
        }
    }

    private fun stopWakeListeningLoop() {
        wakeRetryRunnable?.let { handler.removeCallbacks(it) }
        wakeRetryRunnable = null
        try {
            wakeRecognizer?.cancel()
            wakeRecognizer?.destroy()
        } catch (_: Exception) {
        }
        wakeRecognizer = null
    }

    private fun executeVoiceCommand(rawText: String) {
        val norm = normalizeVoiceText(rawText)
        val wakeNorm = normalizeVoiceText(voiceWakeWord)
        val stripped = if (wakeNorm.isNotEmpty() && Regex("\\b${Regex.escape(wakeNorm)}\\b").containsMatchIn(norm)) {
            norm.replace(Regex("\\b${Regex.escape(wakeNorm)}\\b"), " ").replace(Regex("\\s+"), " ").trim()
        } else norm

        val matched = voiceCommands.firstOrNull {
            val pn = normalizeVoiceText(it.phrase)
            pn.isNotEmpty() && (stripped.contains(pn) || norm.contains(pn))
        }
        if (matched == null) {
            voiceStatusText = "No reconocí: “$rawText”"
            renderState(animate = false)
            return
        }
        var reply = matched.label
        when (matched.actionType) {
            "open-app" -> {
                val appLabel = matched.targetValue.ifEmpty { stripped.removePrefix("abre ").trim() }
                if (launchAppByName(appLabel)) {
                    reply = "Abriendo $appLabel"
                    collapseIsland(clearPending = false)
                } else {
                    reply = "No encontré $appLabel instalada"
                }
            }
            "flashlight-on" -> { setTorchState(true); reply = "Linterna encendida" }
            "flashlight-off" -> { setTorchState(false); reply = "Linterna apagada" }
            "wifi-panel" -> {
                try {
                    startActivity(Intent(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
                reply = "Abriendo Wi-Fi"
            }
            "silent-mode" -> { setRingerMode(AudioManager.RINGER_MODE_VIBRATE); reply = "Modo silencio activado" }
            "sound-normal" -> { setRingerMode(AudioManager.RINGER_MODE_NORMAL); reply = "Sonido normal activado" }
            "clear-notifications" -> { dismissAll(); reply = "Notificaciones eliminadas" }
            "open-settings" -> {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                reply = "Abriendo ajustes"
            }
        }
        voiceStatusText = reply
        speak(reply)
        Toast.makeText(this, reply, Toast.LENGTH_SHORT).show()
    }

    private fun setTorchState(enable: Boolean) {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            torchOn = enable
            cm.setTorchMode(id, enable)
        } catch (_: Exception) {
        }
    }

    private fun setRingerMode(mode: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.ringerMode = mode
        } catch (_: Exception) {
        }
    }

    private fun launchAppByName(query: String): Boolean {
        val q = query.lowercase().trim()
        val known = mapOf(
            "facebook" to "com.facebook.katana",
            "whatsapp" to "com.whatsapp",
            "youtube" to "com.google.android.youtube",
            "instagram" to "com.instagram.android",
            "telegram" to "org.telegram.messenger",
            "spotify" to "com.spotify.music",
            "chrome" to "com.android.chrome",
            "gmail" to "com.google.android.gm",
            "tiktok" to "com.zhiliaoapp.musically"
        )
        known.entries.firstOrNull { q.contains(it.key) }?.value?.let { pkg ->
            packageManager.getLaunchIntentForPackage(pkg)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
                return true
            }
        }
        return try {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val hit = packageManager.queryIntentActivities(main, 0).firstOrNull {
                it.loadLabel(packageManager).toString().lowercase().contains(q)
            }
            if (hit != null) {
                packageManager.getLaunchIntentForPackage(hit.activityInfo.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun quickTile(label: String, active: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        textSize = 10f
        setTextColor(if (active) Color.BLACK else Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(4), dp(10), dp(4), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dpF(12f)
            setColor(if (active) Color.parseColor("#FF6900") else Color.parseColor("#24FFFFFF"))
        }
        setOnClickListener { onClick() }
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo controlar la linterna.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleRinger() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val next = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_VIBRATE
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            am.ringerMode = next
            Toast.makeText(
                this,
                if (next == AudioManager.RINGER_MODE_VIBRATE) "Modo vibración" else "Sonido normal",
                Toast.LENGTH_SHORT
            ).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Activa permiso No molestar para cambiar sonido.", Toast.LENGTH_SHORT).show()
        }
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
            setTypeface(typeface, Typeface.BOLD)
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
        IslandNotificationListener.replyDirectly(notif.key, text)
        Toast.makeText(this, "Respuesta enviada.", Toast.LENGTH_SHORT).show()
        setOverlayFocusable(false)
        hideKeyboard()
        renderState(animate = false)
    }

    private fun dismissSingle(notif: SavedNotif) {
        history.removeAll { it.key == notif.key }
        if (activeBanner?.key == notif.key) activeBanner = null
        IslandNotificationListener.dismissDirectly(notif.key)
        setBackdropActive(isExpanded)
        renderState(animate = true)
    }

    private fun dismissAll() {
        val keys = history.map { it.key }
        history.clear()
        activeBanner = null
        IslandNotificationListener.dismissAllDirectly(keys)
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
        var bgFillColor: Int = Color.parseColor("#EB050507")
        var borderColor: Int = Color.parseColor("#FF6900")
        var borderMode: String = "off"
        var borderStrokePx: Float = 4f
        var cornerRadiusPx: Float = 36f
        var isTopAttached: Boolean = false
        var glowFraction: Float = 0.7f
        var spinAngle: Float = 0f
        var breathAlpha: Float = 1f
        var isVoiceListening: Boolean = false
        var haloPulse: Float = 0f
        var pillVisualHeightPx: Float = 0f
        var alignPillTop: Boolean = true

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val path = Path()
        private val rect = RectF()
        private val shaderMatrix = Matrix()
        private val rgbColors = intArrayOf(
            Color.parseColor("#FF0055"), Color.parseColor("#FF8800"), Color.parseColor("#FFEE00"),
            Color.parseColor("#00E676"), Color.parseColor("#00B0FF"), Color.parseColor("#7C4DFF"),
            Color.parseColor("#FF00CC"), Color.parseColor("#FF0055")
        )
        private val auroraColors = intArrayOf(
            Color.parseColor("#06B6D4"), Color.parseColor("#6366F1"), Color.parseColor("#EC4899"),
            Color.parseColor("#10B981"), Color.parseColor("#8B5CF6"), Color.parseColor("#06B6D4")
        )

        init { setWillNotDraw(false) }

        override fun dispatchDraw(canvas: Canvas) {
            val inset = borderStrokePx / 2f
            val usePillH = pillVisualHeightPx > 0f && pillVisualHeightPx < height
            val topY = when {
                isTopAttached -> -borderStrokePx
                usePillH && alignPillTop -> inset
                usePillH -> (height - pillVisualHeightPx) / 2f
                else -> inset
            }
            val botY = when {
                usePillH -> topY + pillVisualHeightPx
                else -> height - inset
            }
            rect.set(inset, topY.coerceAtLeast(if (isTopAttached) -borderStrokePx else inset), width - inset, botY.coerceAtMost(height - inset))
            val maxR = minOf(rect.width(), rect.height()) / 2f
            val r = cornerRadiusPx.coerceIn(0f, maxR)
            val topR = if (isTopAttached) 0f else r
            val radii = floatArrayOf(topR, topR, topR, topR, r, r, r, r)
            path.reset()
            path.addRoundRect(rect, radii, Path.Direction.CW)

            if (isVoiceListening) {
                val p = if (haloPulse > 0f) haloPulse else 0.75f
                glowPaint.shader = null
                glowPaint.color = Color.parseColor("#38BDF8")
                glowPaint.strokeWidth = borderStrokePx + 14f * p
                glowPaint.alpha = (165 * p).toInt().coerceIn(50, 190)
                canvas.drawPath(path, glowPaint)
            } else if (borderMode != "off" && glowFraction > 0f) {
                glowPaint.strokeWidth = borderStrokePx + glowFraction * 12f
                glowPaint.alpha = (glowFraction * 115).toInt().coerceIn(0, 150)
                glowPaint.color = borderColor
                glowPaint.shader = null
                if (borderMode == "breathing") glowPaint.alpha = (glowPaint.alpha * breathAlpha).toInt()
                canvas.drawPath(path, glowPaint)
            }

            // Explicit filled roundRect guarantees background color paints identically across HyperOS GPUs
            bgPaint.shader = null
            bgPaint.color = bgFillColor
            canvas.drawRoundRect(rect, r, r, bgPaint)

            val save = canvas.save()
            canvas.clipPath(path)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)

            if (borderMode != "off") {
                borderPaint.strokeWidth = borderStrokePx
                when (borderMode) {
                    "rgb", "aurora" -> {
                        val shader = SweepGradient(
                            rect.centerX(), rect.centerY(),
                            if (borderMode == "rgb") rgbColors else auroraColors, null
                        )
                        shaderMatrix.setRotate(spinAngle, rect.centerX(), rect.centerY())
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
                        borderPaint.alpha = Color.alpha(borderColor).coerceAtLeast(120)
                    }
                }
                canvas.drawPath(path, borderPaint)
            }
        }
    }

    companion object {
        @Volatile var isRunning: Boolean = false
        @Volatile var liveInstance: IslandOverlayService? = null
        const val PREFS_NAME = "isla_note_prefs"
        const val ACTION_INCOMING_NOTIF = "com.islanote.overlay.ACTION_INCOMING_NOTIF"
        const val ACTION_RELOAD_PREFS = "com.islanote.overlay.ACTION_RELOAD_PREFS"
        const val ACTION_EXPAND_TOGGLE = "com.islanote.overlay.ACTION_EXPAND_TOGGLE"
        const val ACTION_RESET_H = "com.islanote.overlay.ACTION_RESET_H"
        const val ACTION_XIAOMI_ISLAND_STATE = "com.islanote.overlay.ACTION_XIAOMI_ISLAND_STATE"
        const val ACTION_TEST_COLLISION = "com.islanote.overlay.ACTION_TEST_COLLISION"
        const val ACTION_STOP = "com.islanote.overlay.ACTION_STOP"
    }
}
