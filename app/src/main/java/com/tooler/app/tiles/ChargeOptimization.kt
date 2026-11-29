package com.tooler.app.tiles

import android.content.ContentResolver
import android.content.Context
import android.provider.Settings

/**
 * The hidden `Settings.Secure` keys behind Pixel's charging-optimization screen (Adaptive Charging /
 * Limit to 80%). There is no public API for this — this writes the same two 0/1 flags that screen
 * writes. Writing needs `WRITE_SECURE_SETTINGS`, which a normal app can only get via `pm grant`.
 *
 * The mode can be **written but not read back**: reading throws `SecurityException` for any
 * non-system app on Android 12+ (confirmed on a real device), and `WRITE_SECURE_SETTINGS` doesn't
 * exempt reads. With Shizuku available we can read as shell; otherwise [ChargingModePrefs]
 * remembers the last mode this app wrote — pure OS-forced
 * persistence; if the mode is changed from Settings directly, this goes stale until the next tap.
 */
private const val KEY_ADAPTIVE_CHARGING = "adaptive_charging_enabled"
private const val KEY_CHARGE_OPTIMIZATION = "charge_optimization_mode"

enum class ChargingMode { OFF, ADAPTIVE, LIMIT_80 }

private object ChargingModePrefs {
    private const val PREFS_NAME = "charging_mode"
    private const val KEY_LAST_MODE = "last_mode"

    fun read(context: Context): ChargingMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ChargingMode.entries.getOrElse(prefs.getInt(KEY_LAST_MODE, 0)) { ChargingMode.OFF }
    }

    fun write(context: Context, mode: ChargingMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAST_MODE, mode.ordinal)
            .apply()
    }
}

/** The last mode this app set — can't be a live read (see the file doc). */
fun lastKnownChargingMode(context: Context): ChargingMode = ChargingModePrefs.read(context)


/** Read live on a worker; Android may restrict direct reads even with WRITE_SECURE_SETTINGS. */
fun syncChargingMode(context: Context): ChargingMode {
    fun read(key: String): Int? = try {
        Settings.Secure.getString(context.contentResolver, key)?.toIntOrNull()
    } catch (_: SecurityException) {
        val result = com.tooler.app.util.ShizukuUtils.runCommandForOutput("settings get secure $key")
        if (result.exitCode == 0) result.errorOutput.trim().toIntOrNull() else null
    }
    val optimization = read(KEY_CHARGE_OPTIMIZATION)
    val adaptive = if (optimization == 1) 0 else read(KEY_ADAPTIVE_CHARGING)
    val live = when {
        optimization == 1 -> ChargingMode.LIMIT_80
        adaptive == 1 -> ChargingMode.ADAPTIVE
        optimization == 0 && adaptive == 0 -> ChargingMode.OFF
        else -> null
    }
    if (live != null && live != ChargingModePrefs.read(context)) ChargingModePrefs.write(context, live)
    return live ?: ChargingModePrefs.read(context)
}

/** The next mode for one tap. */
fun nextChargingMode(current: ChargingMode): ChargingMode = when (current) {
    ChargingMode.OFF -> ChargingMode.ADAPTIVE
    ChargingMode.ADAPTIVE -> ChargingMode.LIMIT_80
    ChargingMode.LIMIT_80 -> ChargingMode.ADAPTIVE
}

/**
 * Cycles Adaptive Charging <-> Limit to 80%, writing the two keys in the same per-transition order
 * as [TebbeUbben/ChargeQuickTile](https://github.com/TebbeUbben/ChargeQuickTile). Off is never a
 * reachable step — from the pre-first-tap default the first tap goes to Adaptive, so the tile never
 * turns optimization off on its own. Returns false if the write throws (permission missing).
 */
fun advanceChargingMode(context: Context): Boolean {
    val contentResolver: ContentResolver = context.contentResolver
    val next = nextChargingMode(syncChargingMode(context))
    return try {
        when (next) {
            ChargingMode.ADAPTIVE -> {
                Settings.Secure.putInt(contentResolver, KEY_CHARGE_OPTIMIZATION, 0)
                Settings.Secure.putInt(contentResolver, KEY_ADAPTIVE_CHARGING, 1)
            }
            ChargingMode.LIMIT_80 -> {
                Settings.Secure.putInt(contentResolver, KEY_ADAPTIVE_CHARGING, 0)
                Settings.Secure.putInt(contentResolver, KEY_CHARGE_OPTIMIZATION, 1)
            }
            ChargingMode.OFF -> {
                Settings.Secure.putInt(contentResolver, KEY_CHARGE_OPTIMIZATION, 0)
                Settings.Secure.putInt(contentResolver, KEY_ADAPTIVE_CHARGING, 0)
            }
        }
        ChargingModePrefs.write(context, next)
        true
    } catch (e: SecurityException) {
        false
    }
}
