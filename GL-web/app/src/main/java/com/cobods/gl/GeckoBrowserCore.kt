package com.cobods.gl

import android.content.Context
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController

/** Process-wide Gecko engine owner: one runtime and one reusable browser session. */
object GeckoBrowserCore {
    @Volatile private var runtime: GeckoRuntime? = null
    @Volatile private var session: GeckoSession? = null

    @Synchronized
    fun runtime(context: Context): GeckoRuntime {
        return runtime ?: GeckoRuntime.create(context.applicationContext).also {
            runtime = it
            it.warmUp()
        }
    }

    @Synchronized
    fun acquireSession(context: Context): GeckoSession {
        val engine = runtime(context)
        val existing = session
        if (existing != null && existing.isOpen) return existing
        return GeckoSession().also {
            it.contentDelegate = object : GeckoSession.ContentDelegate {}
            it.open(engine)
            session = it
        }
    }

    @Synchronized
    fun currentSession(): GeckoSession? = session

    @Synchronized
    fun destroySession() {
        try { session?.close() } catch (_: Exception) { }
        session = null
    }

    /** Close sessions before clearing persistent browser data, as required by GeckoView. */
    fun resetAllData(context: Context, onComplete: (Boolean) -> Unit) {
        destroySession()
        runtime(context).storageController.clearData(StorageController.ClearFlags.ALL)
            .accept(
                { onComplete(true) },
                { onComplete(false) }
            )
    }
}
