package com.tooler.app.tiles

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.view.accessibility.AccessibilityEvent
import com.tooler.app.util.StatusNotifier
import com.tooler.app.util.ShizukuUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Does nothing with accessibility events or screen content — it exists purely so the Screenshot
 * tile has a system-trusted caller for `performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)`, the
 * only non-root way to take a screenshot externally. The Lock Screen shortcut reuses it for
 * `GLOBAL_ACTION_LOCK_SCREEN` — a second service for one more action isn't worth a second entry in
 * Settings > Accessibility.
 */
class ScreenshotAccessibilityService : AccessibilityService() {

    private var capture: Job? = null

    // The tile may unbind immediately. The accessibility service owns the delayed action.
    fun captureAfterCollapse(useShell: Boolean) {
        capture?.cancel()
        capture = CoroutineScope(Dispatchers.Main.immediate).launch {
            if (useShell) {
                withContext(Dispatchers.IO) { ShizukuUtils.runCommand("cmd statusbar collapse") }
            } else if (android.os.Build.VERSION.SDK_INT >= 31) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            }
            delay(450) // Let the shade finish collapsing before capturing.
            if (instance === this@ScreenshotAccessibilityService) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        requestTileRefresh()
        StatusNotifier.notifyChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        capture?.cancel()
        instance = null
        requestTileRefresh()
        StatusNotifier.notifyChanged()
        return super.onUnbind(intent)
    }

    // Repaints the tile right after the user flips the accessibility toggle in Settings.
    private fun requestTileRefresh() {
        TileStateCoordinator.request(
            applicationContext, ComponentName(applicationContext, ScreenshotTileService::class.java)
        )
    }

    companion object {
        var instance: ScreenshotAccessibilityService? = null
            private set
    }
}
