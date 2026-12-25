package com.tooler.app.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import com.tooler.app.MainActivity
import com.tooler.app.R
import com.tooler.app.util.hasWriteSecureSettings
import com.tooler.app.util.setSubtitleCompat

private val dnsWriter = TileWriter<PrivateDnsMode>()

/**
 * Toggles Private DNS Automatic <-> the hostname saved on the device (Off moves to Auto first —
 * see PrivateDns.kt). Unlike Battery Charge Optimization it can read the live mode back. Same
 * WRITE_SECURE_SETTINGS gate as the Battery tile; with no hostname saved to toggle into, tapping
 * opens the app where one can be typed.
 */
class PrivateDnsTileService : SettingTileService<PrivateDnsMode>(dnsWriter) {
    override val observedSettings = listOf(
        android.provider.Settings.Global.getUriFor("private_dns_mode"),
        android.provider.Settings.Global.getUriFor("private_dns_specifier"),
    )

    private var privateDnsReceiverRegistered = false
    private val privateDnsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { if (desired == null) refresh() }
    }

    override fun startObserving() {
        if (privateDnsReceiverRegistered) return
        val filter = IntentFilter("android.net.action.PRIVATE_DNS_MODE_CHANGED")
        ContextCompat.registerReceiver(this, privateDnsReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        privateDnsReceiverRegistered = true
    }

    override fun stopObserving() {
        if (!privateDnsReceiverRegistered) return
        unregisterReceiver(privateDnsReceiver)
        privateDnsReceiverRegistered = false
    }

    override fun onClick() {
        super.onClick()
        if (hasWriteSecureSettings(this)) {
            val target = nextPrivateDnsMode(desired ?: currentPrivateDnsMode(this), currentPrivateDnsHostname(this))
                ?: return openAppForSetup()
            val app = applicationContext
            changeSetting(target) { setPrivateDnsMode(app, it) }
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

    override fun onWriteFailed() = openAppForSetup()

    override fun paintTarget(target: PrivateDnsMode) = renderPrivateDns(target, currentPrivateDnsHostname(this))

    override fun refreshActual() {
        val granted = hasWriteSecureSettings(this)
        val mode = if (granted) currentPrivateDnsMode(this) else PrivateDnsMode.OFF
        val hostname = if (granted) currentPrivateDnsHostname(this) else null
        renderPrivateDns(if (granted) mode else null, hostname)
    }

    private val dnsWriter = TileWriter<PrivateDnsMode>()

/** `null` shows the setup-needed state. */
    private fun renderPrivateDns(mode: PrivateDnsMode?, hostname: String?) {
        qsTile?.apply {
            if (mode == null) {
                state = Tile.STATE_INACTIVE
                icon = Icon.createWithResource(this@PrivateDnsTileService, R.drawable.ic_dns_off)
                setSubtitleCompat("Setup needed")
                updateTile()
                return
            }
            when (mode) {
                PrivateDnsMode.HOSTNAME -> {
                    icon = Icon.createWithResource(this@PrivateDnsTileService, R.drawable.ic_dns_on)
                    setSubtitleCompat(hostname ?: "Custom")
                    state = Tile.STATE_ACTIVE
                }
                PrivateDnsMode.AUTO -> {
                    icon = Icon.createWithResource(this@PrivateDnsTileService, R.drawable.ic_dns_auto)
                    setSubtitleCompat(if (hostname == null) "Tap to set hostname" else "Automatic")
                    state = Tile.STATE_ACTIVE
                }
                PrivateDnsMode.OFF -> {
                    icon = Icon.createWithResource(this@PrivateDnsTileService, R.drawable.ic_dns_off)
                    setSubtitleCompat("Off")
                    state = Tile.STATE_INACTIVE
                }
            }
            updateTile()
        }
    }
}

