package com.islanote.overlay

data class AppTagRule(
    val appId: String,
    val appName: String,
    val tagName: String,
    val colorHex: String,
    val style: String, // "expanded" | "border-only" | "dot-only" | "silent"
    val enabled: Boolean
)

object IslandDefaults {
    const val SHAPE = "capsule" // capsule | squircle | hyperbar | split
    const val MOUNT_STYLE = "floating" // floating | top-attached
    const val ANIMATION_PRESET = "elastic" // spring | elastic | liquid | pulse | instant

    const val BACKGROUND_COLOR = "#1714D7"
    const val BACKGROUND_OPACITY = 10
    const val NOTIFICATION_OPACITY = 34
    const val BORDER_THICKNESS_DP = 1.0f
    const val GLOW_INTENSITY = 51
    const val BANNER_DURATION_SEC = 3

    const val IDLE_BORDER_MODE = "breathing" // off | solid | rgb | breathing | aurora
    const val IDLE_BORDER_COLOR = "#38BDF8"
    const val NOTIFY_OVERRIDE_BORDER = true
    const val ADAPTIVE_APP_COLOR = true

    const val OFFSET_X_DP = 0
    const val OFFSET_Y_DP = 5
    const val WIDTH_SCALE = 80
    const val HEIGHT_SCALE = 100
    const val AVOID_HYPER_ISLAND = true

    const val POWER_SAVER_MANUAL = true
    const val AMOLED_BLACK_IN_SAVER = true
    const val AUTO_SAVER_ENABLED = true
    const val AUTO_SAVER_TRIGGER = "percentage"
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
            tagName = "Trabajo",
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

data class VoiceCmdDefault(
    val phrase: String,
    val label: String,
    val actionType: String,
    val targetValue: String
)

object VoiceDefaults {
    const val ENABLED = true
    const val WAKE_WORD = "Bob"
    const val WAKE_WORD_ENABLED = true
    const val VOICE_GENDER = "male" // female | male

    val COMMANDS: List<VoiceCmdDefault> = listOf(
        VoiceCmdDefault("abre facebook", "Abrir Facebook", "open-app", "Facebook"),
        VoiceCmdDefault("abre whatsapp", "Abrir WhatsApp", "open-app", "WhatsApp"),
        VoiceCmdDefault("abre youtube", "Abrir YouTube", "open-app", "YouTube"),
        VoiceCmdDefault("enciende linterna", "Encender linterna", "flashlight-on", ""),
        VoiceCmdDefault("apaga linterna", "Apagar linterna", "flashlight-off", ""),
        VoiceCmdDefault("abre wifi", "Abrir Wi-Fi", "wifi-panel", ""),
        VoiceCmdDefault("modo silencio", "Activar silencio", "silent-mode", ""),
        VoiceCmdDefault("sonido normal", "Sonido normal", "sound-normal", ""),
        VoiceCmdDefault("borra notificaciones", "Borrar notificaciones", "clear-notifications", "")
    )
}
