package com.tooler.app.tiles

import com.tooler.app.util.StatusNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/** Each concrete tile owns one writer, so a rebind cannot start a competing write. */
class TileWriter<T : Any> {
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    internal fun runOnWorker(action: () -> Unit) { scope.launch(worker) { action() } }

    private val queue = SettingQueue<T>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal var listener: SettingTileService<T>? = null
    val desired get() = queue.desired

    // A burst keeps its first write function. It must accept any later target and use
    // application context only, since the original tile can disappear between writes.
    internal fun submit(target: T, write: (T) -> Boolean) {
        if (!queue.offer(target)) return
        scope.launch {
            var attempt = target
            while (true) {
                val success = withContext(worker) {
                    runCatching { write(attempt) }.getOrDefault(false)
                }
                attempt = queue.finish(attempt) ?: run {
                    StatusNotifier.notifyChanged()
                    listener?.settled(success)
                    return@launch
                }
            }
        }
    }
}

abstract class SettingTileService<T : Any>(private val writer: TileWriter<T>) : BaseTileService() {
    protected val desired get() = writer.desired

    override fun onCreate() {
        super.onCreate()
        writer.listener = this
    }

    override fun onDestroy() {
        if (writer.listener === this) writer.listener = null
        super.onDestroy()
    }

    protected fun changeSetting(target: T, write: (T) -> Boolean) {
        paintTarget(target)
        writer.submit(target, write)
    }

    internal fun settled(success: Boolean) {
        if (!success) onWriteFailed()
        refresh()
    }

    final override fun refresh() {
        val target = desired
        if (target == null) refreshActual() else paintTarget(target)
    }

    protected abstract fun paintTarget(target: T)
    protected abstract fun refreshActual()
    protected abstract fun onWriteFailed()
}