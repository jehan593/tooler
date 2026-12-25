package com.tooler.app.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.widget.Toast
import com.tooler.app.MainActivity
import com.tooler.app.R
import com.tooler.app.util.StatusNotifier
import com.tooler.app.util.hasWriteSecureSettings
import com.tooler.app.util.setSubtitleCompat

private val grayscaleWriter = TileWriter<Boolean>()

class GrayscaleTileService : SettingTileService<Boolean>(grayscaleWriter) {
    override val observedSettings = listOf(Grayscale.ENABLED, Grayscale.MODE).map {
        Settings.Secure.getUriFor(it)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (!hasWriteSecureSettings(this)) {
            val intent = Intent(this, MainActivity::class.java)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }
        val app = applicationContext
        changeSetting(!(desired ?: Grayscale.read(this).isGrayscale)) { target ->
            Grayscale.set(app, target)
        }
    }

    override fun paintTarget(target: Boolean) = paintGrayscale(target, granted = true)

    override fun onWriteFailed() {
        Toast.makeText(this, "Could not change grayscale", Toast.LENGTH_SHORT).show()
    }

    override fun refreshActual() {
        val active = Grayscale.read(this).isGrayscale
        val app = applicationContext
        grayscaleWriter.runOnWorker { Grayscale.reconcile(app) }
        paintGrayscale(active, hasWriteSecureSettings(this))
        StatusNotifier.notifyChanged()
    }

    private fun paintGrayscale(active: Boolean, granted: Boolean) {
        qsTile?.apply {
            icon = Icon.createWithResource(this@GrayscaleTileService, R.drawable.ic_grayscale)
            state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            setSubtitleCompat(if (!granted) "Setup needed" else if (active) "On" else "Off")
            updateTile()
        }
    }
}
