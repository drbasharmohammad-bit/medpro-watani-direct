package sy.medpro.watani.ui.logbook

import android.content.Context
import org.json.JSONObject
import sy.medpro.watani.data.WorkerActivationApi

/**
 * Sync family of [LogbookRepository] (Wave 5 cluster 5 batch 5.3:
 * extracted for the TooManyFunctions cure — the store family lives
 * in LogbookStore.kt). Extension functions on the repository
 * object: the sync state stays owned by the object, the members
 * they touch are widened private → internal for exactly this seam
 * (the batch-5.1 precedent), and `synchronized(this)` is the
 * object's own monitor, exactly as before.
 *
 * Batch 5.3 restructures inside the family (the baseline's
 * CyclomaticComplexMethod / LongMethod / ReturnCount /
 * LoopWithTooManyJumpStatements entries for pushPending and
 * pullDelta): the push loop delegates each entry to [pushOneEntry]
 * and folds its verdict into a [PushStep], and the pull merge
 * delegates each item to [applyPulledItem] — iteration order,
 * side-effect order and early-exit values are unchanged.
 */

/** Outcome of the push phase of syncNow: [aborted] means the
 * account changed mid-cycle and the caller must end the cycle
 * immediately (the phase already settled the visible state). */
internal data class PushOutcome(val authFailed: Boolean, val aborted: Boolean)

/** Outcome of the pull phase of syncNow — see [PushOutcome]. */
internal data class PullOutcome(val authFailed: Boolean, val aborted: Boolean)

/** One pushed entry's verdict for the push loop. */
private enum class PushStep { CONTINUE, AUTH_FAILED, ABORTED }

/** N9: push phase of syncNow, extracted verbatim — same order,
 * same guards, same per-entry semantics. */
internal suspend fun LogbookRepository.pushPending(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    syncUid: String
): PushOutcome {
    var authFailed = false
    var aborted = false
    // ---------- الدفع ----------
    // الأقبار مستثناة من حظر الحجم: حذف إدخال محظور يجب أن ينتشر دائمًا (N3).
    val pendingSnapshot = synchronized(this) { entries.filter { it.isPendingSync() && (!it.syncBlocked || it.deleted) }.sortedBy { it.updatedAt } }
    var index = 0
    while (index < pendingSnapshot.size && !authFailed && !aborted) {
        when (pushOneEntry(context, user, pendingSnapshot[index], syncUid)) {
            PushStep.CONTINUE -> index++
            PushStep.AUTH_FAILED -> authFailed = true
            PushStep.ABORTED -> aborted = true
        }
    }
    return PushOutcome(authFailed = authFailed, aborted = aborted)
}

/** One entry of the push loop: the account guard, the local size
 * guard, and the network push itself, folded to a single verdict. */
private suspend fun LogbookRepository.pushOneEntry(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    entry: LogbookEntry,
    syncUid: String
): PushStep {
    val ownerChanged = synchronized(this) { ownerUid } != syncUid
    // حارس حجم محلي قبل الشبكة: فوق حد الخادم (20KB بايتات UTF-8)
    // يُحظر الرفع ويُعلَّم الإدخال بدل بقائه معلّقًا للأبد بصمت.
    val oversized = !entry.deleted &&
        entry.toDataJson().toString().toByteArray(Charsets.UTF_8).size > MAX_ENTRY_BYTES
    return when {
        ownerChanged -> {
            _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
            PushStep.ABORTED
        }
        oversized -> {
            markSyncBlocked(context, entry)
            PushStep.CONTINUE
        }
        else -> pushOverNetwork(context, user, entry, syncUid)
    }
}

/** Marks one entry upload-blocked (same updatedAt guard as the
 * original inline blocks: a newer local edit is never marked). */
private fun LogbookRepository.markSyncBlocked(context: Context, entry: LogbookEntry) {
    synchronized(this) {
        val idx = entries.indexOfFirst { it.id == entry.id }
        if (idx >= 0 && entries[idx].updatedAt == entry.updatedAt) {
            entries[idx] = entries[idx].copy(syncBlocked = true)
            persist(context)
            publish()
        }
    }
}

/** The network half of one push: post, verdict by status code,
 * and — on an OK answer — the acknowledgement write-back. */
private suspend fun LogbookRepository.pushOverNetwork(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    entry: LogbookEntry,
    syncUid: String
): PushStep {
    val body = JSONObject().apply {
        put("id", entry.id)
        put("updatedAt", entry.updatedAt)
        if (entry.deleted) put("deleted", true) else put("data", entry.toDataJson())
    }
    val res = WorkerActivationApi.postToWorker(user, "/v1/logbook", body)
    return when {
        res.code == HTTP_UNAUTHORIZED || res.code == -1 -> PushStep.AUTH_FAILED
        res.code == HTTP_PAYLOAD_TOO_LARGE -> {
            // الخادم رفض الحجم رغم الحارس المحلي (سباق تحرير): حظر موثّق.
            markSyncBlocked(context, entry)
            PushStep.CONTINUE
        }
        res.code != HTTP_OK -> PushStep.CONTINUE // شبكة/خادم: يبقى معلّقًا لدورة قادمة
        else -> {
            val ok = try { JSONObject(res.body ?: "").optBoolean("ok", false) } catch (_: Exception) { false }
            val applied = try { JSONObject(res.body ?: "").optBoolean("applied", true) } catch (_: Exception) { true }
            if (ok) applyPushAck(context, entry, syncUid, applied)
            PushStep.CONTINUE
        }
    }
}

/** The acknowledgement write-back of a successful push: the tomb
 * is removed when the server applied a delete; otherwise the
 * entry is marked synced at the pushed stamp (an LWW loss is
 * marked pushed too — the pull below imposes the server's copy —
 * so it can never spin forever). */
private fun LogbookRepository.applyPushAck(
    context: Context,
    entry: LogbookEntry,
    syncUid: String,
    applied: Boolean
) {
    synchronized(this) {
        // إقرار دفع بعد await: بلا مالك الدورة لا يُكتب شيء بمخزن غيره.
        val current = if (ownerUid == syncUid) findById(entry.id) else null
        if (current != null && current.updatedAt == entry.updatedAt) {
            if (applied && entry.deleted) {
                entries.removeAll { it.id == entry.id } // الحذف تأكد: يُزال القبر
            } else {
                val idx = entries.indexOfFirst { it.id == entry.id }
                if (idx >= 0) entries[idx] = current.copy(syncedUpdatedAt = entry.updatedAt)
            }
            persist(context)
        }
    }
}

/** N9: pull phase of syncNow, extracted verbatim. [authFailedIn]
 * carries the push phase's auth verdict in; the merged verdict is
 * returned. */
internal suspend fun LogbookRepository.pullDelta(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    syncUid: String,
    authFailedIn: Boolean
): PullOutcome {
    var authFailed = authFailedIn
    var aborted = false
    // ---------- الجلب التفاضلي ----------
    // حدّ مقبول وموثّق (مراجعة مستقلة): الجلب بـupdated_at > since
    // صارمًا؛ إدخالات تتشارك نفس الميلي-ثانية القصوى بما يتجاوز صفحة
    // 200 نظريًا قد تتخطّى — عمليًا طوابع العميل ميلي-ثانية حقيقية
    // والدمج بالمعرّف idempotent، فتُركت الفجوة موثقة لا مُصلَحة
    // بمؤشر مركّب. وسقف العلامة بـ«الآن» يمنع طابعًا مستقبليًا منحرفًا
    // من تجميد الجلب كله.
    if (!authFailed && synchronized(this) { ownerUid } == syncUid) {
        var loops = 0
        while (loops < MAX_SYNC_LOOPS && !aborted) {
            loops++
            if (synchronized(this) { ownerUid } != syncUid) {
                _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
                aborted = true
            } else {
                val since = synchronized(this) { lastPullMs }
                val res = WorkerActivationApi.getFromWorker(user, "/v1/logbook?since=$since&limit=200")
                when {
                    res.code == HTTP_UNAUTHORIZED || res.code == -1 -> {
                        authFailed = true
                        loops = MAX_SYNC_LOOPS
                    }
                    res.code != HTTP_OK -> loops = MAX_SYNC_LOOPS
                    else -> {
                        val root = try { JSONObject(res.body ?: "") } catch (_: Exception) { null }
                        val arr = root?.takeIf { it.optBoolean("ok", false) }?.optJSONArray("entries")
                        if (arr == null) {
                            loops = MAX_SYNC_LOOPS
                        } else {
                            if (mergePullPage(context, arr, syncUid)) {
                                _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
                                aborted = true
                            }
                            if (arr.length() < PAGE_SIZE_LIMIT) loops = MAX_SYNC_LOOPS
                        }
                    }
                }
            }
        }
    }
    return PullOutcome(authFailed = authFailed, aborted = aborted)
}

/** Merges one pulled page under the repository lock; true when
 * the merge was aborted because the account changed while the
 * GET was in flight (nothing is merged into another account's
 * store — N1). */
private fun LogbookRepository.mergePullPage(
    context: Context,
    arr: org.json.JSONArray,
    syncUid: String
): Boolean {
    var mergeAborted = false
    synchronized(this) {
        // إعادة فحص المالك داخل كتلة الدمج نفسها: تبديل حساب
        // أثناء انتظار GET لا يدمج شيئًا بمخزن غير صاحبه (N1).
        if (ownerUid != syncUid) {
            mergeAborted = true
        } else {
            for (i in 0 until arr.length()) {
                applyPulledItem(arr.getJSONObject(i))
            }
            persist(context)
            publish()
        }
    }
    return mergeAborted
}

/** Merges one pulled item (LWW by updatedAt, tombstones included).
 * Called only under the repository lock (from [mergePullPage]). */
private fun LogbookRepository.applyPulledItem(item: JSONObject) {
    val id = item.optString("id", "")
    if (id.isNotBlank()) {
        val remoteUpdated = item.optLong("updatedAt", 0L)
        if (remoteUpdated > lastPullMs) {
            lastPullMs = minOf(remoteUpdated, System.currentTimeMillis())
        }
        val local = findById(id)
        if (item.optBoolean("deleted", false)) {
            // قبر وارد: يزيل المحلي ما لم يحمل تعديلًا أحدث منه.
            if (local != null && local.updatedAt <= remoteUpdated) {
                entries.removeAll { it.id == id }
            }
        } else {
            val data = item.optJSONObject("data")
            if (data != null) {
                val remote = LogbookEntry.fromDataJson(
                    id = id, data = data, updatedAt = remoteUpdated,
                    deleted = false, syncedUpdatedAt = remoteUpdated
                )
                when {
                    local == null -> entries.add(remote)
                    local.deleted -> {
                        // قبرنا المحلي أقدم من نسخة الخادم: الحذف خسر، تُستعاد النسخة.
                        if (local.updatedAt < remoteUpdated) {
                            val idx = entries.indexOfFirst { it.id == id }
                            if (idx >= 0) entries[idx] = remote
                        }
                    }
                    remoteUpdated > local.updatedAt -> {
                        val idx = entries.indexOfFirst { it.id == id }
                        if (idx >= 0) entries[idx] = remote
                    }
                    // المحلي أحدث أو مساوٍ: يبقى، ودفعه (إن كان معلّقًا) يحسمه.
                }
            }
        }
    }
}

/** The sync cycle itself (push, then pull, then settle), run by
 * syncNow once it holds the mutex and has the account's user. */
internal suspend fun LogbookRepository.runSyncCycle(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser
) {
    switchAccount(context, user.uid)
    // مالك هذه الدورة: أي تبديل حساب أثناء الانتظار على الشبكة يوقف
    // الدورة قبل أن تدمج/تحفظ بمخزن غير صاحبها (إصلاح سباق مراجعة مستقلة).
    val syncUid = user.uid
    _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.SYNCING)

    val pushOutcome = pushPending(context, user, syncUid)
    if (!pushOutcome.aborted) {
        val pullOutcome = pullDelta(context, user, syncUid, pushOutcome.authFailed)
        if (!pullOutcome.aborted) {
            settleSyncCycle(pullOutcome.authFailed)
        }
    }
}

/** The settled end of a completed cycle: publish, then the final
 * state (a successful cycle leaves SYNCING explicitly — the
 * pending-info refresh keeps SYNCING sticky by design). */
private fun LogbookRepository.settleSyncCycle(authFailed: Boolean) {
    synchronized(this) { publish() }
    _syncInfo.value = _syncInfo.value.copy(
        state = if (authFailed) LogbookSyncState.AUTH_ERROR else LogbookSyncState.IDLE,
        lastSyncAt = if (authFailed) _syncInfo.value.lastSyncAt else System.currentTimeMillis()
    )
    refreshPendingInfo()
    if (authFailed) _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.AUTH_ERROR)
}
