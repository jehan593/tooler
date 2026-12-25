package com.tooler.app.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import com.tooler.app.MainActivity
import com.tooler.app.R
import com.tooler.app.util.hasWriteSecureSettings
import com.tooler.app.util.setSubtitleCompat

private val chargeWriter = TileWriter<ChargeTarget>()

// Resolve the tap count against live state on the worker. The preview can be stale before
// the first shell read, and intermediate targets may have been superseded.
data class ChargeTarget(val preview: ChargingMode, val taps: Int)

class BatteryChargeTileService : SettingTileService<ChargeTarget>(chargeWriter) {
    override val observedSettings = listOf(
        android.provider.Settings.Secure.getUriFor("adaptive_charging_enabled"),
        android.provider.Settings.Secure.getUriFor("charge_optimization_mode"),
    )
    private var reading = false
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var destroyed = false

    override fun onDestroy() {
        destroyed = true
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (hasWriteSecureSettings(this)) {
            val pending = desired
            val next = nextChargingMode(pending?.preview ?: lastKnownChargingMode(this))
            val app = applicationContext
            var initial: ChargingMode? = null
            changeSetting(ChargeTarget(next, (pending?.taps ?: 0) + 1)) { target ->
                val start = initial ?: syncChargingMode(app).also { initial = it }
                val first = nextChargingMode(start)
                setChargingMode(app, if (target.taps % 2 == 1) first else nextChargingMode(first))
            }
            return
        } else {
            openAppForSetup()
        }
        refresh()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAppForSetup() {
        val intent = Intent(this, MainActivity::class.java)
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun paintTarget(target: ChargeTarget) = renderChargingMode(target.preview)

    override fun onWriteFailed() {
        android.widget.Toast.makeText(this, "Could not change charging mode", android.widget.Toast.LENGTH_SHORT).show()
    }

    private var readAgain = false

    override fun refreshActual() {
        if (reading) {
            readAgain = true
            return
        }
        renderState()
        reading = true
        val app = applicationContext
        chargeWriter.runOnWorker {
            try {
                runCatching { syncChargingMode(app) }
            } finally {
                mainHandler.post {
                    reading = false
                    if (!destroyed && desired == null) {
                        if (readAgain) {
                            readAgain = false
                            refresh()
                        } else renderState()
                    }
                }
            }
        }
    }

    private fun renderState() {
        val mode = if (hasWriteSecureSettings(this)) lastKnownChargingMode(this) else null
        renderChargingMode(mode)
    }

    /** `null` shows the setup-needed state. */
    private fun renderChargingMode(mode: ChargingMode?) {
        qsTile?.apply {
            if (mode == null) {
                state = Tile.STATE_INACTIVE
                icon = Icon.createWithResource(this@BatteryChargeTileService, R.drawable.ic_battery_off)
                setSubtitleCompat("Setup needed")
                updateTile()
                return
            }
            val (iconRes, label) = when (mode) {
                ChargingMode.OFF -> R.drawable.ic_battery_off to "Off"
                ChargingMode.ADAPTIVE -> R.drawable.ic_battery_adaptive to "Adaptive Charging"
                ChargingMode.LIMIT_80 -> R.drawable.ic_battery_limit_80 to "Limit to 80%"
            }
            icon = Icon.createWithResource(this@BatteryChargeTileService, iconRes)
            setSubtitleCompat(label)
            state = if (mode == ChargingMode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            updateTile()
        }
    }
}
