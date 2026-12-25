package com.tooler.app.tiles

/**
 * Main-thread state shared across rebinds of one tile. Only one write may run at a time.
 * A burst replaces the queued target, never the write already in progress.
 */
internal class SettingQueue<T : Any> {
    var desired: T? = null
        private set

    fun offer(target: T): Boolean {
        val idle = desired == null
        desired = target
        return idle
    }

    fun finish(attempted: T): T? {
        if (desired == attempted) desired = null
        return desired
    }
}