package com.tooler.app.tiles

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import com.tooler.app.customtiles.TileComponentManager
import com.tooler.app.util.TilePanelPrefs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Active tiles get explicit invalidations. Settings tiles read live on each listening session. */
internal object TileStateCoordinator {
    private val main = Handler(Looper.getMainLooper())
    private val active = listOf(ScreenshotTileService::class.java, KeepScreenOnTileService::class.java)
    private val listening = mutableMapOf<ComponentName, BaseTileService>()
    private val awaiting = mutableMapOf<ComponentName, CompletableDeferred<Unit>>()

    fun listening(tile: BaseTileService, started: Boolean) {
        val component = ComponentName(tile, tile.javaClass)
        if (started) {
            listening[component] = tile
            awaiting.remove(component)?.complete(Unit)
        } else if (listening[component] === tile) {
            listening.remove(component)
        }
    }

    fun shellChanged(context: Context) {
        listening[ComponentName(context, BatteryChargeTileService::class.java)]?.refresh()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            request(context, ComponentName(context, ScreenshotTileService::class.java))
        }
    }

    fun request(context: Context, component: ComponentName) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { request(context.applicationContext, component) }
            return
        }
        if (!TilePanelPrefs.isInPanel(context, component)) return
        listening[component]?.let {
            it.refresh()
            return
        }
        try {
            TileService.requestListeningState(context, component)
        } catch (e: RuntimeException) {
            android.util.Log.w("ToolerTiles", "Could not refresh ${component.shortClassName}", e)
        }
    }

    suspend fun recover(context: Context) {
        val components = active.map { ComponentName(context, it) } + TileComponentManager.componentNames(context)
        for (component in components) {
            if (!TilePanelPrefs.isInPanel(context, component)) continue
            if (component in listening) {
                request(context, component)
                continue
            }
            // Let SystemUI start each service before requesting the next. A stale panel entry
            // must not block the remaining tiles or exhaust the broadcast time budget.
            val started = CompletableDeferred<Unit>()
            awaiting[component] = started
            try {
                request(context, component)
                withTimeoutOrNull(500L) { started.await() }
            } finally {
                awaiting.remove(component, started)
            }
        }
    }
}

// BOOT_COMPLETED runs after credential storage is unlocked. Never replay a tile action.
class TileRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val result = goAsync()
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    TileStateCoordinator.recover(context.applicationContext)
                } finally {
                    result.finish()
                }
            }
        }
    }
}