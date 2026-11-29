package com.tooler.app.tiles

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import com.tooler.app.util.ShizukuUtils
import com.tooler.app.util.isAccessibilityServiceEnabled
import com.tooler.app.util.setSubtitleCompat
import java.util.concurrent.Executors

class ScreenshotTileService : BaseTileService() {
    override val observedSettings = listOf(
        Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
        Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),
    )

    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var pendingCapture: Runnable? = null
    @Volatile private var destroyed = false

    override fun onDestroy() {
        destroyed = true
        pendingCapture?.let { mainHandler.removeCallbacks(it) }
        pendingCapture = null
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val service = ScreenshotAccessibilityService.instance
        if (service == null) {
            openAccessibilitySettings()
            refresh()
            return
        }

        // API 30 and below need Shizuku to collapse the shade before capture; rooted devices can
        // start it directly, unrooted Android 9/10 need adb after each reboot.
        if (needsShellCollapse) {
            if (!ShizukuUtils.isGranted()) {
                openAppForSetup()
                refresh()
                return
            }
            worker.execute {
                ShizukuUtils.runCommand("cmd statusbar collapse")
                scheduleCapture(service)
            }
        } else {
            service.performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            scheduleCapture(service)
        }
        refresh()
    }

    private val needsShellCollapse: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    private fun scheduleCapture(service: ScreenshotAccessibilityService) {
        if (destroyed) return
        pendingCapture?.let { mainHandler.removeCallbacks(it) }
        val capture = Runnable {
            pendingCapture = null
            if (!destroyed) service.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
        pendingCapture = capture
        mainHandler.postDelayed(capture, SHADE_COLLAPSE_DELAY_MS)
    }

    override fun refresh() {
        // A momentary action — no "on" state, so it stays STATE_INACTIVE even when ready; the
        // subtitle carries the setup-needed distinction instead. Live checks only, never cached.
        val accessibilityReady = isAccessibilityServiceEnabled(this, ScreenshotAccessibilityService::class.java)
        val shellNeeded = needsShellCollapse && !ShizukuUtils.isGranted()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            setSubtitleCompat(when {
                !accessibilityReady -> "Tap to enable"
                shellNeeded -> "Tap to set up"
                else -> null
            })
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAppForSetup() {
        val intent = Intent(this, com.tooler.app.MainActivity::class.java)
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private companion object {
        // The shade's collapse runs ~250-300ms, but some OEM skins add a blur transition on top.
        // 450ms gives margin against that; raise it further if a device still shows a remnant.
        const val SHADE_COLLAPSE_DELAY_MS = 450L
    }
}
