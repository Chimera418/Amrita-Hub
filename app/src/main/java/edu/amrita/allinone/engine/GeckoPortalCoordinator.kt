package edu.amrita.allinone.engine

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

data class PortalBrowserResult(
    val mode: String,
    val payload: String? = null,
    val cancelled: Boolean = false
)

/** Coordinates the foreground GeckoView browser with the sync coroutine. */
object GeckoPortalCoordinator {
    private var pending: CompletableDeferred<PortalBrowserResult>? = null

    @Synchronized
    fun launch(
        context: Context,
        mode: String,
        url: String,
        secondUrl: String? = null
    ): Deferred<PortalBrowserResult> {
        pending?.cancel()
        val result = CompletableDeferred<PortalBrowserResult>()
        pending = result
        context.startActivity(
            Intent(context, PortalBrowserActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(PortalBrowserActivity.EXTRA_MODE, mode)
                .putExtra(PortalBrowserActivity.EXTRA_URL, url)
                .apply {
                    if (!secondUrl.isNullOrBlank()) {
                        putExtra(PortalBrowserActivity.EXTRA_SECOND_URL, secondUrl)
                    }
                }
        )
        return result
    }

    @JvmStatic
    @Synchronized
    fun complete(mode: String, payload: String?) {
        pending?.complete(PortalBrowserResult(mode, payload))
        pending = null
    }

    @JvmStatic
    @Synchronized
    fun cancel(mode: String) {
        pending?.complete(PortalBrowserResult(mode, cancelled = true))
        pending = null
    }
}
