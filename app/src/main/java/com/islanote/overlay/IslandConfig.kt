package com.islanote.overlay

/**
 * Configuración exportada automáticamente desde Isla Note Web Studio.
 * Estos valores son el estado inicial; también puedes ajustar X, Y, Ancho y Alto
 * directamente dentro de la app en tu teléfono.
 */
data class AppTagRule(
    val appId: String,
    val appName: String,
    val tagName: String,
    val colorHex: String,
    val style: String, // "expanded" | "border-only" | "dot-only" | "silent"
    val enabled: Boolean
)

object IslandDefaults {
    const val SHAPE = "split" // capsule | squircle | hyperbar | split
    const val MOUNT_STYLE = "floating" // floating | top-attached
    const val ANIMATION_PRESET = "elastic" // spring | elastic | liquid | pulse | instant

    const val BACKGROUND_COLOR = "#1714D7"
    const val BACKGROUND_OPACITY = 10 // 0..100
    const val NOTIFICATION_OPACITY = 34 // 10..100
    const val BORDER_THICKNESS_DP = 1.0f
    const val GLOW_INTENSITY = 78 // 0..100
    const val GLASS_BLUR_PX = 6 // 0..40
    const val BANNER_DURATION_SEC = 3

    const val IDLE_BORDER_MODE = "breathing" // off | solid | rgb | breathing | aurora
    const val IDLE_BORDER_COLOR = "#38BDF8"
    const val NOTIFY_OVERRIDE_BORDER = true

    const val OFFSET_X_DP = 0
    const val OFFSET_Y_DP = 5
    const val WIDTH_SCALE = 80 // 15..120
    const val HEIGHT_SCALE = 100 // 40..140

    const val POWER_SAVER_MANUAL = false
    const val AMOLED_BLACK_IN_SAVER = true
    const val DISABLE_BLUR_IN_IDLE_SAVER = true
    const val AUTO_SAVER_ENABLED = true
    const val AUTO_SAVER_TRIGGER = "percentage" // system | percentage
    const val LOW_BATTERY_THRESHOLD = 20

    val EXCLUDED_PACKAGES: Set<String> = setOf("com.android.soundrecorder", "com.miui.securitycenter", "com.android.incallui", "com.spotify.music")

    val APP_RULES: Map<String, AppTagRule> = mapOf(
        "com.whatsapp" to AppTagRule(
            appId = "whatsapp",
            appName = "WhatsApp",
            tagName = "Trabajo",
            colorHex = "#25D366",
            style = "expanded",
            enabled = true
        ),
        "org.telegram.messenger" to AppTagRule(
            appId = "telegram",
            appName = "Telegram",
            tagName = "Finanzas",
            colorHex = "#229ED9",
            style = "expanded",
            enabled = true
        ),
        "com.instagram.android" to AppTagRule(
            appId = "instagram",
            appName = "Instagram",
            tagName = "Finanzas",
            colorHex = "#E1306C",
            style = "expanded",
            enabled = true
        ),
        "com.google.android.gm" to AppTagRule(
            appId = "gmail",
            appName = "Gmail",
            tagName = "Finanzas",
            colorHex = "#EA4335",
            style = "expanded",
            enabled = true
        ),
        "com.bancomer.mbanking" to AppTagRule(
            appId = "banco",
            appName = "Banca Móvil",
            tagName = "Finanzas",
            colorHex = "#F59E0B",
            style = "expanded",
            enabled = true
        ),
        "com.spotify.music" to AppTagRule(
            appId = "spotify",
            appName = "Spotify",
            tagName = "Multimedia",
            colorHex = "#1DB954",
            style = "expanded",
            enabled = true
        ),
        "com.android.incallui" to AppTagRule(
            appId = "llamada",
            appName = "Llamada",
            tagName = "Social",
            colorHex = "#10B981",
            style = "expanded",
            enabled = true
        ),
        "com.android.systemui" to AppTagRule(
            appId = "sistema",
            appName = "Sistema HyperOS",
            tagName = "Sistema",
            colorHex = "#FF6900",
            style = "expanded",
            enabled = true
        )
    )
}
