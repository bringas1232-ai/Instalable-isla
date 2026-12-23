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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    // Calm HyperOS dark studio palette
    private val cBg = "#0B0D12"
    private val cCard = "#14171F"
    private val cCardStroke = "#222733"
    private val cControl = "#1C212C"
    private val cControlStroke = "#2A3140"
    private val cAccent = "#E5732D"
    private val cAccentSoft = "#29E5732D"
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
    private lateinit var permNotifBadge: TextView
    private lateinit var permBatteryBadge: TextView
    private lateinit var permUsageBadge: TextView
    private lateinit var permMicBadge: TextView

    private lateinit var previewPill: View
    private lateinit var bgHexInput: EditText
    private lateinit var bgPreviewNote: TextView
    private lateinit var cmdListWrap: LinearLayout
    private lateinit var collisionOffsetWrap: LinearLayout
    private lateinit var wakeSettingsWrap: LinearLayout

    private lateinit var controlTab: LinearLayout
    private lateinit var designTab: LinearLayout
    private lateinit var assistantTab: LinearLayout
    private lateinit var batteryTab: LinearLayout
    private val tabButtons = mutableListOf<TextView>()
    private var currentTabIndex = 0

    // Distinct, visible background colors (no longer all near-black!)
    private val bgSwatches = listOf(
        "#090A0F", "#27272A", "#334155",
        "#1E3A8A", "#3730A3", "#065F46",
        "#881337", "#9A3412", "#E2E8F0"
    )
    private val borderSwatches = listOf(
        "#E5732D", "#34D399", "#38BDF8", "#818CF8", "#F472B6", "#F8FAFC", "#F87171"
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

        // Calm segmented 4-tab bar
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = cardDrawable(cCard, cCardStroke, 12f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf("Control", "Diseño", "Asistente", "Batería").forEachIndexed { idx, label ->
            val tv = TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(tv)
            tabBar.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        rootFrame.addView(tabBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val contentWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(36))
        }

        controlTab = buildControlTab()
        designTab = buildDesignTab()
        assistantTab = buildAssistantTab()
        batteryTab = buildBatteryTab()

        contentWrap.addView(controlTab)
        contentWrap.addView(designTab)
        contentWrap.addView(assistantTab)
        contentWrap.addView(batteryTab)
        scroll.addView(contentWrap)
        rootFrame.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(rootFrame)
        selectTab(0)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        updateLivePreview()
    }

    private fun refreshStatus() {
        val running = IslandOverlayService.isRunning
        (statusDot.background as? GradientDrawable)?.setColor(Color.parseColor(if (running) cOk else cTextMuted))
        statusLabel.text = if (running) "Activa · HyperOS" else "Detenida · HyperOS"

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

    private fun selectTab(index: Int) {
        currentTabIndex = index
        controlTab.visibility = if (index == 0) View.VISIBLE else View.GONE
        designTab.visibility = if (index == 1) View.VISIBLE else View.GONE
        assistantTab.visibility = if (index == 2) View.VISIBLE else View.GONE
        batteryTab.visibility = if (index == 3) View.VISIBLE else View.GONE
        tabButtons.forEachIndexed { idx, tv ->
            val active = idx == index
            tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else cTextSub))
            tv.background = if (active) roundRect(cAccent, 9f) else roundRect("#00000000", 9f)
        }
        if (index == 1) updateLivePreview()
    }

    private fun notifyServiceReload(directBgHex: String? = null) {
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

        // Permissions grouped card
        val permsCard = groupCard("Permisos del teléfono")
        permOverlayBadge = permRow(permsCard, "Superposición sobre apps", "Necesario para mostrar la isla") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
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

        // Quick actions 2x2 grid (calm neutral buttons)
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
            prefs.edit().putString("hMode", "camera").apply()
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
        col.addView(actionsCard)

        // Position & size steppers card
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

        // Live preview card
        val previewCard = groupCard("Vista previa")
        val stage = FrameLayout(this).apply {
            background = roundRect("#090B0F", 12f)
            setPadding(0, dp(22), 0, dp(22))
        }
        previewPill = View(this)
        stage.addView(previewPill, FrameLayout.LayoutParams(dp(160), dp(34), Gravity.CENTER))
        previewCard.addView(stage)
        bgPreviewNote = TextView(this).apply {
            setTextColor(Color.parseColor(cTextSub))
            textSize = 11f
            setPadding(0, dp(8), 0, 0)
            gravity = Gravity.CENTER
        }
        previewCard.addView(bgPreviewNote)
        col.addView(previewCard)

        // Xiaomi HyperOS anti-collision card
        val xiaomiCard = groupCard("Isla de Xiaomi (HyperOS)")
        xiaomiCard.addView(switchRow("Evitar choque con la isla de Xiaomi", "Oculta o baja tu isla cuando Xiaomi muestra la suya", "avoidHyperIsland", IslandDefaults.AVOID_HYPER_ISLAND))
        xiaomiCard.addView(hairline())
        xiaomiCard.addView(subLabel("Cuando Xiaomi muestre su isla:"))
        xiaomiCard.addView(buildOptionRow(
            listOf("hide" to "Ocultar la mía", "offset" to "Bajar posición"),
            prefs.getString("hyperCollisionMode", "hide") ?: "hide"
        ) { value ->
            prefs.edit().putString("hyperCollisionMode", value).apply()
            collisionOffsetWrap.visibility = if (value == "offset") View.VISIBLE else View.GONE
            notifyServiceReload()
        })
        collisionOffsetWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if ((prefs.getString("hyperCollisionMode", "hide") ?: "hide") == "offset") View.VISIBLE else View.GONE
        }
        collisionOffsetWrap.addView(buildSeekRow("Bajar separación", "dp", "hyperCollisionOffsetDp", 46, 28, 96))
        xiaomiCard.addView(collisionOffsetWrap)
        xiaomiCard.addView(TextView(this).apply {
            text = "Detecta llamadas, temporizador, grabadora, Spotify, navegación y notificaciones en vivo de HyperOS. Requiere Acceso a notificaciones."
            setTextColor(Color.parseColor(cTextMuted))
            textSize = 10.5f
            setPadding(0, dp(6), 0, 0)
        })
        col.addView(xiaomiCard)

        // Shape & Anchor
        val shapeCard = groupCard("Forma y anclaje")
        shapeCard.addView(subLabel("Anclaje"))
        shapeCard.addView(buildOptionRow(
            listOf("floating" to "Flotante", "top-attached" to "Pegada arriba"),
            prefs.getString("mountStyle", IslandDefaults.MOUNT_STYLE) ?: "floating"
        ) { value ->
            prefs.edit().putString("mountStyle", value).apply()
            notifyServiceReload()
        })
        shapeCard.addView(subLabel("Silueta"))
        shapeCard.addView(buildOptionRow(
            listOf("capsule" to "Cápsula", "squircle" to "Squircle", "hyperbar" to "Barra"),
            prefs.getString("shape", IslandDefaults.SHAPE) ?: "capsule"
        ) { value ->
            prefs.edit().putString("shape", value).apply()
            notifyServiceReload()
        })
        col.addView(shapeCard)

        // Background color card (distinct swatches + live synced hex!)
        val bgCard = groupCard("Color de fondo")
        bgCard.addView(buildSwatchGrid(
            bgSwatches,
            prefs.getString("bgColorHex", IslandDefaults.BACKGROUND_COLOR) ?: IslandDefaults.BACKGROUND_COLOR
        ) { hex ->
            prefs.edit().putString("bgColorHex", hex).commit()
            bgHexInput.setText(hex)
            notifyServiceReload(directBgHex = hex)
        })
        bgCard.addView(buildBgHexRow())
        bgCard.addView(hairline())
        bgCard.addView(buildSeekRow("Opacidad del fondo", "%", "bgOpacity", IslandDefaults.BACKGROUND_OPACITY, 0, 100))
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
            prefs.edit().putString("idleBorderMode", value).apply()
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
            prefs.edit().putString("animPreset", value).apply()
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
        val radiusDp = when (sh) { "squircle" -> 12f; "hyperbar" -> 6f; else -> 999f }

        val raw = safeColor(hex, Color.parseColor("#090A0F"))
        val fill = Color.argb(((op / 100f) * 255).toInt(), Color.red(raw), Color.green(raw), Color.blue(raw))
        val stroke = if (bMode == "off") Color.parseColor("#2A3140") else safeColor(bHex, Color.parseColor(cAccent))
        previewPill.background = GradientDrawable().apply {
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(fill)
            setStroke(dp(if (bMode == "off") 1 else bThick.toInt().coerceAtLeast(1)), stroke)
        }
        if (::bgPreviewNote.isInitialized) {
            val manualSaver = prefs.getBoolean("manualPowerSaver", IslandDefaults.POWER_SAVER_MANUAL)
            val amoled = prefs.getBoolean("amoledInSaver", IslandDefaults.AMOLED_BLACK_IN_SAVER)
            bgPreviewNote.text = if (manualSaver && amoled) {
                "Fondo $hex · Nota: Ahorro AMOLED está forzando negro puro"
            } else {
                "Fondo $hex · Opacidad $op% · Toca la isla arriba para probar"
            }
        }
    }

    // ───────────────────────── TAB 3: ASISTENTE ─────────────────────────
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
            prefs.edit().putBoolean("voiceStrictNoiseFilter", value == "strict").apply()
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
                prefs.edit().putString("voiceWakeWord", w).apply()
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
            prefs.edit().putString("voiceGender", value).apply()
            notifyServiceReload()
        })
        col.addView(voiceCard)

        val addCard = groupCard("Agregar comando")
        val phraseInput = styledInput("", "Frase (ej. abre facebook)")
        val appInput = styledInput("", "App o acción (ej. Facebook)")
        addCard.addView(phraseInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(appInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val addBtn = TextView(this).apply {
            text = "Guardar comando"
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundRect(cAccent, 10f)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                val ph = phraseInput.text.toString().trim().lowercase()
                val tg = appInput.text.toString().trim()
                if (ph.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Escribe la frase del comando", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val arr = loadCommandsJsonArray()
                arr.put(org.json.JSONObject().apply {
                    put("phrase", ph)
                    put("label", if (tg.isNotEmpty()) "Abrir $tg" else ph)
                    put("actionType", if (tg.isNotEmpty()) "open-app" else "flashlight-on")
                    put("targetValue", tg)
                })
                prefs.edit().putString("voiceCommandsJson", arr.toString()).apply()
                phraseInput.setText("")
                appInput.setText("")
                notifyServiceReload()
                rebuildCommandList()
                Toast.makeText(this@MainActivity, "Comando agregado", Toast.LENGTH_SHORT).show()
            }
        }
        addCard.addView(addBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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
            row.addView(TextView(this).apply {
                text = "Quitar"
                setTextColor(Color.parseColor(cDanger))
                textSize = 11f
                setPadding(dp(10), dp(4), dp(2), dp(4))
                setOnClickListener {
                    val cur = loadCommandsJsonArray()
                    val next = org.json.JSONArray()
                    for (j in 0 until cur.length()) {
                        if (j != delIdx) next.put(cur.getJSONObject(j))
                    }
                    prefs.edit().putString("voiceCommandsJson", next.toString()).apply()
                    notifyServiceReload()
                    rebuildCommandList()
                }
            })
            cmdListWrap.addView(row)
            if (i < arr.length() - 1) cmdListWrap.addView(hairline())
        }
    }

    private fun loadCommandsJsonArray(): org.json.JSONArray {
        val raw = prefs.getString("voiceCommandsJson", null)
        if (!raw.isNullOrEmpty()) {
            try { return org.json.JSONArray(raw) } catch (_: Exception) {}
        }
        val arr = org.json.JSONArray()
        VoiceDefaults.COMMANDS.forEach { cmd ->
            arr.put(org.json.JSONObject().apply {
                put("phrase", cmd.phrase)
                put("label", cmd.label)
                put("actionType", cmd.actionType)
                put("targetValue", cmd.targetValue)
            })
        }
        return arr
    }

    // ───────────────────────── TAB 4: BATERÍA ─────────────────────────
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
            prefs.edit().putString("autoSaverTrigger", value).apply()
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

    private fun hairline(): View = View(this).apply {
        setBackgroundColor(Color.parseColor(cCardStroke))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(4)
            bottomMargin = dp(4)
        }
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
        var activeHex = selectedHex.uppercase()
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
                        activeHex = hex.uppercase()
                        restyle()
                        onPick(activeHex)
                    }
                }
                views.add(hex to swatch)
                row.addView(swatch, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(12) })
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
                val raw = bgHexInput.text.toString().trim().uppercase()
                if (Regex("^#[0-9A-F]{6}$").matches(raw)) {
                    prefs.edit().putString("bgColorHex", raw).commit()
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
                prefs.edit().putBoolean(key, checked).apply()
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
        isFloat: Boolean = false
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
                    if (isFloat) prefs.edit().putFloat(key, v.toFloat()).apply()
                    else prefs.edit().putInt(key, v).apply()
                    notifyServiceReload()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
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
                prefs.edit().putInt(key, defaultVal).apply()
                text = "$defaultVal$unit"
                notifyServiceReload()
            }
        }
        fun stepBy(delta: Int) {
            val next = (prefs.getInt(key, defaultVal) + delta).coerceIn(minVal, maxVal)
            prefs.edit().putInt(key, next).apply()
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
