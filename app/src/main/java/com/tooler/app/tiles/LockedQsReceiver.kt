package com.tooler.app.tiles

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import com.tooler.app.util.StatusBarFlags

/**
 * Reconciles live device state; broadcasts are only wake-up signals. Registered only while Lock
 * Quick Settings is on.
 */
class LockedQsReceiver : BroadcastReceiver() {
    private var appContext: Context? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val keyguardPoll = object : Runnable {
        override fun run() {
            val context = appContext ?: return
            val power = context.getSystemService(PowerManager::class.java)
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            if (!shouldLockQuickSettings(isLockedQsEnabled(context), power.isInteractive, keyguard.isKeyguardLocked)) {
                StatusBarFlags.clearAll()
            } else if (power.isInteractive) {
                // Keep watching throughout the lock screen, including a late biometric/Smart Lock
                // unlock. The old four-second timeout missed those when USER_PRESENT was absent.
                mainHandler.postDelayed(this, KEYGUARD_POLL_MS)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // A late toggle-off can leave a queued broadcast; never re-disable again in that case.
        if (!isLockedQsEnabled(context)) return
        // USER_PRESENT is the safety net: unlock always clears the hidden-panel flag.
        reconcile(context)
    }

    /** Also called on process startup and Shizuku reconnection to repair stranded system flags. */
    fun reconcile(context: Context) {
        appContext = context.applicationContext
        mainHandler.removeCallbacks(keyguardPoll)
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (shouldLockQuickSettings(isLockedQsEnabled(context), power.isInteractive, keyguard.isKeyguardLocked)) {
            StatusBarFlags.requestDisable(LOCKED_QS_REQUESTER_ID, setOf(StatusBarFlags.FLAG_QUICK_SETTINGS))
            if (power.isInteractive) mainHandler.postDelayed(keyguardPoll, KEYGUARD_POLL_MS)
        } else {
            StatusBarFlags.clearAll()
        }
    }

    companion object {
        private const val KEYGUARD_POLL_MS = 500L

        // One shared registration decision for every entry point; all calls are on the main thread.
        private var registeredReceiver: LockedQsReceiver? = null

        /** Registers the screen-event receiver only while the feature is actually enabled. */
        fun syncRegistration(context: Context) {
            val app = context.applicationContext
            if (isLockedQsEnabled(app)) {
                if (registeredReceiver != null) return
                val receiver = LockedQsReceiver()
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    app.registerReceiver(receiver, filter)
                }
                registeredReceiver = receiver
                // Re-arm only when the device is actually locked; otherwise reconcile clears it.
                receiver.reconcile(app)
            } else {
                unregisterAll(app)
            }
        }

        fun onBinderReceived(context: Context) {
            registeredReceiver?.reconcile(context.applicationContext)
        }

        fun unregisterAll(context: Context) {
            val receiver = registeredReceiver ?: return
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
            registeredReceiver = null
        }
    }
}
