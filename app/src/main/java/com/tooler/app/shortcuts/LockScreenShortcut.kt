package com.tooler.app.shortcuts

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import androidx.core.content.ContextCompat
import com.tooler.app.R

/**
 * Programmatic side of the Lock Screen launcher shortcut. MainActivity uses it to check pinned
 * state (`pinnedShortcuts` is a live read) and to fire `requestPinShortcut`; the picker flow in
 * [LockScreenShortcutActivity] builds the exact same shortcut via [shortcutInfo]/[buildAdaptiveIcon].
 */
val LockScreenShortcut = HomeShortcut(
    "lock_screen_shortcut", R.string.lock_screen_shortcut_label,
    R.drawable.ic_lock_screen_foreground, LockScreenShortcutActivity::class.java
)
val ShellShortcut = HomeShortcut(
    "shell_shortcut", R.string.shell_label,
    R.drawable.ic_shell_foreground, com.tooler.app.ShellActivity::class.java, iconVersion = 1
)

class HomeShortcut(
    private val id: String,
    private val label: Int,
    private val foreground: Int,
    private val activity: Class<out android.app.Activity>,
    private val iconVersion: Int = 0
) {
    // Launchers cache the rasterized icon even across app updates.
    fun refreshPinnedIcon(context: Context) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val pinned = manager.pinnedShortcuts.firstOrNull { it.id == id } ?: return
        if ((pinned.extras?.getInt("iconVersion") ?: 0) < iconVersion) {
            manager.updateShortcuts(listOf(shortcutInfo(context)))
        }
    }


    fun isPinned(context: Context): Boolean {
        val manager = ContextCompat.getSystemService(context, ShortcutManager::class.java) ?: return false
        return manager.pinnedShortcuts.any { it.id == id }
    }

    /** Whether the launcher supports programmatic pinning at all (requestPinShortcut). */
    fun canPrompt(context: Context): Boolean =
        ContextCompat.getSystemService(context, ShortcutManager::class.java)
            ?.isRequestPinShortcutSupported ?: false

    /** Fires the launcher's "pin this shortcut?" prompt. On a non-pinning launcher it's a no-op. */
    fun promptAdd(context: Context) {
        ContextCompat.getSystemService(context, ShortcutManager::class.java)?.let {
            if (it.isRequestPinShortcutSupported) {
                it.requestPinShortcut(shortcutInfo(context), null)
            }
        }
    }

    fun shortcutInfo(context: Context): ShortcutInfo =
        ShortcutInfo.Builder(context, id)
            .setExtras(android.os.PersistableBundle().apply { putInt("iconVersion", iconVersion) })
            .setShortLabel(context.getString(label))
            .setIcon(buildAdaptiveIcon(context))
            .setIntent(Intent(Intent.ACTION_VIEW, null, context, activity))
            .build()

    /** See LockScreenShortcutActivity's doc for why this rasterizes instead of referencing the mipmap:
     *  `ShortcutInfo` doesn't reliably recognize an `<adaptive-icon>` resource and produced a doubled icon. */
    fun buildAdaptiveIcon(context: Context): Icon {
        val sizePx = (108 * context.resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
        ContextCompat.getDrawable(context, foreground)?.apply {
            setBounds(0, 0, sizePx, sizePx)
            draw(canvas)
        }
        return Icon.createWithAdaptiveBitmap(bitmap)
    }
}