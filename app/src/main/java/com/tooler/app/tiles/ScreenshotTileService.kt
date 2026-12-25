package com.tooler.app.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import com.tooler.app.util.ShizukuUtils
import com.tooler.app.util.isAccessibilityServiceEnabled
import com.tooler.app.util.setSubtitleCompat

class ScreenshotTileService : BaseTileService() {
    override val observedSettings = listOf(
        Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
        Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),
    )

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
        }
        service.captureAfterCollapse(needsShellCollapse)
        refresh()
    }

    private val needsShellCollapse: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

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
}
