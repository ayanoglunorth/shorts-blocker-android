package com.example.shortsblocker

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ShortsBlockerService : AccessibilityService() {

    companion object {
        private const val TAG = "ShortsDetector"
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val COOLDOWN_MS: Long = 1000
        private const val PREFS_NAME = "ShortsBlockerPrefs"
        private const val KEY_BLOCKING_ACTIVE = "is_blocking_active"
    }

    private var lastBackPressTime: Long = 0

    private val targetViewIds = listOf(
        "$YOUTUBE_PACKAGE:id/reel_recycler",
        "$YOUTUBE_PACKAGE:id/reel_player_view",
        "$YOUTUBE_PACKAGE:id/reel_ui_container",
        "$YOUTUBE_PACKAGE:id/reel_watch_fragment_container"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!getServiceEnabledPref()) return

        if (event == null) return
        val packageName = event.packageName?.toString()
        if (packageName != YOUTUBE_PACKAGE) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }

        val rootNode = rootInActiveWindow ?: return
        for (id in targetViewIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                executeBackAction()
                return
            }
        }
    }

    private fun getServiceEnabledPref(): Boolean {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BLOCKING_ACTIVE, true)
    }

    private fun executeBackAction() {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackPressTime < COOLDOWN_MS) {
            return
        }
        lastBackPressTime = currentTime
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    override fun onInterrupt() {
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "ShortsBlockerService Connected")
    }
}
