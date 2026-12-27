@file:Suppress("UnusedParameter") // 1.2.109 removed by owner order, no-op
package sy.medpro.watani.notify

import android.content.Context

/** 1.2.109: removed by the owner's order — the content-update
 * window/notification must never appear in any form. Kept as a
 * no-op so callers stay untouched; «حمّل الجديد» above each
 * section remains the way updates are fetched. */
object ContentUpdateNotifications {
    fun notifyOnce(
        context: Context,
        manifestVersion: String?,
        groupLabel: String,
        changedCount: Int,
        changedKey: String
    ) {
        // Intentionally silent.
    }
}
