package sy.medpro.watani.ui.logbook

import android.content.Context
import org.json.JSONObject
import sy.medpro.watani.data.WorkerActivationApi

/** Pull family of [LogbookRepository] (detekt cure, batch 5.3
 * follow-up): one page of the pull loop is [pullOnePage], its
 * body verdict is [pullPageFromBody], and the per-item merge is
 * [applyPulledItem] — all verbatim from LogbookSync.kt, so
 * [pullDelta] itself stays a flat loop. */

/** One page of the pull loop, verbatim from [pullDelta]: the
 * account re-check, the GET, and the code dispatch. */
internal suspend fun LogbookRepository.pullOnePage(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    syncUid: String,
    authFailedIn: Boolean
): PullPageResult {
    if (synchronized(this) { ownerUid } != syncUid) {
        syncInfoBacking.value = syncInfoBacking.value.copy(state = LogbookSyncState.IDLE)
        return PullPageResult(authFailedIn, finished = true, aborted = true)
    }
    val since = synchronized(this) { lastPullMs }
    val res = WorkerActivationApi.getFromWorker(user, "/v1/logbook?since=$since&limit=200")
    return when {
        res.code == HTTP_UNAUTHORIZED || res.code == -1 ->
            PullPageResult(authFailed = true, finished = true, aborted = false)
        res.code != HTTP_OK ->
            PullPageResult(authFailedIn, finished = true, aborted = false)
        else -> pullPageFromBody(context, res.body, syncUid, authFailedIn)
    }
}

/** The OK-page verdict of [pullOnePage]: parse, merge, and
 * decide whether another page follows. */
private fun LogbookRepository.pullPageFromBody(
    context: Context,
    body: String?,
    syncUid: String,
    authFailedIn: Boolean
): PullPageResult {
    val root = try { JSONObject(body ?: "") } catch (_: Exception) { null }
    val arr = root?.takeIf { it.optBoolean("ok", false) }?.optJSONArray("entries")
    if (arr == null) {
        return PullPageResult(authFailedIn, finished = true, aborted = false)
    }
    val mergeAborted = mergePullPage(context, arr, syncUid)
    if (mergeAborted) {
        syncInfoBacking.value = syncInfoBacking.value.copy(state = LogbookSyncState.IDLE)
    }
    return PullPageResult(
        authFailed = authFailedIn,
        finished = mergeAborted || arr.length() < PAGE_SIZE_LIMIT,
        aborted = mergeAborted
    )
}

/** Merges one pulled item (LWW by updatedAt, tombstones included).
 * Called only under the repository lock (from [mergePullPage]).
 * Flattened verbatim from LogbookSync.kt: the deleted branch and
 * the data branch are siblings, and the in-place replacement is
 * [replacePulledEntry], so no block nests past three levels. */
internal fun LogbookRepository.applyPulledItem(item: JSONObject) {
    val id = item.optString("id", "")
    if (id.isNotBlank()) {
        val remoteUpdated = item.optLong("updatedAt", 0L)
        if (remoteUpdated > lastPullMs) {
            lastPullMs = minOf(remoteUpdated, System.currentTimeMillis())
        }
        val local = findById(id)
        val data = item.optJSONObject("data")
        when {
            item.optBoolean("deleted", false) -> {
                // قبر وارد: يزيل المحلي ما لم يحمل تعديلًا أحدث منه.
                if (local != null && local.updatedAt <= remoteUpdated) {
                    entries.removeAll { it.id == id }
                }
            }
            data != null -> {
                val remote = LogbookEntry.fromDataJson(
                    LogbookEntryDraft(
                        id = id, data = data, updatedAt = remoteUpdated,
                        deleted = false, syncedUpdatedAt = remoteUpdated
                    )
                )
                mergePulledEntry(local, remote, remoteUpdated)
            }
        }
    }
}

/** The local-vs-remote decision of [applyPulledItem]'s data
 * branch, verbatim: add when absent, restore over an older local
 * tombstone, replace when the remote is newer, else keep the
 * local entry (its pending push, if any, settles it). */
private fun LogbookRepository.mergePulledEntry(
    local: LogbookEntry?,
    remote: LogbookEntry,
    remoteUpdated: Long
) {
    when {
        local == null -> entries.add(remote)
        local.deleted -> {
            // قبرنا المحلي أقدم من نسخة الخادم: الحذف خسر، تُستعاد النسخة.
            if (local.updatedAt < remoteUpdated) {
                replacePulledEntry(remote.id, remote)
            }
        }
        remoteUpdated > local.updatedAt -> replacePulledEntry(remote.id, remote)
        // المحلي أحدث أو مساوٍ: يبقى، ودفعه (إن كان معلّقًا) يحسمه.
    }
}

/** In-place replacement of one entry by id (no-op when absent),
 * verbatim from [applyPulledItem]'s two replace branches. */
private fun LogbookRepository.replacePulledEntry(id: String, remote: LogbookEntry) {
    val idx = entries.indexOfFirst { it.id == id }
    if (idx >= 0) entries[idx] = remote
}
