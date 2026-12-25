package com.tooler.app.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import com.tooler.app.R
import com.tooler.app.util.RingerMode
import com.tooler.app.util.ShizukuUtils
import com.tooler.app.util.hasNotificationPolicyAccess
import com.tooler.app.util.setSubtitleCompat
import com.tooler.app.util.StatusNotifier

private val volumeWriter = TileWriter<Int>()

class VolumeModeTileService : SettingTileService<Int>(volumeWriter) {

    private var observing = false
    private val modeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (observing && desired == null) refresh()
            StatusNotifier.notifyChanged()
        }
    }

    override fun startObserving() {
        if (observing) return
        ContextCompat.registerReceiver(this, modeReceiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION), ContextCompat.RECEIVER_EXPORTED)
        observing = true
    }

    override fun stopObserving() {
        if (!observing) return
        unregisterReceiver(modeReceiver)
        observing = false
    }

    override fun onClick() {
        super.onClick()
        val current = desired ?: RingerMode.current(this)
        val next = nextMode(current)
        val involvesMute = next == AudioManager.RINGER_MODE_SILENT || current == AudioManager.RINGER_MODE_SILENT
        // Only the older path needs Do Not Disturb access; don't send users there unnecessarily.
        if (involvesMute && !(Build.VERSION.SDK_INT >= 35 && ShizukuUtils.isGranted()) &&
            !hasNotificationPolicyAccess(this)
        ) {
            openNotificationPolicySettings()
            return
        }
        val app = applicationContext
        changeSetting(next) { RingerMode.set(app, it) != RingerMode.Result.BLOCKED }
    }

    override fun onWriteFailed() {
        android.widget.Toast.makeText(this, "Could not change sound mode", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun nextMode(current: Int): Int = when (current) {
        AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
        AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
        else -> AudioManager.RINGER_MODE_NORMAL
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openNotificationPolicySettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun refreshActual() = paintTarget(RingerMode.current(this))

    override fun paintTarget(target: Int) {
        val mode = target
        qsTile?.apply {
            val (iconRes, label) = when (mode) {
                AudioManager.RINGER_MODE_VIBRATE -> R.drawable.ic_volume_vibrate to "Vibrate"
                AudioManager.RINGER_MODE_SILENT -> R.drawable.ic_volume_silent to "Mute"
                else -> R.drawable.ic_volume_normal to "Normal"
            }
            icon = Icon.createWithResource(this@VolumeModeTileService, iconRes)
            setSubtitleCompat(label)
            // Three positions of one switch — always STATE_ACTIVE. Not "on" vs "off".
            state = Tile.STATE_ACTIVE
            updateTile()
        }
    }
}
