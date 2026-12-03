package sy.medpro.watani.ui.logbook

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.data.WorkerActivationApi

enum class LogbookSyncState { IDLE, SYNCING, SYNCED, PENDING, AUTH_ERROR }

data class LogbookSyncInfo(
    val state: LogbookSyncState = LogbookSyncState.IDLE,
    val pending: Int = 0,
    val lastSyncAt: Long = 0L,
    /** إدخالات محظورة الرفع لتجاوزها حد الحجم السحابي — محفوظة محليًا وتحتاج تقليصًا. */
    val blocked: Int = 0
)

/**
 * مستودع سجلّ الحالات الشخصي — Offline-first بثلاث قواعد لا تُكسر:
 *
 * 1. **الحفظ المحلي الفوري أولًا ودائمًا:** كل إنشاء/تعديل/حذف يُكتب لحظيًا
 *    في ملف prefs خاص بالحساب (`watani_logbook_<uid>`، على نمط
 *    OfflineStudyVault وملاحظاتي) قبل أي تفكير بالشبكة. قتل التطبيق أثناء
 *    الكتابة لا يضيّع شيئًا لأن المحرّر يحفظ كل تغيير فور وقوعه.
 * 2. **العزل بالحساب:** المخزن يُفتح بـuid الحالي حصرًا؛ تبديل الحساب يبدّل
 *    المخزن (switchAccount) ولا يمسّ مخزن غيره، والخروج لا يحذف شيئًا —
 *    بيانات كل طالب تبقى تحت uid-ه بجهازه وتعود عند عودته.
 * 3. **المزامنة انتهازية وصامتة:** الدفع/الجلب عبر WorkerActivationApi
 *    برمز Firebase ID (الخادم يستخرج uid من الرمز المُتحقَّق — العميل لا
 *    يرسل uid أبدًا). الفشل لا يحجب ولا ينبّه: يبقى الإدخال «معلّقًا»
 *    (updatedAt > syncedUpdatedAt) ويُعاد دفعه بالمزامنة التالية.
 *
 * حلّ التعارض: الأحدث بـupdatedAt يفوز (LWW) باتجاهي الدفع والجلب؛ خاسر
 * التعارض عند الدفع (applied=false من الخادم) يقبل نسخة الخادم عند الجلب
 * اللاحق في نفس دورة المزامنة — موثّق بقرار تصميم بالوثيقة المرافقة.
 */
object LogbookRepository {

    private const val HTTP_OK = 200
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_PAYLOAD_TOO_LARGE = 413
    private const val PAGE_SIZE_LIMIT = 200
    private const val MAX_SYNC_LOOPS = 10
    private const val MAX_ENTRY_BYTES = 20480

    private const val PREF_BASE = "watani_logbook"
    private const val KEY_ENTRIES = "entries_json"
    private const val KEY_LAST_PULL = "last_pull_ms"

    private var ownerUid: String? = null
    private var loaded = false
    private val entries = mutableListOf<LogbookEntry>()
    private var lastPullMs: Long = 0L

    private val _entriesFlow = MutableStateFlow<List<LogbookEntry>>(emptyList())
    val entriesFlow: StateFlow<List<LogbookEntry>> = _entriesFlow.asStateFlow()

    private val _syncInfo = MutableStateFlow(LogbookSyncInfo())
    val syncInfo: StateFlow<LogbookSyncInfo> = _syncInfo.asStateFlow()

    private val syncMutex = Mutex()

    private fun prefsName(uid: String) = "${PREF_BASE}_$uid"

    /** يفتح مخزن الحساب المطلوب؛ تبديل الحساب يبدّل المخزن بلا حذف أي شيء. */
    @Synchronized
    fun switchAccount(context: Context, uid: String) {
        if (loaded && ownerUid == uid) return
        ownerUid = uid
        entries.clear()
        lastPullMs = 0L
        loadStoreFor(context, uid)
        loaded = true
        publish()
    }

    /** N8: loads one account's store into [entries]/[lastPullMs],
     * extracted from [switchAccount] (which keeps the @Synchronized
     * guard, the same-account comparison and the switch itself).
     * Corruption handling is unchanged: a corrupt store starts empty
     * locally AND zeroes the pull mark so the first pull rebuilds in
     * full from the cloud (idempotent merge by id). */
    private fun loadStoreFor(context: Context, uid: String) {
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

    @Synchronized
    private fun persist(context: Context) {
        val uid = ownerUid ?: return
        val arr = JSONArray()
        entries.forEach { arr.put(it.toLocalJson()) }
        context.applicationContext.getSharedPreferences(prefsName(uid), Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, arr.toString())
            .putLong(KEY_LAST_PULL, lastPullMs)
            .apply()
    }

    @Synchronized
    private fun publish() {
        _entriesFlow.value = entries.filter { !it.deleted }
            .sortedWith(compareByDescending<LogbookEntry> { it.seenDate }.thenByDescending { it.updatedAt })
        refreshPendingInfo()
    }

    private fun refreshPendingInfo() {
        val pending = entries.count { it.isPendingSync() && !it.syncBlocked }
        val blocked = entries.count { it.syncBlocked && it.isPendingSync() && !it.deleted }
        val current = _syncInfo.value
        _syncInfo.value = current.copy(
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

    /** إنشاء فوري محفوظ محليًا من قالب اختصاص — قلب «الكتابة السريعة». */
    @Synchronized
    fun createEntry(context: Context, uid: String, specialty: String): LogbookEntry {
        switchAccount(context, uid)
        val now = System.currentTimeMillis()
        val entry = LogbookEntry(createdAt = now, updatedAt = now, seenDate = now, specialty = specialty)
        entries.add(0, entry)
        persist(context)
        publish()
        // بوابة الأدوات (1.2.54): إنشاء قيد جديد = استخدام واحد
        // للسجلّ (التعديلات اللاحقة على القيد نفسه لا تُحتسب).
        sy.medpro.watani.data.ToolUsageStore.recordUse(context, "logbook")
        return entry
    }

    /** حفظ تعديل (يستدعيه المحرّر عند كل تغيير) — كتابة محلية فورية كاملة. */
    @Synchronized
    fun saveEntry(context: Context, uid: String, entry: LogbookEntry) {
        switchAccount(context, uid)
        val idx = entries.indexOfFirst { it.id == entry.id }
        if (idx < 0) return
        entries[idx] = entry
        persist(context)
        publish()
    }

    /** حذف = قبر محلي (لا إزالة) حتى يؤكد الخادم، حتى يصل الحذف لبقية الأجهزة. */
    @Synchronized
    fun deleteEntry(context: Context, uid: String, id: String) {
        switchAccount(context, uid)
        val idx = entries.indexOfFirst { it.id == id }
        if (idx < 0) return
        // تصفير syncBlocked مع القبر: الحذف يجب أن ينتشر دائمًا، ولو كان
        // الإدخال محظور الرفع لحجمه (قبرٌ محظور كان سيعلق للأبد — مراجعة).
        // والطابع رتيب كالبقية حتى لا يولد قبرٌ غير معلّق بنفس الميلي-ثانية.
        entries[idx] = entries[idx].copy(
            deleted = true,
            updatedAt = maxOf(System.currentTimeMillis(), entries[idx].updatedAt + 1),
            syncBlocked = false
        )
        persist(context)
        publish()
    }

    /**
     * رمي محلي نهائي بلا قبر — مشروع حصرًا لإدخال لم يُزامَن قط
     * (syncedUpdatedAt == 0) وتُرك فارغًا: لا وجود له خادميًا ولا بجهاز آخر،
     * فلا شيء يُعلَّم بالحذف. المستدعي (المحرّر) يتحقق من الشرطين.
     */
    @Synchronized
    fun discardLocal(context: Context, uid: String, id: String) {
        switchAccount(context, uid)
        val target = entries.firstOrNull { it.id == id } ?: return
        if (target.syncedUpdatedAt != 0L) return
        // حارس محتوى بنفس المستودع (لا اعتماد على فحص المستدعي): إدخال يحمل
        // أي محتوى لا يُرمى أبدًا بهذا المسار — حذفه قرار صريح بقبر.
        if (target.hasContent()) return
        entries.removeAll { it.id == id }
        persist(context)
        publish()
    }

    /**
     * تفريغ أخير عند إغلاق المحرّر: مسودة المحرّر لقطة قد تسبق نسخة
     * المستودع (إن استبدلها جلب أثناء التحرير). إن اختلف محتواها عن
     * المخزَّن تُحفظ بطابع أحدث من المخزَّن حتمًا حتى لا يضيع تحرير
     * الإغلاق بصمت ولا يتراجع طابعٌ فوق نسخة أحدث بلا محتوى جديد.
     */
    @Synchronized
    fun flushDraft(context: Context, uid: String, draft: LogbookEntry) {
        switchAccount(context, uid)
        val idx = entries.indexOfFirst { it.id == draft.id }
        if (idx < 0) return
        val current = entries[idx]
        if (current.deleted) return // قبر قائم لا يُحيى بتفريغ مسودة أبدًا
        if (current.toDataJson().toString() == draft.toDataJson().toString() && current.deleted == draft.deleted) return
        entries[idx] = draft.copy(
            updatedAt = maxOf(System.currentTimeMillis(), current.updatedAt + 1),
            syncedUpdatedAt = current.syncedUpdatedAt,
            syncBlocked = false
        )
        persist(context)
        publish()
    }

    @Synchronized
    private fun findById(id: String): LogbookEntry? = entries.firstOrNull { it.id == id }

    /** Outcome of the push phase of [syncNow]: [aborted] means the
     * account changed mid-cycle and the caller must end the cycle
     * immediately (the phase already settled the visible state). */
    private data class PushOutcome(val authFailed: Boolean, val aborted: Boolean)

    /** N9: push phase of [syncNow], extracted verbatim — same order,
     * same guards, same per-entry semantics. */
    private suspend fun pushPending(
        context: Context,
        user: com.google.firebase.auth.FirebaseUser,
        syncUid: String
    ): PushOutcome {
        var authFailed = false
            // ---------- الدفع ----------
            // الأقبار مستثناة من حظر الحجم: حذف إدخال محظور يجب أن ينتشر دائمًا (N3).
            val pendingSnapshot = synchronized(this) { entries.filter { it.isPendingSync() && (!it.syncBlocked || it.deleted) }.sortedBy { it.updatedAt } }
            for (entry in pendingSnapshot) {
                if (synchronized(this) { ownerUid } != syncUid) {
                    _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
                    return PushOutcome(authFailed = authFailed, aborted = true)
                }
                // حارس حجم محلي قبل الشبكة: فوق حد الخادم (20KB بايتات UTF-8)
                // يُحظر الرفع ويُعلَّم الإدخال بدل بقائه معلّقًا للأبد بصمت.
                if (!entry.deleted) {
                    val bytes = entry.toDataJson().toString().toByteArray(Charsets.UTF_8).size
                    if (bytes > MAX_ENTRY_BYTES) {
                        synchronized(this) {
                            val idx = entries.indexOfFirst { it.id == entry.id }
                            if (idx >= 0 && entries[idx].updatedAt == entry.updatedAt) {
                                entries[idx] = entries[idx].copy(syncBlocked = true)
                                persist(context)
                                publish()
                            }
                        }
                        continue
                    }
                }
                val body = JSONObject().apply {
                    put("id", entry.id)
                    put("updatedAt", entry.updatedAt)
                    if (entry.deleted) put("deleted", true) else put("data", entry.toDataJson())
                }
                val res = WorkerActivationApi.postToWorker(user, "/v1/logbook", body)
                if (res.code == HTTP_UNAUTHORIZED || res.code == -1) { authFailed = true; break }
                if (res.code == HTTP_PAYLOAD_TOO_LARGE) {
                    // الخادم رفض الحجم رغم الحارس المحلي (سباق تحرير): حظر موثّق.
                    synchronized(this) {
                        val idx = entries.indexOfFirst { it.id == entry.id }
                        if (idx >= 0 && entries[idx].updatedAt == entry.updatedAt) {
                            entries[idx] = entries[idx].copy(syncBlocked = true)
                            persist(context)
                            publish()
                        }
                    }
                    continue
                }
                if (res.code != HTTP_OK) continue // شبكة/خادم: يبقى معلّقًا لدورة قادمة
                val ok = try { JSONObject(res.body ?: "").optBoolean("ok", false) } catch (_: Exception) { false }
                if (!ok) continue
                val applied = try { JSONObject(res.body ?: "").optBoolean("applied", true) } catch (_: Exception) { true }
                synchronized(this) {
                    // إقرار دفع بعد await: بلا مالك الدورة لا يُكتب شيء بمخزن غيره.
                    val current = if (ownerUid == syncUid) findById(entry.id) else null
                    if (current != null && current.updatedAt == entry.updatedAt) {
                        if (applied && entry.deleted) {
                            entries.removeAll { it.id == entry.id } // الحذف تأكد: يُزال القبر
                        } else {
                            // applied: صار متزامنًا. !applied: خسر تعارض LWW — نعلّمه
                            // مدفوعًا حتى لا يدور للأبد، والجلب أدناه يفرض نسخة الخادم.
                            val idx = entries.indexOfFirst { it.id == entry.id }
                            if (idx >= 0) entries[idx] = current.copy(syncedUpdatedAt = entry.updatedAt)
                        }
                        persist(context)
                    }
                }
            }

        return PushOutcome(authFailed = authFailed, aborted = false)
    }

    /** Outcome of the pull phase of [syncNow] — see [PushOutcome]. */
    private data class PullOutcome(val authFailed: Boolean, val aborted: Boolean)

    /** N9: pull phase of [syncNow], extracted verbatim. [authFailedIn]
     * carries the push phase's auth verdict in; the merged verdict is
     * returned. */
    private suspend fun pullDelta(
        context: Context,
        user: com.google.firebase.auth.FirebaseUser,
        syncUid: String,
        authFailedIn: Boolean
    ): PullOutcome {
        var authFailed = authFailedIn
        // ---------- الجلب التفاضلي ----------
        // حدّ مقبول وموثّق (مراجعة مستقلة): الجلب بـupdated_at > since
        // صارمًا؛ إدخالات تتشارك نفس الميلي-ثانية القصوى بما يتجاوز صفحة
        // 200 نظريًا قد تتخطّى — عمليًا طوابع العميل ميلي-ثانية حقيقية
        // والدمج بالمعرّف idempotent، فتُركت الفجوة موثقة لا مُصلَحة
        // بمؤشر مركّب. وسقف العلامة بـ«الآن» يمنع طابعًا مستقبليًا منحرفًا
        // من تجميد الجلب كله.
        if (!authFailed && synchronized(this) { ownerUid } == syncUid) {
            var loops = 0
            while (loops < MAX_SYNC_LOOPS) {
                loops++
                if (synchronized(this) { ownerUid } != syncUid) {
                    _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
                    return PullOutcome(authFailed = authFailed, aborted = true)
                }
                val since = synchronized(this) { lastPullMs }
                val res = WorkerActivationApi.getFromWorker(user, "/v1/logbook?since=$since&limit=200")
                if (res.code == HTTP_UNAUTHORIZED || res.code == -1) { authFailed = true; break }
                if (res.code != HTTP_OK) break
                val root = try { JSONObject(res.body ?: "") } catch (_: Exception) { break }
                if (!root.optBoolean("ok", false)) break
                val arr = root.optJSONArray("entries") ?: break
                var mergeAborted = false
                synchronized(this) {
                    // إعادة فحص المالك داخل كتلة الدمج نفسها: تبديل حساب
                    // أثناء انتظار GET لا يدمج شيئًا بمخزن غير صاحبه (N1).
                    if (ownerUid != syncUid) { mergeAborted = true }
                    else for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val id = item.optString("id", "")
                        if (id.isBlank()) continue
                        val remoteUpdated = item.optLong("updatedAt", 0L)
                        if (remoteUpdated > lastPullMs) {
                            lastPullMs = minOf(remoteUpdated, System.currentTimeMillis())
                        }
                        val remoteDeleted = item.optBoolean("deleted", false)
                        val local = findById(id)
                        if (remoteDeleted) {
                            // قبر وارد: يزيل المحلي ما لم يحمل تعديلًا أحدث منه.
                            if (local != null && local.updatedAt <= remoteUpdated) {
                                entries.removeAll { it.id == id }
                            }
                            continue
                        }
                        val data = item.optJSONObject("data") ?: continue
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
                    if (!mergeAborted) {
                        persist(context)
                        publish()
                    }
                }
                if (mergeAborted) {
                    _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.IDLE)
                    return PullOutcome(authFailed = authFailed, aborted = true)
                }
                if (arr.length() < PAGE_SIZE_LIMIT) break
            }
        }

        return PullOutcome(authFailed = authFailed, aborted = false)
    }

    /**
     * دورة مزامنة كاملة: دفع المعلّق ثم جلب التفاضلي منذ آخر جلب.
     * لا ترمي أبدًا؛ نتيجتها تُقرأ من [syncInfo].
     */
    suspend fun syncNow(context: Context) {
        // انتظار لا تخطٍّ: دورة سابقة ما زالت جارية تُنتظر حتى تنتهي/تجهض
        // (فحص المالك يجهض القديمة بسرعة)، وإلا قد تُترك مزامنة الحساب
        // الجديد بلا أي محاولة حتى محفّز لاحق (مراجعة مستقلة).
        syncMutex.lock()
        try {
            // التقاط المستخدم بعد حوز القفل لا قبله: دورة أُطلقت لحساب ثم
            // عُلّقت بانتظار دورة أقدم يجب أن تعمل لحساب لحظة بدئها الفعلي
            // لا لحساب لحظة إطلاقها — وإلا أعادت تفعيل مخزن السابق على
            // شاشة اللاحق (عرض عابر بلا خلط بيانات — أغلقته المراجعة).
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null) {
                _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.AUTH_ERROR)
                return
            }
            switchAccount(context, user.uid)
            // مالك هذه الدورة: أي تبديل حساب أثناء الانتظار على الشبكة يوقف
            // الدورة قبل أن تدمج/تحفظ بمخزن غير صاحبها (إصلاح سباق مراجعة مستقلة).
            val syncUid = user.uid
            _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.SYNCING)

            val pushOutcome = pushPending(context, user, syncUid)
            if (pushOutcome.aborted) return
            val authFailed0 = pushOutcome.authFailed

            val pullOutcome = pullDelta(context, user, syncUid, authFailed0)
            if (pullOutcome.aborted) return
            val authFailed = pullOutcome.authFailed

            synchronized(this) { publish() }
            _syncInfo.value = _syncInfo.value.copy(
                // نجاح الدورة يُخرج الحالة من SYNCING صراحة (كانت تبقى عالقة
                // على «جارٍ المزامنة» لأن refreshPendingInfo يحفظها لاصقة).
                state = if (authFailed) LogbookSyncState.AUTH_ERROR else LogbookSyncState.IDLE,
                lastSyncAt = if (authFailed) _syncInfo.value.lastSyncAt else System.currentTimeMillis()
            )
            refreshPendingInfo()
            if (authFailed) _syncInfo.value = _syncInfo.value.copy(state = LogbookSyncState.AUTH_ERROR)
        } finally {
            syncMutex.unlock()
        }
    }
}
