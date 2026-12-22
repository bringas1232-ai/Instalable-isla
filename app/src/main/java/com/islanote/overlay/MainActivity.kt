package com.islanote.overlay

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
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

    private lateinit var prefs: SharedPreferences
    private lateinit var statusText: TextView

    private lateinit var controlTab: LinearLayout
    private lateinit var designTab: LinearLayout
    private lateinit var batteryTab: LinearLayout
    private lateinit var assistantTab: LinearLayout
    private val tabButtons = mutableListOf<Button>()

    private val borderSwatches = listOf("#FF6900", "#25D366", "#38BDF8", "#A855F7", "#FFFFFF", "#EF4444", "#F59E0B")
    private val bgSwatches = listOf("#050507", "#0F172A", "#1E1B4B", "#14231D", "#2B1420", "#1F1F23")

    @SuppressLint("BatteryLife")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(IslandOverlayService.PREFS_NAME, Context.MODE_PRIVATE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
            }
        }

        val rootFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0C0D10"))
            setPadding(dp(16), dp(34), dp(16), 0)
        }

        rootFrame.addView(TextView(this).apply {
            text = "Isla Note · Redmi Note 14 Pro+ 5G"
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
        })

        statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, dp(4), 0, dp(12))
        }
        rootFrame.addView(statusText)

        // 3 Clean Tabs: Control | Personalizar | Batería
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundRect("#15171C", 12f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val names = listOf("Control", "Diseño", "Asistente", "Batería")
        names.forEachIndexed { idx, label ->
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 11f
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(btn)
            tabBar.addView(btn, LinearLayout.LayoutParams(0, dp(38), 1f))
        }
        rootFrame.addView(tabBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        val scroll = ScrollView(this)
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
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        val listenerOk = isNotificationServiceEnabled()
        val usageOk = hasUsageStatsPermission()
        val running = IslandOverlayService.isRunning
        statusText.text = buildString {
            append(if (running) "● Activa" else "○ Detenida")
            append(" · ")
            append(if (overlayOk) "✓ Superp." else "✗ Superp.")
            append(" · ")
            append(if (listenerOk) "✓ Notif." else "✗ Notif.")
            append(" · ")
            append(if (usageOk) "✓ Uso" else "○ Uso")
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
        controlTab.visibility = if (index == 0) View.VISIBLE else View.GONE
        designTab.visibility = if (index == 1) View.VISIBLE else View.GONE
        assistantTab.visibility = if (index == 2) View.VISIBLE else View.GONE
        batteryTab.visibility = if (index == 3) View.VISIBLE else View.GONE
        tabButtons.forEachIndexed { idx, btn ->
            val active = idx == index
            btn.setTextColor(if (active) Color.WHITE else Color.parseColor("#94A3B8"))
            btn.background = roundRect(if (active) "#FF6900" else "#00000000", 9f)
        }
    }

    private fun notifyServiceReload() {
        if (IslandOverlayService.isRunning) {
            try {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_RELOAD_PREFS
                })
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureServiceRunning(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Primero permite la superposición sobre apps.", Toast.LENGTH_LONG).show()
            return false
        }
        if (!IslandOverlayService.isRunning) {
            ContextCompat.startForegroundService(this, Intent(this, IslandOverlayService::class.java))
        }
        return true
    }

    private fun buildControlTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionTitle("Permisos en HyperOS"))
        col.addView(actionButton("1. Permitir superposición sobre apps", "#FF6900") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        col.addView(actionButton("2. Permitir acceso a notificaciones", "#2563EB") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(actionButton("3. Sin restricciones de batería (Xiaomi)", "#16A34A") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } else {
                Toast.makeText(this, "Ya está sin restricciones.", Toast.LENGTH_SHORT).show()
            }
        })
        col.addView(actionButton("4. Detectar app abierta (color adaptativo)", "#0E7490") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        })

        col.addView(sectionTitle("Control y pruebas en vivo"))
        col.addView(actionButton("Activar Isla Note", "#25D366") {
            if (ensureServiceRunning()) {
                Toast.makeText(this, "Isla Note activada. Tócala arriba para abrirla.", Toast.LENGTH_SHORT).show()
                statusText.postDelayed({ refreshStatus() }, 300)
            }
        })
        col.addView(actionButton("Abrir / cerrar panel rápido", "#0EA5E9") {
            if (ensureServiceRunning()) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_EXPAND_TOGGLE
                })
            }
        })
        col.addView(actionButton("Enviar notificación de prueba", "#A855F7") {
            if (ensureServiceRunning()) {
                val i = Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_INCOMING_NOTIF
                    putExtra(IslandNotificationListener.EXTRA_KEY, "test_${System.currentTimeMillis()}")
                    putExtra(IslandNotificationListener.EXTRA_APP_NAME, "WhatsApp")
                    putExtra(IslandNotificationListener.EXTRA_TITLE, "Prueba de Isla Note")
                    putExtra(IslandNotificationListener.EXTRA_BODY, "Desliza izq/der para quitar o escribe una respuesta.")
                    putExtra(IslandNotificationListener.EXTRA_COLOR, "#25D366")
                    putExtra(IslandNotificationListener.EXTRA_STYLE, "expanded")
                    putExtra(IslandNotificationListener.EXTRA_TIME, "Ahora")
                    putExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false)
                    putExtra(IslandNotificationListener.EXTRA_POP_BANNER, true)
                }
                startService(i)
            }
        })
        col.addView(actionButton("Centrar isla horizontal en cámara", "#475569") {
            prefs.edit().putString("hMode", "camera").apply()
            if (IslandOverlayService.isRunning) {
                startService(Intent(this, IslandOverlayService::class.java).apply {
                    action = IslandOverlayService.ACTION_RESET_H
                })
            }
            Toast.makeText(this, "Posición horizontal restablecida.", Toast.LENGTH_SHORT).show()
        })
        col.addView(actionButton("Detener Isla Note", "#334155") {
            stopService(Intent(this, IslandOverlayService::class.java))
            Toast.makeText(this, "Isla detenida.", Toast.LENGTH_SHORT).show()
            statusText.postDelayed({ refreshStatus() }, 300)
        })

        col.addView(sectionTitle("Posición y tamaño (-1 / +1)"))
        col.addView(buildStepperRow("Desplazamiento X", "px", "offsetX", IslandDefaults.OFFSET_X_DP, -120, 120, 5))
        col.addView(buildStepperRow("Desplazamiento Y", "px", "offsetY", IslandDefaults.OFFSET_Y_DP, -16, 96, 4))
        col.addView(buildStepperRow("Escala de ancho", "%", "widthScale", IslandDefaults.WIDTH_SCALE, 15, 120, 5))
        col.addView(buildStepperRow("Escala de altura", "%", "heightScale", IslandDefaults.HEIGHT_SCALE, 40, 140, 5))

        return col
    }

    private fun buildDesignTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionTitle("Anclaje de la isla"))
        col.addView(buildOptionRow(
            listOf("floating" to "Isla flotante", "top-attached" to "Pegada arriba"),
            prefs.getString("mountStyle", IslandDefaults.MOUNT_STYLE) ?: "floating"
        ) { value ->
            prefs.edit().putString("mountStyle", value).apply()
            notifyServiceReload()
        })

        col.addView(sectionTitle("Forma de la cápsula"))
        col.addView(buildOptionRow(
            listOf("capsule" to "Cápsula", "squircle" to "Squircle", "hyperbar" to "Barra"),
            prefs.getString("shape", IslandDefaults.SHAPE) ?: "capsule"
        ) { value ->
            prefs.edit().putString("shape", value).apply()
            notifyServiceReload()
        })

        col.addView(sectionTitle("Estilo de borde en reposo"))
        col.addView(buildOptionGrid(
            listOf(
                "off" to "Apagado",
                "solid" to "Fijo",
                "rgb" to "RGB",
                "breathing" to "Respiración",
                "aurora" to "Aurora"
            ),
            prefs.getString("idleBorderMode", IslandDefaults.IDLE_BORDER_MODE) ?: "off",
            perRow = 3
        ) { value ->
            prefs.edit().putString("idleBorderMode", value).apply()
            notifyServiceReload()
        })

        col.addView(sectionTitle("Color del borde"))
        col.addView(buildColorPalette(borderSwatches) { hex ->
            prefs.edit().putString("idleBorderColor", hex).apply()
            notifyServiceReload()
        })
        col.addView(buildToggleRow("Priorizar color de la app al recibir notificación", "notifyOverrideBorder", IslandDefaults.NOTIFY_OVERRIDE_BORDER))
        col.addView(buildToggleRow("Adaptar color al abrir apps (apaga reposo)", "adaptiveAppColor", IslandDefaults.ADAPTIVE_APP_COLOR))

        col.addView(sectionTitle("Color de fondo de la isla"))
        col.addView(buildColorPalette(bgSwatches) { hex ->
            prefs.edit().putString("bgColorHex", hex).apply()
            notifyServiceReload()
        })
        col.addView(buildHexInputRow("Hex personalizado", "bgColorHex", IslandDefaults.BACKGROUND_COLOR))

        col.addView(sectionTitle("Apariencia y animación"))
        col.addView(buildSeekRow("Opacidad del color de fondo", "%", "bgOpacity", IslandDefaults.BACKGROUND_OPACITY, 0, 100))
        col.addView(buildSeekRow("Opacidad de notificaciones", "%", "notifOpacity", IslandDefaults.NOTIFICATION_OPACITY, 10, 100))
        col.addView(buildSeekRow("Grosor del borde", "dp", "borderThicknessDp", IslandDefaults.BORDER_THICKNESS_DP.toInt(), 1, 5, isFloat = true))
        col.addView(buildSeekRow("Intensidad de brillo", "%", "glowIntensity", IslandDefaults.GLOW_INTENSITY, 0, 100))
        col.addView(buildSeekRow("Duración del banner", "s", "bannerDurationSec", IslandDefaults.BANNER_DURATION_SEC, 1, 10))

        col.addView(sectionTitle("Curva de animación"))
        col.addView(buildOptionGrid(
            listOf(
                "spring" to "Resorte",
                "elastic" to "Elástica",
                "liquid" to "Líquida",
                "pulse" to "Pulso",
                "instant" to "Instantánea"
            ),
            prefs.getString("animPreset", IslandDefaults.ANIMATION_PRESET) ?: "spring",
            perRow = 3
        ) { value ->
            prefs.edit().putString("animPreset", value).apply()
            notifyServiceReload()
        })

        col.addView(actionButton("Restablecer valores por defecto", "#334155") {
            prefs.edit().clear().apply()
            notifyServiceReload()
            Toast.makeText(this, "Ajustes restablecidos. Vuelve a abrir la pestaña para ver los valores.", Toast.LENGTH_SHORT).show()
            recreate()
        })

        return col
    }

    private fun buildAssistantTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionTitle("Permiso y activación por voz"))
        col.addView(actionButton("Permitir micrófono (Asistente de voz)", "#0EA5E9") {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 20)
        })
        col.addView(buildToggleRow("Asistente de voz activo", "voiceEnabled", VoiceDefaults.ENABLED))
        col.addView(buildToggleRow("Escucha por palabra clave (ej. Bob abre Facebook)", "voiceWakeEnabled", VoiceDefaults.WAKE_WORD_ENABLED))

        val nameRow = cardRow()
        val nameInput = EditText(this).apply {
            setText(prefs.getString("voiceWakeWord", VoiceDefaults.WAKE_WORD) ?: VoiceDefaults.WAKE_WORD)
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine(true)
            hint = "Bob"
            setHintTextColor(Color.parseColor("#64748B"))
        }
        val saveNameBtn = Button(this).apply {
            text = "Guardar"
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            background = roundRect("#FF6900", 8f)
            setOnClickListener {
                val w = nameInput.text.toString().trim().ifEmpty { "Bob" }
                prefs.edit().putString("voiceWakeWord", w).apply()
                notifyServiceReload()
                Toast.makeText(this@MainActivity, "Palabra clave: $w", Toast.LENGTH_SHORT).show()
            }
        }
        nameRow.addView(TextView(this).apply {
            text = "Nombre"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nameRow.addView(nameInput, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })
        nameRow.addView(saveNameBtn, LinearLayout.LayoutParams(dp(76), dp(36)))
        col.addView(nameRow)

        col.addView(sectionTitle("Tipo de voz"))
        col.addView(buildOptionRow(
            listOf("female" to "Femenina", "male" to "Masculina"),
            prefs.getString("voiceGender", VoiceDefaults.VOICE_GENDER) ?: "female"
        ) { value ->
            prefs.edit().putString("voiceGender", value).apply()
            notifyServiceReload()
        })

        col.addView(sectionTitle("Agregar comando de voz"))
        val phraseInput = EditText(this).apply {
            hint = "Frase (ej. abre facebook)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 12f
            setSingleLine(true)
        }
        val appInput = EditText(this).apply {
            hint = "App a abrir (ej. Facebook)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 12f
            setSingleLine(true)
        }
        val cmdForm = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect("#15171C", 12f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        cmdForm.addView(phraseInput)
        cmdForm.addView(appInput)
        cmdForm.addView(actionButton("Guardar comando", "#FF6900") {
            val ph = phraseInput.text.toString().trim().lowercase()
            val tg = appInput.text.toString().trim()
            if (ph.isEmpty()) {
                Toast.makeText(this, "Escribe la frase del comando.", Toast.LENGTH_SHORT).show()
                return@actionButton
            }
            val arr = loadCommandsJsonArray()
            val obj = org.json.JSONObject().apply {
                put("phrase", ph)
                put("label", if (tg.isNotEmpty()) "Abrir $tg" else ph)
                put("actionType", if (tg.isNotEmpty()) "open-app" else "flashlight-on")
                put("targetValue", tg)
            }
            arr.put(obj)
            prefs.edit().putString("voiceCommandsJson", arr.toString()).apply()
            phraseInput.setText("")
            appInput.setText("")
            notifyServiceReload()
            Toast.makeText(this, "Comando guardado.", Toast.LENGTH_SHORT).show()
            recreate()
        })
        col.addView(cmdForm)

        col.addView(sectionTitle("Comandos activos"))
        val arr = loadCommandsJsonArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val row = cardRow()
            val ph = o.optString("phrase", "")
            val lbl = o.optString("label", ph)
            row.addView(TextView(this).apply {
                text = "“$ph”  ·  $lbl"
                setTextColor(Color.WHITE)
                textSize = 11f
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val delIdx = i
            row.addView(TextView(this).apply {
                text = "Quitar"
                setTextColor(Color.parseColor("#FCA5A5"))
                textSize = 11f
                setPadding(dp(8), dp(2), dp(2), dp(2))
                setOnClickListener {
                    val cur = loadCommandsJsonArray()
                    val next = org.json.JSONArray()
                    for (j in 0 until cur.length()) {
                        if (j != delIdx) next.put(cur.getJSONObject(j))
                    }
                    prefs.edit().putString("voiceCommandsJson", next.toString()).apply()
                    notifyServiceReload()
                    recreate()
                }
            })
            col.addView(row)
        }
        return col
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

    private fun buildBatteryTab(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionTitle("Optimización y ahorro de batería"))
        col.addView(buildToggleRow("Ahorro de batería manual", "manualPowerSaver", IslandDefaults.POWER_SAVER_MANUAL))
        col.addView(buildToggleRow("Negro puro AMOLED solo en ahorro", "amoledInSaver", IslandDefaults.AMOLED_BLACK_IN_SAVER))
        col.addView(buildToggleRow("Activar ahorro automáticamente", "autoSaverEnabled", IslandDefaults.AUTO_SAVER_ENABLED))

        col.addView(sectionTitle("Cuándo activar el ahorro automático"))
        col.addView(buildOptionRow(
            listOf("system" to "Modo ahorro teléfono", "percentage" to "Por porcentaje"),
            prefs.getString("autoSaverTrigger", IslandDefaults.AUTO_SAVER_TRIGGER) ?: "percentage"
        ) { value ->
            prefs.edit().putString("autoSaverTrigger", value).apply()
            notifyServiceReload()
        })

        col.addView(buildSeekRow("Activar a partir de", "% o menos", "lowBatteryThreshold", IslandDefaults.LOW_BATTERY_THRESHOLD, 5, 80))

        col.addView(TextView(this).apply {
            text = "Cuando salgas del modo ahorro o la batería suba del porcentaje elegido, la isla regresará automáticamente a tu color de fondo personalizado."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(dp(4), dp(8), dp(4), 0)
        })

        return col
    }

    private fun buildOptionGrid(
        options: List<Pair<String, String>>,
        current: String,
        perRow: Int = 3,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val allButtons = mutableListOf<Pair<String, Button>>()
        options.chunked(perRow).forEach { chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            chunk.forEachIndexed { idx, (id, label) ->
                val btn = Button(this).apply {
                    text = label
                    isAllCaps = false
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    background = roundRect(if (id == current) "#FF6900" else "#1E2129", 10f)
                    setOnClickListener {
                        allButtons.forEach { (btnId, b) ->
                            b.background = roundRect(if (btnId == id) "#FF6900" else "#1E2129", 10f)
                        }
                        onSelect(id)
                    }
                }
                allButtons.add(id to btn)
                row.addView(btn, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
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

    private fun buildColorPalette(hexes: List<String>, onPick: (String) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(10))
        }
        hexes.forEach { hex ->
            val swatch = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(hex))
                    setStroke(dp(2), Color.parseColor("#475569"))
                }
                setOnClickListener {
                    onPick(hex)
                    Toast.makeText(this@MainActivity, "Color $hex aplicado", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(swatch, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) })
        }
        return row
    }

    private fun buildHexInputRow(label: String, key: String, defaultHex: String): LinearLayout {
        val row = cardRow()
        val input = EditText(this).apply {
            setText(prefs.getString(key, defaultHex) ?: defaultHex)
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine(true)
            hint = "#050507"
            setHintTextColor(Color.parseColor("#64748B"))
        }
        val applyBtn = Button(this).apply {
            text = "Aplicar"
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            background = roundRect("#FF6900", 8f)
            setOnClickListener {
                val raw = input.text.toString().trim()
                if (Regex("^#[0-9a-fA-F]{6}$").matches(raw)) {
                    prefs.edit().putString(key, raw.uppercase()).apply()
                    notifyServiceReload()
                    Toast.makeText(this@MainActivity, "Color actualizado", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Usa formato #RRGGBB (ej. #0F172A)", Toast.LENGTH_SHORT).show()
                }
            }
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(input, LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })
        row.addView(applyBtn, LinearLayout.LayoutParams(dp(72), dp(36)))
        return row
    }

    private fun buildToggleRow(label: String, key: String, defaultVal: Boolean): LinearLayout {
        val row = cardRow()
        val sw = Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultVal)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                notifyServiceReload()
            }
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
            background = roundRect("#15171C", 12f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val valueTv = TextView(this).apply {
            text = "$current $unit"
            setTextColor(Color.parseColor("#FF6900"))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valueTv)
        col.addView(header)

        val seek = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (current - minVal).coerceIn(0, maxVal - minVal)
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
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect("#15171C", 12f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val title = TextView(this).apply {
            text = "$label: ${prefs.getInt(key, defaultVal)} $unit"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, 0, dp(6))
        }
        col.addView(title)
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun stepBy(delta: Int) {
            val next = (prefs.getInt(key, defaultVal) + delta).coerceIn(minVal, maxVal)
            prefs.edit().putInt(key, next).apply()
            title.text = "$label: $next $unit"
            notifyServiceReload()
        }
        listOf(
            "-$coarseStep" to { stepBy(-coarseStep) },
            "-1" to { stepBy(-1) },
            "Base" to {
                prefs.edit().putInt(key, defaultVal).apply()
                title.text = "$label: $defaultVal $unit"
                notifyServiceReload()
            },
            "+1" to { stepBy(1) },
            "+$coarseStep" to { stepBy(coarseStep) }
        ).forEachIndexed { idx, (lbl, act) ->
            val b = Button(this).apply {
                text = lbl
                isAllCaps = false
                textSize = 11f
                setTextColor(Color.WHITE)
                background = roundRect("#272B35", 8f)
                setPadding(0, 0, 0, 0)
                setOnClickListener { act() }
            }
            btnRow.addView(b, LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                if (idx < 4) rightMargin = dp(4)
            })
        }
        col.addView(btnRow)
        return col
    }

    private fun cardRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = roundRect("#15171C", 12f)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        }
    }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#FF6900"))
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(12), 0, dp(6))
    }

    private fun actionButton(label: String, hexBg: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        isAllCaps = false
        textSize = 12f
        background = roundRect(hexBg, 12f)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        }
        setOnClickListener { onClick() }
    }

    private fun roundRect(hex: String, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        cornerRadius = radiusDp * resources.displayMetrics.density
        setColor(Color.parseColor(hex))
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
