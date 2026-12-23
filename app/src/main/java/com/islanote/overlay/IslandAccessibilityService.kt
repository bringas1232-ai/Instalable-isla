package com.islanote.overlay

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class IslandAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        IslandOverlayService.liveInstance?.onAccessibilityOverlayChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight stub solely to allow TYPE_ACCESSIBILITY_OVERLAY above HyperOS status bar
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        IslandOverlayService.liveInstance?.onAccessibilityOverlayChanged()
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: IslandAccessibilityService? = null
    }
}
