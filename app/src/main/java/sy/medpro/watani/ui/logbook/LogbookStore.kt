package sy.medpro.watani.ui.logbook

import android.content.Context
import org.json.JSONArray

/**
 * Local-store family of [LogbookRepository] (Wave 5 cluster 5
 * batch 5.3: extracted verbatim for the TooManyFunctions cure —
 * the sync family lives in LogbookSync.kt). These are extension
 * functions on the repository object, so the store state (entries,
 * pull mark, flows) stays owned by the object itself; the members
 * they touch are widened private → internal for exactly this seam
 * (the batch-5.1 precedent). Synchronization is the object's own
 * monitor, exactly as the old @Synchronized members held it.
 */

internal fun LogbookRepository.prefsName(uid: String) = "${PREF_BASE}_$uid"

/** N8: loads one account's store into [entries]/[lastPullMs],
 * extracted from [switchAccount] (which keeps the @Synchronized
 * guard, the same-account comparison and the switch itself).
 * Corruption handling is unchanged: a corrupt store starts empty
 * locally AND zeroes the pull mark so the first pull rebuilds in
 * full from the cloud (idempotent merge by id). */
internal fun LogbookRepository.loadStoreFor(context: Context, uid: String) {
    val prefs = context.applicationContext.getSharedPreferences(prefsName(uid), Context.MODE_PRIVATE)
    lastPullMs = prefs.getLong(KEY_LAST_PULL, 0L)
    val raw = prefs.getString(KEY_ENTRIES, null)
    if (raw.isNullOrBlank()) return
    try {
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val e = LogbookEntry.fromLocalJson(arr.getJSONObject(i))
            if (e.id.isNotBlank()) entries.add(e)
        }
    } catch (_: Exception) {
        lastPullMs = 0L
    }
}

internal fun LogbookRepository.persist(context: Context) {
    synchronized(this) {
        val uid = ownerUid ?: return
        val arr = JSONArray()
        entries.forEach { arr.put(it.toLocalJson()) }
        context.applicationContext.getSharedPreferences(prefsName(uid), Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, arr.toString())
            .putLong(KEY_LAST_PULL, lastPullMs)
            .apply()
    }
}

internal fun LogbookRepository.publish() {
    synchronized(this) {
        entriesFlowBacking.value = entries.filter { !it.deleted }
            .sortedWith(compareByDescending<LogbookEntry> { it.seenDate }.thenByDescending { it.updatedAt })
        refreshPendingInfo()
    }
}

internal fun LogbookRepository.refreshPendingInfo() {
    val pending = entries.count { it.isPendingSync() && !it.syncBlocked }
    val blocked = entries.count { it.syncBlocked && it.isPendingSync() && !it.deleted }
    val current = syncInfoBacking.value
    syncInfoBacking.value = current.copy(
        pending = pending,
        blocked = blocked,
        state = when {
            current.state == LogbookSyncState.SYNCING || current.state == LogbookSyncState.AUTH_ERROR -> current.state
            pending == 0 && current.lastSyncAt > 0L -> LogbookSyncState.SYNCED
            pending == 0 -> LogbookSyncState.IDLE
            else -> LogbookSyncState.PENDING
        }
    )
}
