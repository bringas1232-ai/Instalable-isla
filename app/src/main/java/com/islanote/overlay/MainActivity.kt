package com.islanote.overlay

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    private var offsetX = IslandDefaults.OFFSET_X_DP
    private var offsetY = IslandDefaults.OFFSET_Y_DP
    private var widthScale = IslandDefaults.WIDTH_SCALE
    private var heightScale = IslandDefaults.HEIGHT_SCALE

    @SuppressLint("BatteryLife")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(IslandOverlayService.PREFS_NAME, Context.MODE_PRIVATE)
        offsetX = prefs.getInt("offsetX", IslandDefaults.OFFSET_X_DP)
        offsetY = prefs.getInt("offsetY", IslandDefaults.OFFSET_Y_DP)
        widthScale = prefs.getInt("widthScale", IslandDefaults.WIDTH_SCALE)
        heightScale = prefs.getInt("heightScale", IslandDefaults.HEIGHT_SCALE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
            }
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0C0D10"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(32))
        }

        root.addView(TextView(this).apply {
            text = "Isla Note · Redmi Note 14 Pro+ 5G"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(16))
        }
        root.addView(statusText)

        // Step 1: Permissions
        root.addView(sectionTitle("1. Permisos necesarios en HyperOS"))
        root.addView(actionButton("Permitir superposición sobre apps", "#FF6900") {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        })
        root.addView(actionButton("Permitir acceso a notificaciones", "#2563EB") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(actionButton("Sin restricciones de batería (Xiaomi)", "#16A34A") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } else {
                Toast.makeText(this, "Ya está sin restricciones.", Toast.LENGTH_SHORT).show()
            }
        })

        // Step 2: Run / Stop Service
        root.addView(sectionTitle("2. Control de la Isla"))
        root.addView(actionButton("Activar Isla Note", "#25D366") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Primero activa la superposición sobre otras apps.", Toast.LENGTH_LONG).show()
                return@actionButton
            }
            ContextCompat.startForegroundService(this, Intent(this, IslandOverlayService::class.java))
            Toast.makeText(this, "Isla Note activada.", Toast.LENGTH_SHORT).show()
        })
        root.addView(actionButton("Detener Isla Note", "#334155") {
            stopService(Intent(this, IslandOverlayService::class.java))
            Toast.makeText(this, "Isla detenida.", Toast.LENGTH_SHORT).show()
        })
        root.addView(actionButton("Enviar notificación de prueba", "#A855F7") {
            val test = Intent(IslandOverlayService.ACTION_INCOMING_NOTIF).apply {
                setPackage(packageName)
                putExtra(IslandNotificationListener.EXTRA_KEY, "test_${System.currentTimeMillis()}")
                putExtra(IslandNotificationListener.EXTRA_APP_NAME, "WhatsApp")
                putExtra(IslandNotificationListener.EXTRA_TITLE, "Prueba de Isla Note")
                putExtra(IslandNotificationListener.EXTRA_BODY, "Desliza izq/der para quitar o toca para expandir.")
                putExtra(IslandNotificationListener.EXTRA_COLOR, "#25D366")
                putExtra(IslandNotificationListener.EXTRA_STYLE, "expanded")
                putExtra(IslandNotificationListener.EXTRA_TIME, "Ahora")
                putExtra(IslandNotificationListener.EXTRA_CAN_REPLY, false)
            }
            sendBroadcast(test)
        })

        // Step 3: Fine -1 / +1 calibration right on device
        root.addView(sectionTitle("3. Ajuste fino en tu pantalla (-1 / +1)"))
        root.addView(buildStepperRow("Desplazamiento X", "px", -120, 120, { offsetX }) {
            offsetX = it; saveAndReload()
        })
        root.addView(buildStepperRow("Desplazamiento Y", "px", -16, 96, { offsetY }) {
            offsetY = it; saveAndReload()
        })
        root.addView(buildStepperRow("Escala de ancho", "%", 15, 120, { widthScale }) {
            widthScale = it; saveAndReload()
        })
        root.addView(buildStepperRow("Escala de altura", "%", 40, 140, { heightScale }) {
            heightScale = it; saveAndReload()
        })

        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        val overlayOk = Settings.canDrawOverlays(this)
        val listenerOk = isNotificationServiceEnabled()
        statusText.text = buildString {
            append(if (overlayOk) "✓ Superposición activa" else "✗ Falta permiso de superposición")
            append("  ·  ")
            append(if (listenerOk) "✓ Acceso a notificaciones activo" else "✗ Falta acceso a notificaciones")
        }
    }

    private fun saveAndReload() {
        getSharedPreferences(IslandOverlayService.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("offsetX", offsetX)
            .putInt("offsetY", offsetY)
            .putInt("widthScale", widthScale)
            .putInt("heightScale", heightScale)
            .apply()
        sendBroadcast(Intent(IslandOverlayService.ACTION_RELOAD_PREFS).setPackage(packageName))
    }

    private fun buildStepperRow(
        label: String,
        unit: String,
        minVal: Int,
        maxVal: Int,
        getter: () -> Int,
        setter: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#15171C"))
            }
        }
        val title = TextView(this).apply {
            text = "$label: ${getter()} $unit"
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        val minusBtn = smallBtn("-1") {
            val next = (getter() - 1).coerceIn(minVal, maxVal)
            setter(next)
            title.text = "$label: $next $unit"
        }
        val plusBtn = smallBtn("+1") {
            val next = (getter() + 1).coerceIn(minVal, maxVal)
            setter(next)
            title.text = "$label: $next $unit"
        }
        row.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(minusBtn, LinearLayout.LayoutParams(dp(48), dp(36)).apply { rightMargin = dp(6) })
        row.addView(plusBtn, LinearLayout.LayoutParams(dp(48), dp(36)))
        return row.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
    }

    private fun smallBtn(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#272B35"))
        setPadding(0, 0, 0, 0)
        setOnClickListener { onClick() }
    }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#FF6900"))
        textSize = 13f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(16), 0, dp(8))
    }

    private fun actionButton(label: String, hexBg: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        isAllCaps = false
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(hexBg))
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":")
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && TextUtils.equals(packageName, cn.packageName)) return true
            }
        }
        return false
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
