package com.islanote.overlay

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    // Calm HyperOS dark studio palette
    private val cBg = "#0B0D12"
    private val cCard = "#14171F"
    private val cCardStroke = "#222733"
    private val cControl = "#1C212C"
    private val cControlStroke = "#2A3140"
    private val cAccent = "#E5732D"
    private val cText = "#F1F5F9"
    private val cTextSub = "#94A3B8"
    private val cTextMuted = "#64748B"
    private val cOk = "#34D399"
    private val cOkSoft = "#1F34D399"
    private val cWarn = "#FBBF24"
    private val cDanger = "#F87171"

    private lateinit var prefs: SharedPreferences
    private lateinit var statusDot: View
    private lateinit var statusLabel: TextView
    private lateinit var powerToggleBtn: TextView
    private lateinit var permOverlayBadge: TextView
    private lateinit var permA11yBadge: TextView
    private lateinit var permNotifBadge: TextView
    private lateinit var permBatteryBadge: TextView
    private lateinit var permUsageBadge: TextView
    private lateinit var permMicBadge: TextView

    private lateinit var previewStage: FrameLayout
    private lateinit var previewPill: View
    private lateinit var previewXiaomiPill: View
    private lateinit var bgHexInput: EditText
    private lateinit var bgPreviewNote: TextView
    private var bgOpacitySeek: SeekBar? = null
    private var bgOpacityValTv: TextView? = null
    private lateinit var collisionSideWrap: LinearLayout
    private lateinit var wakeSettingsWrap: LinearLayout

    private lateinit var tagsListWrap: LinearLayout
    private lateinit var rulesListWrap: LinearLayout
    private lateinit var notesListWrap: LinearLayout
    private lateinit var remindersListWrap: LinearLayout
    private lateinit var shortcutsListWrap: LinearLayout
    private lateinit var cmdListWrap: LinearLayout

    private lateinit var tabScroll: HorizontalScrollView
    private lateinit var contentScroll: ScrollView
    private val tabContainers = mutableListOf<LinearLayout>()
    private val tabButtons = mutableListOf<TextView>()
    private var currentTabIndex = 0
    private var torchTestOn = false
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeEligible = false
    private var swipingHorizontally = false

    // Distinct, visible background colors
    private val bgSwatches = listOf(
        "#090A0F", "#27272A", "#334155",
        "#1E3A8A", "#3730A3", "#065F46",
        "#881337", "#9A3412", "#E2E8F0"
    )
    private val borderSwatches = listOf(
        "#E5732D", "#34D399", "#38BDF8", "#818CF8", "#F472B6", "#F8FAFC", "#F87171"
    )
    private val itemSwatches = listOf(
        "#E5732D", "#34D399", "#38BDF8", "#818CF8", "#F472B6", "#FBBF24", "#F87171"
    )

    @SuppressLint("BatteryLife")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(IslandOverlayService.PREFS_NAME, Context.MODE_PRIVATE)
        window.statusBarColor = Color.parseColor(cBg)
        window.navigationBarColor = Color.parseColor(cBg)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
            }
        }

        val rootFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(cBg))
            setPadding(dp(16), dp(36), dp(16), 0)
        }

        // Refined compact header with single Activar / Detener pill
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(14))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "Isla Note"
            setTextColor(Color.parseColor(cText))
            textSize = 21f
            setTypeface(typeface, Typeface.BOLD)
        })
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        statusDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(cTextMuted))
            }
        }
        statusRow.addView(statusDot, LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(6) })
        statusLabel = TextView(this).apply {
            text = "Redmi Note 14 Pro+ · Detenida"
            setTextColor(Color.parseColor(cTextSub))
            textSize = 11.5f
        }
        statusRow.addView(statusLabel)
        titleCol.addView(statusRow)
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        powerToggleBtn = TextView(this).apply {
            text = "Activar"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(9), dp(16), dp(9))
            setOnClickListener {
                if (IslandOverlayService.isRunning) {
                    stopService(Intent(this@MainActivity, IslandOverlayService::class.java))
                    Toast.makeText(this@MainActivity, "Isla detenida", Toast.LENGTH_SHORT).show()
                } else {
                    if (ensureServiceRunning()) {
                        Toast.makeText(this@MainActivity, "Isla Note activa", Toast.LENGTH_SHORT).show()
                    }
                }
                statusLabel.postDelayed({ refreshStatus() }, 280)
            }
        }
        header.addView(powerToggleBtn)
        rootFrame.addView(header)

        // Calm horizontally-scrollable 8-tab pill bar
        tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = cardDrawable(cCard, cCardStroke, 12f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val labels = listOf("Control", "Diseño", "Apps", "Notas", "Tareas", "Accesos", "Asistente", "Batería")
        labels.forEachIndexed { idx, label ->
            val tv = TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(13), dp(8), dp(13), dp(8))
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(tv)
            tabBar.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx < labels.lastIndex) rightMargin = dp(3)
            })
        }
        tabScroll.addView(tabBar)
        rootFrame.addView(tabScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })

        contentScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val contentWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(36))
        }

        tabContainers.add(buildControlTab())
        tabContainers.add(buildDesignTab())
        tabContainers.add(buildAppsTab())
        tabContainers.add(buildNotesTab())
        tabContainers.add(buildRemindersTab())
        tabContainers.add(buildShortcutsTab())
        tabContainers.add(buildAssistantTab())
        tabContainers.add(buildBatteryTab())

        tabContainers.forEach { contentWrap.addView(it) }
        contentScroll.addView(contentWrap)
        rootFrame.addView(contentScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(rootFrame)
        selectTab(0)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        updateLivePreview()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    private fun refreshStatus() {
        val running = IslandOverlayService.isRunning
        (statusDot.background as? GradientDrawable)?.setColor(Color.parseColor(if (running) cOk else cTextMuted))
        val a11yOk = isAccessibilityServiceEnabled()
        statusLabel.text = when {
            running && a11yOk -> "Activa · Toque directo en cámara"
            running -> "Activa · HyperOS"
            else -> "Detenida · HyperOS"
        }

        powerToggleBtn.text = if (running) "Detener" else "Activar"
        powerToggleBtn.setTextColor(Color.parseColor(if (running) cText else "#FFFFFF"))
        powerToggleBtn.background = if (running) {
            cardDrawable(cControl, cControlStroke, 999f)
        } else {
            roundRect(cAccent, 999f)
        }

        val overlayOk = Settings.canDrawOverlays(this)
        val notifOk = isNotificationServiceEnabled()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        val usageOk = hasUsageStatsPermission()
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        if (::permOverlayBadge.isInitialized) styleBadge(permOverlayBadge, overlayOk)
        if (::permA11yBadge.isInitialized) styleBadge(permA11yBadge, a11yOk, optional = true)
        if (::permNotifBadge.isInitialized) styleBadge(permNotifBadge, notifOk)
        if (::permBatteryBadge.isInitialized) styleBadge(permBatteryBadge, batteryOk)
        if (::permUsageBadge.isInitialized) styleBadge(permUsageBadge, usageOk, optional = true)
        if (::permMicBadge.isInitialized) styleBadge(permMicBadge, micOk, optional = true)
    }

    private fun styleBadge(tv: TextView, granted: Boolean, optional: Boolean = false) {
        if (granted) {
            tv.text = "Listo"
            tv.setTextColor(Color.parseColor(cOk))
            tv.background = roundRect(cOkSoft, 999f)
        } else {
            tv.text = if (optional) "Opcional" else "Activar"
            tv.setTextColor(Color.parseColor(if (optional) cTextSub else cWarn))
            tv.background = cardDrawable(cControl, cControlStroke, 999f)
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        if (IslandAccessibilityService.instance != null) return true
        val expected = "$packageName/${IslandAccessibilityService::class.java.canonicalName}"
        val flat = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        if (!flat.isNullOrEmpty()) {
            for (s in flat.split(":")) {
                if (s.equals(expected, ignoreCase = true) || s.contains("IslandAccessibilityService")) {
                    return true
                }
            }
        }
        return false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::contentScroll.isInitialized && ::tabScroll.isInitialized && tabContainers.isNotEmpty()) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeStartX = ev.rawX
                    swipeStartY = ev.rawY
                    swipingHorizontally = false
                    swipeEligible = isPointInsideView(contentScroll, ev.rawX, ev.rawY) &&
                        !isPointInsideView(tabScroll, ev.rawX, ev.rawY) &&
                        !isTouchOnInteractiveHorizontal(contentScroll, ev.rawX, ev.rawY)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (swipeEligible && !swipingHorizontally) {
                        val dx = ev.rawX - swipeStartX
                        val dy = ev.rawY - swipeStartY
                        if (kotlin.math.abs(dx) > dp(24) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.55f) {
                            swipingHorizontally = true
                        } else if (kotlin.math.abs(dy) > dp(20) && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                            swipeEligible = false
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (swipeEligible) {
                        val dx = ev.rawX - swipeStartX
                        val dy = ev.rawY - swipeStartY
                        val isSwipe = kotlin.math.abs(dx) >= dp(64) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.55f
                        swipeEligible = false
                        if (isSwipe) {
                            swipingHorizontally = false
                            val cancelEv = MotionEvent.obtain(ev)
                            cancelEv.action = MotionEvent.ACTION_CANCEL
                            super.dispatchTouchEvent(cancelEv)
                            cancelEv.recycle()

                            val nextIdx = if (dx < 0) currentTabIndex + 1 else currentTabIndex - 1
                            if (nextIdx in tabContainers.indices) {
                                selectTab(nextIdx, animateFromDir = if (dx < 0) 1 else -1)
                            }
                            return true
                        }
                    }
                    swipingHorizontally = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    swipeEligible = false
                    swipingHorizontally = false
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun isPointInsideView(view: View, rawX: Float, rawY: Float): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + view.width && rawY >= loc[1] && rawY <= loc[1] + view.height
    }

    private fun isTouchOnInteractiveHorizontal(root: View, rawX: Float, rawY: Float): Boolean {
        if (root.visibility != View.VISIBLE || !isPointInsideView(root, rawX, rawY)) return false
        if (root is SeekBar || root is HorizontalScrollView) return true
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                if (isTouchOnInteractiveHorizontal(root.getChildAt(i), rawX, rawY)) return true
            }
        }
        return false
    }

    private fun selectTab(index: Int, animateFromDir: Int = 0) {
        currentTabIndex = index
        tabContainers.forEachIndexed { idx, view ->
            if (idx == index) {
                view.visibility = View.VISIBLE
                if (animateFromDir != 0) {
                    view.animate().cancel()
                    view.translationX = (dp(38) * animateFromDir).toFloat()
                    view.alpha = 0.65f
                    view.animate()
                        .translationX(0f)
                        .alpha(1f)
                        .setDuration(190L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                } else {
                    view.translationX = 0f
                    view.alpha = 1f
                }
            } else {
                view.visibility = View.GONE
            }
        }
        tabButtons.forEachIndexed { idx, tv ->
            val active = idx == index
            tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else cTextSub))
            tv.background = if (active) roundRect(cAccent, 9f) else roundRect("#00000000", 9f)
        }
        if (::tabScroll.isInitialized && index in tabButtons.indices) {
            val activeBtn = tabButtons[index]
            tabScroll.post {
                val targetScrollX = (activeBtn.left + activeBtn.width / 2) - (tabScroll.width / 2)
                tabScroll.smoothScrollTo(targetScrollX.coerceAtLeast(0), 0)
            }
        }
        if (animateFromDir != 0 && ::contentScroll.isInitialized) {
            contentScroll.post { contentScroll.scrollTo(0, 0) }
        }
        when (index) {
            1 -> updateLivePreview()
            2 -> { rebuildTagsList(); rebuildRulesList() }
            3 -> rebuildNotesList()
            4 -> rebuildRemindersList()
            5 -> rebuildShortcutsList()
            6 -> rebuildCommandList()
        }
    }

    private fun notifyServiceReload(directBgHex: String? = null) {
        // Immediate in-process update avoids HyperOS throttling on background startService calls
        IslandOverlayService.liveInstance?.reloadNow(directBgHex)
        if (IslandOverlayService.isRunning) {
            try {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_RELOAD_PREFS
                    if (directBgHex != null) putExtra("bgColorHex", directBgHex)
                })
            } catch (_: Exception) {
            }
        }
        updateLivePreview()
    }

    private fun ensureServiceRunning(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Primero activa el permiso de superposición.", Toast.LENGTH_LONG).show()
            return false
        }
        if (!IslandOverlayService.isRunning) {
            ContextCompat.startForegroundService(this, Intent(this, IslandOverlayService::class.java))
        }
        return true
    }

    // ───────────────────────── TAB 1: CONTROL ─────────────────────────
    @SuppressLint("BatteryLife")
    private fun buildControlTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val permsCard = groupCard("Permisos del teléfono")
        permOverlayBadge = permRow(permsCard, "Superposición sobre apps", "Necesario para mostrar la isla") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permsCard.addView(hairline())
        permA11yBadge = permRow(permsCard, "Toque en cámara (Accesibilidad)", "Actívalo para abrir la isla tocando justo sobre la cámara") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Busca “Isla Note · Toque en cámara” y actívalo", Toast.LENGTH_LONG).show()
        }
        permsCard.addView(hairline())
        permNotifBadge = permRow(permsCard, "Acceso a notificaciones", "Para avisos y detectar isla de Xiaomi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permsCard.addView(hairline())
        permBatteryBadge = permRow(permsCard, "Sin restricciones de batería", "Evita que HyperOS cierre la isla") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } else {
                Toast.makeText(this, "Ya está sin restricciones.", Toast.LENGTH_SHORT).show()
            }
        }
        permsCard.addView(hairline())
        permUsageBadge = permRow(permsCard, "Acceso de uso de apps", "Solo si usas borde de color adaptativo") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        col.addView(permsCard)

        val actionsCard = groupCard("Pruebas rápidas")
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(neutralTile("Abrir / cerrar panel") {
            if (ensureServiceRunning()) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_EXPAND_TOGGLE
                })
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(8) })
        row1.addView(neutralTile("Probar notificación") {
            if (ensureServiceRunning()) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_INCOMING_NOTIF
                    putExtra(IslandNotificationListener.EXTRA_KEY, "test_${System.currentTimeMillis()}")
                    putExtra(IslandNotificationListener.EXTRA_APP_NAME, "WhatsApp")
                    putExtra(IslandNotificationListener.EXTRA_TITLE, "Prueba de Isla Note")
                    putExtra(IslandNotificationListener.EXTRA_BODY, "Toca para abrir o desliza para quitar.")
                    putExtra(IslandNotificationListener.EXTRA_COLOR, "#34D399")
                    putExtra(IslandNotificationListener.EXTRA_STYLE, "expanded")
                    putExtra(IslandNotificationListener.EXTRA_TIME, "Ahora")
                    putExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false)
                    putExtra(IslandNotificationListener.EXTRA_POP_BANNER, true)
                })
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        actionsCard.addView(row1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(neutralTile("Centrar horizontal") {
            prefs.edit().putString("hMode", "camera").commit()
            if (IslandOverlayService.isRunning) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_RESET_H
                })
            }
            Toast.makeText(this, "Posición horizontal restablecida", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(8) })
        row2.addView(neutralTile("Simular isla Xiaomi") {
            if (ensureServiceRunning()) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_TEST_COLLISION
                })
                Toast.makeText(this, "Simulando choque por 5 segundos", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        actionsCard.addView(row2)
        actionsCard.addView(TextView(this).apply {
            text = "En horizontal la isla regresa sola a la cámara cada vez que giras el teléfono."
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 10.5f
            setPadding(0, dp(8), 0, 0)
        })
        col.addView(actionsCard)

        val posCard = groupCard("Posición y escala")
        posCard.addView(buildStepperRow("Eje X", "dp", "offsetX", IslandDefaults.OFFSET_X_DP, -120, 120, 5))
        posCard.addView(hairline())
        posCard.addView(buildStepperRow("Eje Y", "dp", "offsetY", IslandDefaults.OFFSET_Y_DP, 0, 96, 4))
        posCard.addView(hairline())
        posCard.addView(buildStepperRow("Ancho", "%", "widthScale", IslandDefaults.WIDTH_SCALE, 25, 120, 5))
        posCard.addView(hairline())
        posCard.addView(buildStepperRow("Alto", "%", "heightScale", IslandDefaults.HEIGHT_SCALE, 50, 140, 5))
        col.addView(posCard)

        return col
    }

    // ───────────────────────── TAB 2: DISEÑO ─────────────────────────
    private fun buildDesignTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Live preview card (also previews side-docked bubble next to Xiaomi island!)
        val previewCard = groupCard("Vista previa")
        previewStage = FrameLayout(this).apply {
            background = roundRect("#090B0F", 12f)
            setPadding(dp(12), dp(18), dp(12), dp(18))
        }
        previewXiaomiPill = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = 999f
                setColor(Color.parseColor("#2A3140"))
                setStroke(dp(1), Color.parseColor("#475569"))
            }
            visibility = View.GONE
        }
        previewStage.addView(previewXiaomiPill, FrameLayout.LayoutParams(dp(136), dp(30), Gravity.CENTER))
        previewPill = View(this)
        previewStage.addView(previewPill, FrameLayout.LayoutParams(dp(160), dp(34), Gravity.CENTER))
        previewCard.addView(previewStage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(88)))
        bgPreviewNote = TextView(this).apply {
            setTextColor(Color.parseColor(cTextSub))
            textSize = 11f
            setPadding(0, dp(8), 0, 0)
            gravity = Gravity.CENTER
        }
        previewCard.addView(bgPreviewNote)
        col.addView(previewCard)

        // Xiaomi HyperOS side-docked anti-collision card
        val xiaomiCard = groupCard("Isla de Xiaomi (HyperOS)")
        xiaomiCard.addView(switchRow("Evitar choque con la isla de Xiaomi", "Oculta o mueve tu isla a un lado cuando Xiaomi muestra la suya", "avoidHyperIsland", IslandDefaults.AVOID_HYPER_ISLAND))
        xiaomiCard.addView(hairline())
        xiaomiCard.addView(subLabel("Al detectar la isla de Xiaomi:"))
        val rawColMode = prefs.getString("hyperCollisionMode", "right") ?: "right"
        val colMode = if (rawColMode == "hide" || rawColMode == "left" || rawColMode == "right") rawColMode else "right"
        xiaomiCard.addView(buildOptionRow(
            listOf("hide" to "Ocultar", "left" to "Izquierda", "right" to "Derecha"),
            colMode
        ) { value ->
            prefs.edit().putString("hyperCollisionMode", value).commit()
            collisionSideWrap.visibility = if (value == "left" || value == "right") View.VISIBLE else View.GONE
            notifyServiceReload()
        })

        collisionSideWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (colMode == "left" || colMode == "right") View.VISIBLE else View.GONE
        }
        collisionSideWrap.addView(buildSeekRow("Ancho lateral", "dp", "hyperSideWidthDp", 34, 18, 140))
        collisionSideWrap.addView(buildSeekRow("Alto lateral", "dp", "hyperSideHeightDp", 34, 18, 56))
        collisionSideWrap.addView(buildSeekRow("Redondeo circular", "%", "hyperSideRadiusPct", 100, 15, 100))
        collisionSideWrap.addView(buildSeekRow("Separación X", "dp", "hyperSideOffsetXDp", 108, 40, 185))
        collisionSideWrap.addView(buildSeekRow("Altura Y", "dp", "hyperSideOffsetYDp", 8, 0, 72))
        xiaomiCard.addView(collisionSideWrap)

        xiaomiCard.addView(neutralTile("Simular choque 5 s") {
            if (ensureServiceRunning()) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_TEST_COLLISION
                })
                Toast.makeText(this, "Mostrando posición lateral por 5 segundos", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)).apply { topMargin = dp(8) })
        xiaomiCard.addView(TextView(this).apply {
            text = "Ajusta ancho, alto y redondeo al 100% para convertirla en un círculo pequeño a un lado de la isla de Xiaomi."
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 10.5f
            setPadding(0, dp(6), 0, 0)
        })
        col.addView(xiaomiCard)

        // Shape & Anchor (Squircle removed — only Cápsula and Barra)
        val shapeCard = groupCard("Forma y anclaje")
        shapeCard.addView(subLabel("Anclaje"))
        shapeCard.addView(buildOptionRow(
            listOf("floating" to "Flotante", "top-attached" to "Pegada arriba"),
            prefs.getString("mountStyle", IslandDefaults.MOUNT_STYLE) ?: "floating"
        ) { value ->
            prefs.edit().putString("mountStyle", value).commit()
            notifyServiceReload()
        })
        shapeCard.addView(subLabel("Silueta"))
        val curShape = prefs.getString("shape", IslandDefaults.SHAPE) ?: "capsule"
        val cleanShape = if (curShape == "hyperbar") "hyperbar" else "capsule"
        shapeCard.addView(buildOptionRow(
            listOf("capsule" to "Cápsula", "hyperbar" to "Barra"),
            cleanShape
        ) { value ->
            prefs.edit().putString("shape", value).commit()
            notifyServiceReload()
        })
        col.addView(shapeCard)

        // Background color card (instant direct reload + auto-visible opacity)
        val bgCard = groupCard("Color de fondo")
        bgCard.addView(buildSwatchGrid(
            bgSwatches,
            prefs.getString("bgColorHex", IslandDefaults.BACKGROUND_COLOR) ?: IslandDefaults.BACKGROUND_COLOR
        ) { hex ->
            val ed = prefs.edit().putString("bgColorHex", hex)
            if (prefs.getInt("bgOpacity", IslandDefaults.BACKGROUND_OPACITY) < 10) {
                ed.putInt("bgOpacity", 92)
                bgOpacitySeek?.progress = 92
                bgOpacityValTv?.text = "92 %"
            }
            ed.commit()
            bgHexInput.setText(hex)
            notifyServiceReload(directBgHex = hex)
        })
        bgCard.addView(buildBgHexRow())
        bgCard.addView(hairline())
        bgCard.addView(buildSeekRow("Opacidad del fondo", "%", "bgOpacity", IslandDefaults.BACKGROUND_OPACITY, 0, 100) { sb, tv ->
            bgOpacitySeek = sb
            bgOpacityValTv = tv
        })
        bgCard.addView(buildSeekRow("Opacidad de tarjetas", "%", "notifOpacity", IslandDefaults.NOTIFICATION_OPACITY, 10, 100))
        col.addView(bgCard)

        // Border card
        val borderCard = groupCard("Borde y brillo")
        borderCard.addView(subLabel("Modo en reposo"))
        borderCard.addView(buildOptionGrid(
            listOf(
                "off" to "Apagado",
                "solid" to "Fijo",
                "rgb" to "RGB",
                "breathing" to "Respirar",
                "aurora" to "Aurora"
            ),
            prefs.getString("idleBorderMode", IslandDefaults.IDLE_BORDER_MODE) ?: "off",
            perRow = 3
        ) { value ->
            prefs.edit().putString("idleBorderMode", value).commit()
            notifyServiceReload()
        })
        borderCard.addView(subLabel("Color del borde"))
        borderCard.addView(buildSwatchGrid(
            borderSwatches,
            prefs.getString("idleBorderColor", IslandDefaults.IDLE_BORDER_COLOR) ?: IslandDefaults.IDLE_BORDER_COLOR
        ) { hex ->
            prefs.edit().putString("idleBorderColor", hex).commit()
            notifyServiceReload()
        })
        borderCard.addView(hairline())
        borderCard.addView(switchRow("Color de la app al recibir aviso", null, "notifyOverrideBorder", IslandDefaults.NOTIFY_OVERRIDE_BORDER))
        borderCard.addView(hairline())
        borderCard.addView(switchRow("Borde suave según app abierta", "Requiere Acceso de uso", "adaptiveAppColor", IslandDefaults.ADAPTIVE_APP_COLOR))
        borderCard.addView(hairline())
        borderCard.addView(buildSeekRow("Grosor del borde", "dp", "borderThicknessDp", IslandDefaults.BORDER_THICKNESS_DP.toInt(), 1, 5, isFloat = true))
        borderCard.addView(buildSeekRow("Intensidad de brillo", "%", "glowIntensity", IslandDefaults.GLOW_INTENSITY, 0, 100))
        col.addView(borderCard)

        // Animation card
        val animCard = groupCard("Animación y duración")
        animCard.addView(buildSeekRow("Duración del aviso", "s", "bannerDurationSec", IslandDefaults.BANNER_DURATION_SEC, 1, 10))
        animCard.addView(subLabel("Curva de apertura"))
        animCard.addView(buildOptionGrid(
            listOf(
                "spring" to "Resorte",
                "elastic" to "Elástica",
                "liquid" to "Líquida",
                "pulse" to "Pulso",
                "instant" to "Rápida"
            ),
            prefs.getString("animPreset", IslandDefaults.ANIMATION_PRESET) ?: "spring",
            perRow = 3
        ) { value ->
            prefs.edit().putString("animPreset", value).commit()
            notifyServiceReload()
        })
        col.addView(animCard)

        val resetBtn = TextView(this).apply {
            text = "Restablecer valores de fábrica"
            setTextColor(Color.parseColor(cDanger))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(12))
            setOnClickListener {
                prefs.edit().clear().commit()
                notifyServiceReload()
                Toast.makeText(this@MainActivity, "Valores restablecidos", Toast.LENGTH_SHORT).show()
                recreate()
            }
        }
        col.addView(resetBtn)

        return col
    }

    private fun updateLivePreview() {
        if (!::previewPill.isInitialized) return
        val hex = prefs.getString("bgColorHex", IslandDefaults.BACKGROUND_COLOR) ?: IslandDefaults.BACKGROUND_COLOR
        val op = prefs.getInt("bgOpacity", IslandDefaults.BACKGROUND_OPACITY).coerceIn(0, 100)
        val bMode = prefs.getString("idleBorderMode", IslandDefaults.IDLE_BORDER_MODE) ?: "off"
        val bHex = prefs.getString("idleBorderColor", IslandDefaults.IDLE_BORDER_COLOR) ?: IslandDefaults.IDLE_BORDER_COLOR
        val bThick = prefs.getFloat("borderThicknessDp", IslandDefaults.BORDER_THICKNESS_DP)
        val sh = prefs.getString("shape", IslandDefaults.SHAPE) ?: "capsule"
        val radiusDp = if (sh == "hyperbar") 6f else 999f

        val colMode = prefs.getString("hyperCollisionMode", "right") ?: "right"
        val showSidePreview = prefs.getBoolean("avoidHyperIsland", IslandDefaults.AVOID_HYPER_ISLAND) && (colMode == "left" || colMode == "right")

        val raw = safeColor(hex, Color.parseColor("#090A0F"))
        val fill = Color.argb(((op / 100f) * 255).toInt(), Color.red(raw), Color.green(raw), Color.blue(raw))
        val stroke = if (bMode == "off") Color.parseColor("#2A3140") else safeColor(bHex, Color.parseColor(cAccent))

        if (showSidePreview) {
            val sw = prefs.getInt("hyperSideWidthDp", 34).coerceIn(18, 140)
            val sH = prefs.getInt("hyperSideHeightDp", 34).coerceIn(18, 56)
            val rPct = prefs.getInt("hyperSideRadiusPct", 100).coerceIn(15, 100)
            val sX = prefs.getInt("hyperSideOffsetXDp", 108).coerceIn(40, 185)
            val sideR = (minOf(sw, sH) / 2f) * (rPct / 100f)
            val sideSign = if (colMode == "left") -1 else 1
            previewXiaomiPill.visibility = View.VISIBLE
            previewPill.layoutParams = FrameLayout.LayoutParams(dp(sw), dp(sH), Gravity.CENTER).apply {
                if (sideSign < 0) rightMargin = dp((sX * 0.9f).toInt()) else leftMargin = dp((sX * 0.9f).toInt())
            }
            previewPill.background = GradientDrawable().apply {
                cornerRadius = sideR * resources.displayMetrics.density
                setColor(fill)
                setStroke(dp(if (bMode == "off") 1 else bThick.toInt().coerceAtLeast(1)), stroke)
            }
        } else {
            previewXiaomiPill.visibility = View.GONE
            previewPill.layoutParams = FrameLayout.LayoutParams(dp(160), dp(34), Gravity.CENTER)
            previewPill.background = GradientDrawable().apply {
                cornerRadius = radiusDp * resources.displayMetrics.density
                setColor(fill)
                setStroke(dp(if (bMode == "off") 1 else bThick.toInt().coerceAtLeast(1)), stroke)
            }
        }

        if (::bgPreviewNote.isInitialized) {
            val manualSaver = prefs.getBoolean("manualPowerSaver", IslandDefaults.POWER_SAVER_MANUAL)
            val amoled = prefs.getBoolean("amoledInSaver", IslandDefaults.AMOLED_BLACK_IN_SAVER)
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val autoSys = prefs.getBoolean("autoSaverEnabled", IslandDefaults.AUTO_SAVER_ENABLED) && pm.isPowerSaveMode
            bgPreviewNote.text = when {
                (manualSaver || autoSys) && amoled -> "Fondo $hex · Aviso: Ahorro AMOLED está forzando negro puro"
                showSidePreview -> "Fondo $hex · Vista lateral (${if (colMode == "left") "Izquierda" else "Derecha"}) junto a isla Xiaomi"
                else -> "Fondo $hex · Opacidad $op%"
            }
        }
    }

    // ───────────────────────── TAB 3: APPS Y GRUPOS ─────────────────────────
    private fun buildAppsTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Add group / tag
        val addTagCard = groupCard("Grupos y etiquetas")
        val tagNameInput = styledInput("", "Nombre (ej. Trabajo, Banco, Familia)")
        var tagColor = "#34D399"
        var tagStyle = "expanded"
        addTagCard.addView(tagNameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addTagCard.addView(subLabel("Estilo de aviso del grupo"))
        addTagCard.addView(buildOptionGrid(
            listOf("expanded" to "Expandida", "border-only" to "Solo borde", "dot-only" to "Solo punto", "silent" to "Silencio"),
            tagStyle,
            perRow = 2
        ) { tagStyle = it })
        addTagCard.addView(subLabel("Color del grupo"))
        addTagCard.addView(buildSwatchGrid(itemSwatches, tagColor) { tagColor = it })
        addTagCard.addView(accentButton("Agregar grupo") {
            val name = tagNameInput.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "Escribe el nombre del grupo", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val arr = loadTagsJsonArray()
            arr.put(JSONObject().apply {
                put("id", "tag_${System.currentTimeMillis()}")
                put("name", name)
                put("color", tagColor)
                put("style", tagStyle)
            })
            prefs.edit().putString("customTagsJson", arr.toString()).commit()
            tagNameInput.setText("")
            notifyServiceReload()
            rebuildTagsList()
            rebuildRulesList()
            Toast.makeText(this, "Grupo creado", Toast.LENGTH_SHORT).show()
        })
        addTagCard.addView(hairline())
        tagsListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        addTagCard.addView(tagsListWrap)
        col.addView(addTagCard)

        // Add custom app rule
        val addRuleCard = groupCard("Reglas por aplicación")
        val appNameInput = styledInput("", "Nombre (ej. WhatsApp, Telegram, Banco)")
        val appPkgInput = styledInput("", "Paquete opcional (ej. com.whatsapp)")
        var ruleColor = "#34D399"
        addRuleCard.addView(appNameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addRuleCard.addView(appPkgInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addRuleCard.addView(subLabel("Color de borde para esta app"))
        addRuleCard.addView(buildSwatchGrid(itemSwatches, ruleColor) { ruleColor = it })
        addRuleCard.addView(accentButton("Agregar app") {
            val name = appNameInput.text.toString().trim()
            val pkg = appPkgInput.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "Escribe el nombre de la aplicación", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val tags = loadTagsJsonArray()
            val defaultTagId = if (tags.length() > 0) tags.getJSONObject(0).optString("id", "") else ""
            val arr = loadRulesJsonArray()
            arr.put(JSONObject().apply {
                put("pkg", pkg)
                put("appName", name)
                put("tagId", defaultTagId)
                put("color", ruleColor)
                put("style", "expanded")
                put("enabled", true)
            })
            prefs.edit().putString("appRulesJson", arr.toString()).commit()
            appNameInput.setText("")
            appPkgInput.setText("")
            notifyServiceReload()
            rebuildRulesList()
            Toast.makeText(this, "Regla guardada", Toast.LENGTH_SHORT).show()
        })
        addRuleCard.addView(hairline())
        rulesListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        addRuleCard.addView(rulesListWrap)
        col.addView(addRuleCard)

        rebuildTagsList()
        rebuildRulesList()
        return col
    }

    private fun styleLabel(style: String): String = when (style) {
        "border-only" -> "Solo borde"
        "dot-only" -> "Solo punto"
        "silent" -> "Silencio"
        else -> "Expandida"
    }

    private fun rebuildTagsList() {
        if (!::tagsListWrap.isInitialized) return
        tagsListWrap.removeAllViews()
        val arr = loadTagsJsonArray()
        if (arr.length() == 0) {
            tagsListWrap.addView(emptyLabel("Sin grupos todavía."))
            return
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("name", "Grupo")
            val color = o.optString("color", cAccent)
            val style = o.optString("style", "expanded")
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(safeColor(color, Color.parseColor(cAccent)))
                }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(11), dp(11)).apply { rightMargin = dp(10) })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply {
                text = name
                setTextColor(Color.parseColor(cText))
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(this).apply {
                text = styleLabel(style)
                setTextColor(Color.parseColor(cTextSub))
                textSize = 10.5f
            })
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val delIdx = i
            row.addView(dangerLink("Quitar") {
                val cur = loadTagsJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != delIdx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("customTagsJson", next.toString()).commit()
                notifyServiceReload()
                rebuildTagsList()
                rebuildRulesList()
            })
            tagsListWrap.addView(row)
            if (i < arr.length() - 1) tagsListWrap.addView(hairline())
        }
    }

    private fun rebuildRulesList() {
        if (!::rulesListWrap.isInitialized) return
        rulesListWrap.removeAllViews()
        val arr = loadRulesJsonArray()
        val tags = loadTagsJsonArray()
        val tagMap = mutableMapOf<String, String>()
        val tagIds = mutableListOf<String>()
        for (k in 0 until tags.length()) {
            val t = tags.getJSONObject(k)
            val id = t.optString("id", "")
            if (id.isNotEmpty()) {
                tagIds.add(id)
                tagMap[id] = t.optString("name", "Grupo")
            }
        }
        if (arr.length() == 0) {
            rulesListWrap.addView(emptyLabel("Sin reglas personalizadas."))
            return
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val appName = o.optString("appName", "App")
            val pkg = o.optString("pkg", "")
            val color = o.optString("color", cAccent)
            val enabled = o.optBoolean("enabled", true)
            val curTagId = o.optString("tagId", "")
            val curStyle = o.optString("style", "expanded")
            val idx = i

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(safeColor(color, Color.parseColor(cAccent)))
                }
            }
            top.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(9) })
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = appName
                setTextColor(Color.parseColor(cText))
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = if (pkg.isNotEmpty()) pkg else "Coincidencia por nombre"
                setTextColor(Color.parseColor(cTextMuted))
                textSize = 10f
            })
            top.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val sw = Switch(this).apply {
                isChecked = enabled
                thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, Color.parseColor("#CBD5E1")))
                trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.parseColor(cAccent), Color.parseColor("#2A3140")))
                setOnCheckedChangeListener { _, checked ->
                    val cur = loadRulesJsonArray()
                    if (idx < cur.length()) {
                        cur.getJSONObject(idx).put("enabled", checked)
                        prefs.edit().putString("appRulesJson", cur.toString()).commit()
                        notifyServiceReload()
                    }
                }
            }
            top.addView(sw)
            box.addView(top)

            val chips = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(19), dp(6), 0, 0)
            }
            val groupLabel = tagMap[curTagId] ?: "Sin grupo"
            chips.addView(smallChip("Grupo: $groupLabel") {
                val cur = loadRulesJsonArray()
                if (idx < cur.length() && tagIds.isNotEmpty()) {
                    val curIdx = tagIds.indexOf(cur.getJSONObject(idx).optString("tagId", ""))
                    val nextId = tagIds[(curIdx + 1) % tagIds.size]
                    cur.getJSONObject(idx).put("tagId", nextId)
                    prefs.edit().putString("appRulesJson", cur.toString()).commit()
                    notifyServiceReload()
                    rebuildRulesList()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })

            chips.addView(smallChip(styleLabel(curStyle)) {
                val order = listOf("expanded", "border-only", "dot-only", "silent")
                val cur = loadRulesJsonArray()
                if (idx < cur.length()) {
                    val nextStyle = order[(order.indexOf(curStyle) + 1) % order.size]
                    cur.getJSONObject(idx).put("style", nextStyle)
                    prefs.edit().putString("appRulesJson", cur.toString()).commit()
                    notifyServiceReload()
                    rebuildRulesList()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })

            chips.addView(dangerLink("Quitar") {
                val cur = loadRulesJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != idx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("appRulesJson", next.toString()).commit()
                notifyServiceReload()
                rebuildRulesList()
            })
            box.addView(chips)
            rulesListWrap.addView(box)
            if (i < arr.length() - 1) rulesListWrap.addView(hairline())
        }
    }

    private fun loadTagsJsonArray(): JSONArray {
        val raw = prefs.getString("customTagsJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = JSONArray()
        IslandDefaults.DEFAULT_TAGS.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("name", t.name)
                put("color", t.colorHex)
                put("style", t.style)
            })
        }
        return arr
    }

    private fun loadRulesJsonArray(): JSONArray {
        val raw = prefs.getString("appRulesJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = JSONArray()
        IslandDefaults.APP_RULES.values.forEach { r ->
            arr.put(JSONObject().apply {
                put("pkg", r.pkg)
                put("appName", r.appName)
                put("tagId", "")
                put("color", r.colorHex)
                put("style", r.style)
                put("enabled", r.enabled)
            })
        }
        return arr
    }

    // ───────────────────────── TAB 4: NOTAS ─────────────────────────
    private fun buildNotesTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val addCard = groupCard("Nueva nota rápida")
        val noteInput = styledInput("", "Escribe una nota para verla en la isla")
        addCard.addView(noteInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        addCard.addView(accentButton("Guardar nota") {
            val txt = noteInput.text.toString().trim()
            if (txt.isEmpty()) {
                Toast.makeText(this, "Escribe algo para guardar", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val cur = loadNotesJsonArray()
            val next = JSONArray()
            next.put(JSONObject().apply {
                put("id", "n_${System.currentTimeMillis()}")
                put("text", txt)
                put("time", now)
            })
            for (i in 0 until cur.length()) next.put(cur.getJSONObject(i))
            prefs.edit().putString("quickNotesJson", next.toString()).commit()
            noteInput.setText("")
            notifyServiceReload()
            rebuildNotesList()
            Toast.makeText(this, "Nota guardada", Toast.LENGTH_SHORT).show()
        })
        col.addView(addCard)

        val listCard = groupCard("Notas guardadas")
        notesListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(notesListWrap)
        col.addView(listCard)

        rebuildNotesList()
        return col
    }

    private fun rebuildNotesList() {
        if (!::notesListWrap.isInitialized) return
        notesListWrap.removeAllViews()
        val arr = loadNotesJsonArray()
        if (arr.length() == 0) {
            notesListWrap.addView(emptyLabel("Aún no tienes notas. La más reciente aparece dentro del panel de la isla."))
            return
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val txt = o.optString("text", "")
            val tm = o.optString("time", "")
            val idx = i
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(9), 0, dp(9))
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply {
                text = txt
                setTextColor(Color.parseColor(cText))
                textSize = 12.5f
            })
            if (tm.isNotEmpty()) {
                col.addView(TextView(this).apply {
                    text = tm
                    setTextColor(Color.parseColor(cTextMuted))
                    textSize = 10.5f
                })
            }
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
            row.addView(dangerLink("Quitar") {
                val cur = loadNotesJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != idx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("quickNotesJson", next.toString()).commit()
                notifyServiceReload()
                rebuildNotesList()
            })
            notesListWrap.addView(row)
            if (i < arr.length() - 1) notesListWrap.addView(hairline())
        }
    }

    private fun loadNotesJsonArray(): JSONArray {
        val raw = prefs.getString("quickNotesJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        return JSONArray()
    }

    // ───────────────────────── TAB 5: TAREAS ─────────────────────────
    private fun buildRemindersTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val addCard = groupCard("Nuevo recordatorio")
        val titleInput = styledInput("", "Título (ej. Pagar internet)")
        val timeInput = styledInput("", "Hora o nota (ej. 18:30)")
        var prio = "media"
        addCard.addView(titleInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(timeInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(subLabel("Prioridad"))
        addCard.addView(buildOptionRow(
            listOf("alta" to "Alta", "media" to "Media", "baja" to "Baja"),
            prio
        ) { prio = it })
        addCard.addView(accentButton("Agregar tarea") {
            val t = titleInput.text.toString().trim()
            val tm = timeInput.text.toString().trim().ifEmpty { "Hoy" }
            if (t.isEmpty()) {
                Toast.makeText(this, "Escribe el título del recordatorio", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val arr = loadRemindersJsonArray()
            arr.put(JSONObject().apply {
                put("id", "rem_${System.currentTimeMillis()}")
                put("title", t)
                put("notes", "")
                put("dueTime", tm)
                put("priority", prio)
                put("completed", false)
            })
            prefs.edit().putString("remindersJson", arr.toString()).commit()
            titleInput.setText("")
            timeInput.setText("")
            notifyServiceReload()
            rebuildRemindersList()
            Toast.makeText(this, "Recordatorio guardado", Toast.LENGTH_SHORT).show()
        })
        col.addView(addCard)

        val listCard = groupCard("Tus tareas")
        remindersListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(remindersListWrap)
        col.addView(listCard)

        rebuildRemindersList()
        return col
    }

    private fun rebuildRemindersList() {
        if (!::remindersListWrap.isInitialized) return
        remindersListWrap.removeAllViews()
        val arr = loadRemindersJsonArray()
        if (arr.length() == 0) {
            remindersListWrap.addView(emptyLabel("Sin recordatorios pendientes."))
            return
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "Tarea")
            val due = o.optString("dueTime", "Hoy")
            val prio = o.optString("priority", "media")
            val done = o.optBoolean("completed", false)
            val idx = i
            val pColor = when (prio) { "alta" -> cDanger; "baja" -> cOk; else -> cWarn }

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(if (done) cTextMuted else pColor))
                }
            }
            top.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).apply { rightMargin = dp(9) })
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = if (done) "✓ $title" else title
                setTextColor(Color.parseColor(if (done) cTextMuted else cText))
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = "$due · Prioridad $prio"
                setTextColor(Color.parseColor(cTextSub))
                textSize = 10.5f
            })
            top.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            box.addView(top)

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(6), 0, 0)
            }
            actions.addView(smallChip(if (done) "Reabrir" else "Hecho") {
                val cur = loadRemindersJsonArray()
                if (idx < cur.length()) {
                    cur.getJSONObject(idx).put("completed", !done)
                    prefs.edit().putString("remindersJson", cur.toString()).commit()
                    notifyServiceReload()
                    rebuildRemindersList()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })

            actions.addView(smallChip("Avisar en isla") {
                if (ensureServiceRunning()) {
                    startService(Intent(this, IslandOverlayService::class.java).apply {
                        action = IslandOverlayService.ACTION_INCOMING_NOTIF
                        putExtra(IslandNotificationListener.EXTRA_KEY, "rem_${System.currentTimeMillis()}")
                        putExtra(IslandNotificationListener.EXTRA_APP_NAME, "Recordatorio")
                        putExtra(IslandNotificationListener.EXTRA_TITLE, title)
                        putExtra(IslandNotificationListener.EXTRA_BODY, "Programado para $due")
                        putExtra(IslandNotificationListener.EXTRA_COLOR, pColor)
                        putExtra(IslandNotificationListener.EXTRA_STYLE, "expanded")
                        putExtra(IslandNotificationListener.EXTRA_TIME, due)
                        putExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false)
                        putExtra(IslandNotificationListener.EXTRA_POP_BANNER, true)
                    })
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })

            actions.addView(dangerLink("Quitar") {
                val cur = loadRemindersJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != idx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("remindersJson", next.toString()).commit()
                notifyServiceReload()
                rebuildRemindersList()
            })
            box.addView(actions)
            remindersListWrap.addView(box)
            if (i < arr.length() - 1) remindersListWrap.addView(hairline())
        }
    }

    private fun loadRemindersJsonArray(): JSONArray {
        val raw = prefs.getString("remindersJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = JSONArray()
        IslandDefaults.DEFAULT_REMINDERS.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("notes", r.notes)
                put("dueTime", r.dueTime)
                put("priority", r.priority)
                put("completed", r.completed)
            })
        }
        return arr
    }

    // ───────────────────────── TAB 6: ACCESOS RÁPIDOS ─────────────────────────
    private fun buildShortcutsTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val addCard = groupCard("Nuevo acceso rápido")
        val labelInput = styledInput("", "Etiqueta corta (ej. WA, Cam, Luz)")
        val appInput = styledInput("", "App o acción (ej. WhatsApp o Linterna)")
        var scColor = "#34D399"
        addCard.addView(labelInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(appInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(subLabel("Color del acceso"))
        addCard.addView(buildSwatchGrid(itemSwatches, scColor) { scColor = it })
        addCard.addView(accentButton("Guardar acceso") {
            val lbl = labelInput.text.toString().trim()
            val app = appInput.text.toString().trim().ifEmpty { lbl }
            if (lbl.isEmpty()) {
                Toast.makeText(this, "Escribe una etiqueta", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val arr = loadShortcutsJsonArray()
            arr.put(JSONObject().apply {
                put("id", "sc_${System.currentTimeMillis()}")
                put("label", lbl)
                put("appName", app)
                put("color", scColor)
                put("actionType", if (app.lowercase(Locale.ROOT).contains("linterna")) "torch" else "app")
                put("showInPanel", true)
            })
            prefs.edit().putString("shortcutsJson", arr.toString()).commit()
            labelInput.setText("")
            appInput.setText("")
            notifyServiceReload()
            rebuildShortcutsList()
            Toast.makeText(this, "Acceso agregado", Toast.LENGTH_SHORT).show()
        })
        col.addView(addCard)

        val listCard = groupCard("Accesos en la isla (primeros 4 visibles)")
        shortcutsListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(shortcutsListWrap)
        col.addView(listCard)

        rebuildShortcutsList()
        return col
    }

    private fun rebuildShortcutsList() {
        if (!::shortcutsListWrap.isInitialized) return
        shortcutsListWrap.removeAllViews()
        val arr = loadShortcutsJsonArray()
        if (arr.length() == 0) {
            shortcutsListWrap.addView(emptyLabel("Sin accesos rápidos."))
            return
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lbl = o.optString("label", "App")
            val app = o.optString("appName", lbl)
            val color = o.optString("color", cAccent)
            val show = o.optBoolean("showInPanel", true)
            val idx = i

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(safeColor(color, Color.parseColor(cAccent)))
                }
            }
            top.addView(dot, LinearLayout.LayoutParams(dp(11), dp(11)).apply { rightMargin = dp(9) })
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = lbl
                setTextColor(Color.parseColor(cText))
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = app
                setTextColor(Color.parseColor(cTextSub))
                textSize = 10.5f
            })
            top.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val sw = Switch(this).apply {
                isChecked = show
                thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, Color.parseColor("#CBD5E1")))
                trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.parseColor(cAccent), Color.parseColor("#2A3140")))
                setOnCheckedChangeListener { _, checked ->
                    val cur = loadShortcutsJsonArray()
                    if (idx < cur.length()) {
                        cur.getJSONObject(idx).put("showInPanel", checked)
                        prefs.edit().putString("shortcutsJson", cur.toString()).commit()
                        notifyServiceReload()
                    }
                }
            }
            top.addView(sw)
            box.addView(top)

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(6), 0, 0)
            }
            actions.addView(smallChip("Probar") {
                launchAppOrTorch(app)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
            actions.addView(dangerLink("Quitar") {
                val cur = loadShortcutsJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != idx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("shortcutsJson", next.toString()).commit()
                notifyServiceReload()
                rebuildShortcutsList()
            })
            box.addView(actions)
            shortcutsListWrap.addView(box)
            if (i < arr.length() - 1) shortcutsListWrap.addView(hairline())
        }
    }

    private fun loadShortcutsJsonArray(): JSONArray {
        val raw = prefs.getString("shortcutsJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = JSONArray()
        IslandDefaults.DEFAULT_SHORTCUTS.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("label", s.label)
                put("appName", s.appName)
                put("color", s.colorHex)
                put("actionType", s.actionType)
                put("showInPanel", s.showInPanel)
            })
        }
        return arr
    }

    private fun launchAppOrTorch(query: String) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.contains("linterna") || q.contains("flash")) {
            try {
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return
                torchTestOn = !torchTestOn
                cm.setTorchMode(id, torchTestOn)
                Toast.makeText(this, if (torchTestOn) "Linterna encendida" else "Linterna apagada", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "No se pudo controlar la linterna", Toast.LENGTH_SHORT).show()
            }
            return
        }
        try {
            val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            val match = apps.firstOrNull {
                val lbl = packageManager.getApplicationLabel(it).toString().lowercase(Locale.ROOT)
                lbl.contains(q) || it.packageName.lowercase(Locale.ROOT).contains(q)
            }
            val launch = match?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
            } else {
                Toast.makeText(this, "No encontré “$query”", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir “$query”", Toast.LENGTH_SHORT).show()
        }
    }

    // ───────────────────────── TAB 7: ASISTENTE ─────────────────────────
    private fun buildAssistantTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val permCard = groupCard("Activación y permiso")
        permMicBadge = permRow(permCard, "Permiso de micrófono", "Necesario para el botón de voz en la isla") {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 20)
        }
        permCard.addView(hairline())
        permCard.addView(switchRow("Asistente de voz activo", "Muestra el botón Voz en el panel rápido", "voiceEnabled", VoiceDefaults.ENABLED))
        permCard.addView(hairline())
        permCard.addView(switchRow(
            "Escucha continua por palabra clave",
            "Recomendamos mantenerlo apagado si hay ruido cerca",
            "voiceWakeEnabled",
            VoiceDefaults.WAKE_WORD_ENABLED
        ) { checked ->
            wakeSettingsWrap.visibility = if (checked) View.VISIBLE else View.GONE
        })

        wakeSettingsWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (prefs.getBoolean("voiceWakeEnabled", VoiceDefaults.WAKE_WORD_ENABLED)) View.VISIBLE else View.GONE
        }
        wakeSettingsWrap.addView(hairline())
        wakeSettingsWrap.addView(subLabel("Filtro anti-ruido"))
        wakeSettingsWrap.addView(buildOptionRow(
            listOf("strict" to "Estricto (menos ruido)", "normal" to "Normal"),
            if (prefs.getBoolean("voiceStrictNoiseFilter", true)) "strict" else "normal"
        ) { value ->
            prefs.edit().putBoolean("voiceStrictNoiseFilter", value == "strict").commit()
            notifyServiceReload()
        })
        wakeSettingsWrap.addView(TextView(this).apply {
            text = "En modo escucha continua solo se activa si detecta el nombre exacto seguido de un comando guardado (ej. “Bob abre Facebook”)."
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 10.5f
            setPadding(0, dp(4), 0, dp(6))
        })
        permCard.addView(wakeSettingsWrap)

        permCard.addView(hairline())
        val nameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(2))
        }
        val nameInput = styledInput(prefs.getString("voiceWakeWord", VoiceDefaults.WAKE_WORD) ?: VoiceDefaults.WAKE_WORD, "Bob")
        val saveNameBtn = TextView(this).apply {
            text = "Guardar"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundRect(cAccent, 8f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener {
                val w = nameInput.text.toString().trim().ifEmpty { "Bob" }
                prefs.edit().putString("voiceWakeWord", w).commit()
                notifyServiceReload()
                Toast.makeText(this@MainActivity, "Nombre guardado: $w", Toast.LENGTH_SHORT).show()
            }
        }
        nameRow.addView(TextView(this).apply {
            text = "Nombre"
            setTextColor(Color.parseColor(cText))
            textSize = 12.5f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nameRow.addView(nameInput, LinearLayout.LayoutParams(dp(116), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        nameRow.addView(saveNameBtn)
        permCard.addView(nameRow)
        col.addView(permCard)

        val voiceCard = groupCard("Tipo de voz")
        voiceCard.addView(buildOptionRow(
            listOf("female" to "Femenina", "male" to "Masculina"),
            prefs.getString("voiceGender", VoiceDefaults.VOICE_GENDER) ?: "female"
        ) { value ->
            prefs.edit().putString("voiceGender", value).commit()
            notifyServiceReload()
        })
        col.addView(voiceCard)

        val addCard = groupCard("Agregar comando")
        val phraseInput = styledInput("", "Frase (ej. abre facebook)")
        val appInput = styledInput("", "App o acción (ej. Facebook)")
        addCard.addView(phraseInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(appInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        addCard.addView(accentButton("Guardar comando") {
            val ph = phraseInput.text.toString().trim().lowercase(Locale.ROOT)
            val tg = appInput.text.toString().trim()
            if (ph.isEmpty()) {
                Toast.makeText(this@MainActivity, "Escribe la frase del comando", Toast.LENGTH_SHORT).show()
                return@accentButton
            }
            val arr = loadCommandsJsonArray()
            arr.put(JSONObject().apply {
                put("phrase", ph)
                put("label", if (tg.isNotEmpty()) "Abrir $tg" else ph)
                put("actionType", if (tg.isNotEmpty()) "open-app" else "flashlight-on")
                put("targetValue", tg)
            })
            prefs.edit().putString("voiceCommandsJson", arr.toString()).commit()
            phraseInput.setText("")
            appInput.setText("")
            notifyServiceReload()
            rebuildCommandList()
            Toast.makeText(this@MainActivity, "Comando agregado", Toast.LENGTH_SHORT).show()
        })
        col.addView(addCard)

        val listCard = groupCard("Comandos activos")
        cmdListWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(cmdListWrap)
        rebuildCommandList()
        col.addView(listCard)

        return col
    }

    private fun rebuildCommandList() {
        if (!::cmdListWrap.isInitialized) return
        cmdListWrap.removeAllViews()
        val arr = loadCommandsJsonArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ph = o.optString("phrase", "")
            val lbl = o.optString("label", ph)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(9), 0, dp(9))
            }
            val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(this).apply {
                text = "“$ph”"
                setTextColor(Color.parseColor(cText))
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = lbl
                setTextColor(Color.parseColor(cTextSub))
                textSize = 11f
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val delIdx = i
            row.addView(dangerLink("Quitar") {
                val cur = loadCommandsJsonArray()
                val next = JSONArray()
                for (j in 0 until cur.length()) if (j != delIdx) next.put(cur.getJSONObject(j))
                prefs.edit().putString("voiceCommandsJson", next.toString()).commit()
                notifyServiceReload()
                rebuildCommandList()
            })
            cmdListWrap.addView(row)
            if (i < arr.length() - 1) cmdListWrap.addView(hairline())
        }
    }

    private fun loadCommandsJsonArray(): JSONArray {
        val raw = prefs.getString("voiceCommandsJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = JSONArray()
        VoiceDefaults.COMMANDS.forEach { cmd ->
            arr.put(JSONObject().apply {
                put("phrase", cmd.phrase)
                put("label", cmd.label)
                put("actionType", cmd.actionType)
                put("targetValue", cmd.targetValue)
            })
        }
        return arr
    }

    // ───────────────────────── TAB 8: BATERÍA ─────────────────────────
    private fun buildBatteryTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val card = groupCard("Ahorro de batería")
        card.addView(switchRow("Ahorro manual", "Reduce el brillo del borde para ahorrar energía", "manualPowerSaver", IslandDefaults.POWER_SAVER_MANUAL))
        card.addView(hairline())
        card.addView(switchRow("Negro puro AMOLED en ahorro", "Solo mientras el modo ahorro esté activo", "amoledInSaver", IslandDefaults.AMOLED_BLACK_IN_SAVER))
        card.addView(hairline())
        card.addView(switchRow("Activación automática", "Entra en ahorro según la regla de abajo", "autoSaverEnabled", IslandDefaults.AUTO_SAVER_ENABLED))
        card.addView(hairline())
        card.addView(subLabel("Regla de activación"))
        card.addView(buildOptionRow(
            listOf("system" to "Ahorro del teléfono", "percentage" to "Por porcentaje"),
            prefs.getString("autoSaverTrigger", IslandDefaults.AUTO_SAVER_TRIGGER) ?: "percentage"
        ) { value ->
            prefs.edit().putString("autoSaverTrigger", value).commit()
            notifyServiceReload()
        })
        card.addView(buildSeekRow("Activar a partir de", "% o menos", "lowBatteryThreshold", IslandDefaults.LOW_BATTERY_THRESHOLD, 5, 80))
        card.addView(TextView(this).apply {
            text = "Al salir del modo ahorro o subir la batería, la isla regresa sola a tu color de fondo personalizado."
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 11f
            setPadding(0, dp(8), 0, 0)
        })
        col.addView(card)

        return col
    }

    // ───────────────────────── UI HELPERS ─────────────────────────
    private fun groupCard(title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = cardDrawable(cCard, cCardStroke, 16f)
        setPadding(dp(15), dp(14), dp(15), dp(14))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        }
        addView(TextView(this@MainActivity).apply {
            text = title
            setTextColor(Color.parseColor(cText))
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        })
    }

    private fun subLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor(cTextSub))
        textSize = 11f
        setPadding(0, dp(8), 0, dp(6))
    }

    private fun emptyLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor(cTextMuted))
        textSize = 11.5f
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun hairline(): View = View(this).apply {
        setBackgroundColor(Color.parseColor(cCardStroke))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(4)
            bottomMargin = dp(4)
        }
    }

    private fun accentButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 12.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = roundRect(cAccent, 10f)
        setPadding(0, dp(10), 0, dp(10))
        setOnClickListener { onClick() }
    }

    private fun smallChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor(cText))
        textSize = 10.5f
        setTypeface(typeface, Typeface.BOLD)
        background = cardDrawable(cControl, cControlStroke, 7f)
        setPadding(dp(9), dp(5), dp(9), dp(5))
        setOnClickListener { onClick() }
    }

    private fun dangerLink(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor(cDanger))
        textSize = 11f
        setPadding(dp(8), dp(4), dp(2), dp(4))
        setOnClickListener { onClick() }
    }

    private fun permRow(parent: LinearLayout, title: String, subtitle: String, onClick: () -> Unit): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(cText))
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 11f
        })
        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
        val badge = TextView(this).apply {
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(11), dp(5), dp(11), dp(5))
        }
        row.addView(badge)
        parent.addView(row)
        return badge
    }

    private fun neutralTile(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor(cText))
        textSize = 11.5f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        background = cardDrawable(cControl, cControlStroke, 10f)
        setOnClickListener { onClick() }
    }

    private fun styledInput(value: String, hintText: String): EditText = EditText(this).apply {
        setText(value)
        hint = hintText
        setTextColor(Color.parseColor(cText))
        setHintTextColor(Color.parseColor(cTextMuted))
        textSize = 12.5f
        setSingleLine(true)
        setPadding(dp(11), dp(8), dp(11), dp(8))
        background = cardDrawable(cControl, cControlStroke, 9f)
    }

    private fun buildSwatchGrid(hexes: List<String>, selectedHex: String, onPick: (String) -> Unit): LinearLayout {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        var activeHex = selectedHex.uppercase(Locale.ROOT)
        val views = mutableListOf<Pair<String, View>>()

        fun restyle() {
            views.forEach { (h, v) ->
                val isSel = h.equals(activeHex, ignoreCase = true)
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(safeColor(h, Color.BLACK))
                    setStroke(dp(if (isSel) 3 else 1), Color.parseColor(if (isSel) cAccent else "#3A4252"))
                }
            }
        }

        val perRow = if (hexes.size > 7) 5 else hexes.size
        hexes.chunked(perRow).forEach { chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(9)
                }
            }
            chunk.forEach { hex ->
                val swatch = View(this).apply {
                    setOnClickListener {
                        activeHex = hex.uppercase(Locale.ROOT)
                        restyle()
                        onPick(activeHex)
                    }
                }
                views.add(hex to swatch)
                row.addView(swatch, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) })
            }
            wrap.addView(row)
        }
        restyle()
        return wrap
    }

    private fun buildBgHexRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        bgHexInput = styledInput(prefs.getString("bgColorHex", IslandDefaults.BACKGROUND_COLOR) ?: IslandDefaults.BACKGROUND_COLOR, "#090A0F")
        val applyBtn = TextView(this).apply {
            text = "Aplicar"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundRect(cAccent, 8f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener {
                val raw = bgHexInput.text.toString().trim().uppercase(Locale.ROOT)
                if (Regex("^#[0-9A-F]{6}$").matches(raw)) {
                    val ed = prefs.edit().putString("bgColorHex", raw)
                    if (prefs.getInt("bgOpacity", IslandDefaults.BACKGROUND_OPACITY) < 10) {
                        ed.putInt("bgOpacity", 92)
                        bgOpacitySeek?.progress = 92
                        bgOpacityValTv?.text = "92 %"
                    }
                    ed.commit()
                    notifyServiceReload(directBgHex = raw)
                    Toast.makeText(this@MainActivity, "Color $raw aplicado", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Usa formato #RRGGBB (ej. #1E3A8A)", Toast.LENGTH_SHORT).show()
                }
            }
        }
        row.addView(TextView(this).apply {
            text = "Código hex"
            setTextColor(Color.parseColor(cTextSub))
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(bgHexInput, LinearLayout.LayoutParams(dp(106), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        row.addView(applyBtn)
        return row
    }

    private fun buildOptionGrid(
        options: List<Pair<String, String>>,
        current: String,
        perRow: Int = 3,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val allButtons = mutableListOf<Pair<String, TextView>>()
        options.chunked(perRow).forEach { chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(7)
                }
            }
            chunk.forEachIndexed { idx, (id, label) ->
                val active = id == current
                val btn = TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (active) "#FFFFFF" else cTextSub))
                    background = if (active) roundRect(cAccent, 9f) else cardDrawable(cControl, cControlStroke, 9f)
                    setPadding(dp(6), dp(9), dp(6), dp(9))
                    setOnClickListener {
                        allButtons.forEach { (btnId, b) ->
                            val sel = btnId == id
                            b.setTextColor(Color.parseColor(if (sel) "#FFFFFF" else cTextSub))
                            b.background = if (sel) roundRect(cAccent, 9f) else cardDrawable(cControl, cControlStroke, 9f)
                        }
                        onSelect(id)
                    }
                }
                allButtons.add(id to btn)
                row.addView(btn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < chunk.lastIndex) rightMargin = dp(6)
                })
            }
            col.addView(row)
        }
        return col
    }

    private fun buildOptionRow(options: List<Pair<String, String>>, current: String, onSelect: (String) -> Unit): LinearLayout {
        return buildOptionGrid(options, current, perRow = options.size.coerceAtLeast(1), onSelect = onSelect)
    }

    private fun switchRow(
        title: String,
        subtitle: String?,
        key: String,
        defaultVal: Boolean,
        onChange: ((Boolean) -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(cText))
            textSize = 12.5f
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor(cTextMuted))
                textSize = 10.5f
            })
        }
        val sw = Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultVal)
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#CBD5E1"))
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.parseColor(cAccent), Color.parseColor("#2A3140"))
            )
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).commit()
                onChange?.invoke(checked)
                notifyServiceReload()
            }
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
        row.addView(sw)
        return row
    }

    private fun buildSeekRow(
        label: String,
        unit: String,
        key: String,
        defaultVal: Int,
        minVal: Int,
        maxVal: Int,
        isFloat: Boolean = false,
        onBind: ((SeekBar, TextView) -> Unit)? = null
    ): LinearLayout {
        val current = if (isFloat) prefs.getFloat(key, defaultVal.toFloat()).toInt() else prefs.getInt(key, defaultVal)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(4))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val valueTv = TextView(this).apply {
            text = "$current $unit"
            setTextColor(Color.parseColor(cAccent))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(cText))
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valueTv)
        col.addView(header)

        val seek = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (current - minVal).coerceIn(0, maxVal - minVal)
            progressTintList = ColorStateList.valueOf(Color.parseColor(cAccent))
            thumbTintList = ColorStateList.valueOf(Color.parseColor("#FFFFFF"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2A3140"))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = minVal + progress
                    valueTv.text = "$v $unit"
                    if (isFloat) prefs.edit().putFloat(key, v.toFloat()).commit()
                    else prefs.edit().putInt(key, v).commit()
                    notifyServiceReload()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        onBind?.invoke(seek, valueTv)
        col.addView(seek)
        return col
    }

    private fun buildStepperRow(
        label: String,
        unit: String,
        key: String,
        defaultVal: Int,
        minVal: Int,
        maxVal: Int,
        coarseStep: Int
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(cText))
            textSize = 12.5f
        }, LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.WRAP_CONTENT))

        val valTv = TextView(this).apply {
            text = "${prefs.getInt(key, defaultVal)}$unit"
            setTextColor(Color.parseColor(cAccent))
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener {
                prefs.edit().putInt(key, defaultVal).commit()
                text = "$defaultVal$unit"
                notifyServiceReload()
            }
        }
        fun stepBy(delta: Int) {
            val next = (prefs.getInt(key, defaultVal) + delta).coerceIn(minVal, maxVal)
            prefs.edit().putInt(key, next).commit()
            valTv.text = "$next$unit"
            notifyServiceReload()
        }
        fun miniBtn(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor(cText))
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = cardDrawable(cControl, cControlStroke, 8f)
            setPadding(0, dp(7), 0, dp(7))
            setOnClickListener { onClick() }
        }
        row.addView(miniBtn("-$coarseStep") { stepBy(-coarseStep) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(4) })
        row.addView(miniBtn("-1") { stepBy(-1) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(4) })
        row.addView(valTv, LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(miniBtn("+1") { stepBy(1) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(4) })
        row.addView(miniBtn("+$coarseStep") { stepBy(coarseStep) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun cardDrawable(fillHex: String, strokeHex: String, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        cornerRadius = radiusDp * resources.displayMetrics.density
        setColor(Color.parseColor(fillHex))
        setStroke(dp(1), Color.parseColor(strokeHex))
    }

    private fun roundRect(hex: String, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        cornerRadius = radiusDp * resources.displayMetrics.density
        setColor(Color.parseColor(hex))
    }

    private fun safeColor(hex: String, fallback: Int): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        fallback
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            for (name in flat.split(":")) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && TextUtils.equals(packageName, cn.packageName)) return true
            }
        }
        return false
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
