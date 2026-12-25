package com.tooler.app.tiles

import android.content.ComponentName
import android.service.quicksettings.TileService
import com.tooler.app.util.StatusNotifier
import com.tooler.app.util.TilePanelPrefs

/**
 * Shared base for every QS tile: repaints from live state on `onStartListening()` and tracks panel
 * membership in [TilePanelPrefs] via the tile lifecycle callbacks. Emits a [StatusNotifier] tick
 * on add/remove so open screens update their panel state instantly.
 */
abstract class BaseTileService : TileService() {

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    protected open val observedSettings: List<android.net.Uri> = emptyList()
    private var settingsObserved = false
    private val settingsObserver = object : android.database.ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            // Several settings (notably color correction) change multiple keys together.
            mainHandler.removeCallbacks(refreshSettings)
            if (settingsObserved) mainHandler.post(refreshSettings)
        }
    }

    private val refreshSettings = Runnable { if (settingsObserved) refresh() }

    private fun stopSettingsObserver() {
        mainHandler.removeCallbacks(refreshSettings)
        if (settingsObserved) contentResolver.unregisterContentObserver(settingsObserver)
        settingsObserved = false
    }

    /** Repaints this tile from live state. */
    abstract fun refresh()

    final override fun onStartListening() {
        super.onStartListening()
        TilePanelPrefs.setInPanel(this, ComponentName(this, javaClass), true)
        if (!settingsObserved && observedSettings.isNotEmpty()) {
            observedSettings.forEach { contentResolver.registerContentObserver(it, false, settingsObserver) }
            settingsObserved = true
        }
        TileStateCoordinator.listening(this, true)
        startObserving()
        refresh()
    }

    protected open fun startObserving() {}
    protected open fun stopObserving() {}

    override fun onStopListening() {
        TileStateCoordinator.listening(this, false)
        stopSettingsObserver()
        stopObserving()
        super.onStopListening()
    }

    override fun onDestroy() {
        TileStateCoordinator.listening(this, false)
        stopSettingsObserver()
        stopObserving()
        super.onDestroy()
    }

    final override fun onTileAdded() {
        super.onTileAdded()
        TilePanelPrefs.setInPanel(this, ComponentName(this, javaClass), true)
        StatusNotifier.notifyChanged()
    }

    final override fun onTileRemoved() {
        super.onTileRemoved()
        TilePanelPrefs.setInPanel(this, ComponentName(this, javaClass), false)
        StatusNotifier.notifyChanged()
    }
}