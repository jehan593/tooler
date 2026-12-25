package com.tooler.app

import android.app.Application
import android.os.Handler
import com.tooler.app.tiles.LockedQsReceiver
import com.tooler.app.tiles.TileStateCoordinator
import com.tooler.app.util.ShizukuUtils
import com.tooler.app.util.StatusBarFlags

/**
 * Process-wide setup shared by tiles, shortcuts, and activities. Keeps cold starts light: the Lock
 * Quick Settings receiver is registered only while enabled, and custom-tile repair runs from
 * MainActivity.
 */
class ToolerApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Keeps ShizukuUtils' binder cache in sync when the Shizuku server (re)attaches.
        StatusBarFlags.initialize(this)
        ShizukuUtils.initialize()

        // No work here unless the user actually enabled Lock Quick Settings.
        LockedQsReceiver.syncRegistration(this)
        // A startup clear may fail before Shizuku attaches. Retry only if the receiver is armed.
        rikka.shizuku.Shizuku.addBinderReceivedListenerSticky {
            Handler(mainLooper).post {
                LockedQsReceiver.onBinderReceived(this)
                TileStateCoordinator.shellChanged(this)
            }
        }
        rikka.shizuku.Shizuku.addBinderDeadListener {
            Handler(mainLooper).post { TileStateCoordinator.shellChanged(this) }
        }
        rikka.shizuku.Shizuku.addRequestPermissionResultListener { _, _ ->
            Handler(mainLooper).post { TileStateCoordinator.shellChanged(this) }
        }
    }

    override fun onTerminate() {
        LockedQsReceiver.unregisterAll(this)
        super.onTerminate()
    }
}
