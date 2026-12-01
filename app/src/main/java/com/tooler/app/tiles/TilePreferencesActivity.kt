package com.tooler.app.tiles

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity

/**
 * Launched by the system when the user long-presses one of Tooler's Quick Settings tiles (in place
 * of the default "App info" screen). Reads [Intent.EXTRA_COMPONENT_NAME] to find out which tile was
 * long-pressed and routes to the most relevant settings screen for it; tiles without a meaningful
 * destination fall through to the app-info page, preserving the stock behaviour.
 *
 * Registered in the manifest with an [TileService.ACTION_QS_TILE_PREFERENCES] intent-filter and
 * protected by BIND_QUICK_SETTINGS_TILE so only System UI can start it.
 */
class TilePreferencesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val component = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME)
        }

        val target = resolve(component)
        val launch = (target ?: appInfoIntent()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(launch)
        finish()
    }

    private fun resolve(component: ComponentName?): Intent? {
        val className = component?.className ?: return null
        return when {
            className.endsWith("ScreenshotTileService") ->
                Intent(this, com.tooler.app.MainActivity::class.java)
            className.endsWith("KeepScreenOnTileService") ->
                specificOrFallback(
                    "android.settings.SCREEN_TIMEOUT_SETTINGS",
                    Settings.ACTION_DISPLAY_SETTINGS
                )
            className.endsWith("VolumeModeTileService") ->
                Intent(Settings.ACTION_SOUND_SETTINGS)
            className.endsWith("BatteryChargeTileService") ->
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY).takeIf {
                    it.resolveActivity(packageManager) != null
                }
            className.endsWith("PrivateDnsTileService") ->
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            className.endsWith("GrayscaleTileService") ->
                specificOrFallback(
                    "com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS",
                    Settings.ACTION_ACCESSIBILITY_SETTINGS
                )
            else -> null // Lock Quick Settings, custom tiles, etc. -> app info
        }
    }

    /** Try a (possibly undocumented) specific settings action; fall back if nothing handles it. */
    private fun specificOrFallback(specificAction: String, fallbackAction: String): Intent {
        val specific = Intent(specificAction)
        return if (specific.resolveActivity(packageManager) != null) specific
        else Intent(fallbackAction)
    }

    private fun appInfoIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
}