package com.tooler.app.util

import android.content.Context
import android.media.AudioManager
import android.os.Build

/**
 * Sets the ringer mode the closest way this device allows.
 *
 * Shizuku can run the phone's own Mute command on API 35+. Older builds use the public setter,
 * which may show a Do Not Disturb icon.
 */
object RingerMode {
    enum class Result { INTERNAL, EXTERNAL, BLOCKED }

    fun current(context: Context): Int =
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode

    fun shellCommandFor(mode: Int): String? = when (mode) {
        AudioManager.RINGER_MODE_NORMAL -> "cmd audio set-ringer-mode NORMAL"
        AudioManager.RINGER_MODE_VIBRATE -> "cmd audio set-ringer-mode VIBRATE"
        AudioManager.RINGER_MODE_SILENT -> "cmd audio set-ringer-mode SILENT"
        else -> null
    }

    /**
     * Runs off the main thread. INTERNAL used the phone's own Mute; EXTERNAL used the public setter;
     * BLOCKED means nothing changed.
     */
    fun set(context: Context, mode: Int): Result {
        if (Build.VERSION.SDK_INT >= 35 && ShizukuUtils.isGranted()) {
            val command = shellCommandFor(mode)
            if (command != null && ShizukuUtils.runCommandForResult(command) == 0) {
                return Result.INTERNAL
            }
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            @Suppress("DEPRECATION")
            audioManager.ringerMode = mode
            Result.EXTERNAL
        } catch (_: SecurityException) {
            Result.BLOCKED
        }
    }
}
