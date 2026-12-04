package sy.medpro.watani.ui.logbook

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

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

    internal const val HTTP_OK = 200
    internal const val HTTP_UNAUTHORIZED = 401
    internal const val HTTP_PAYLOAD_TOO_LARGE = 413
    internal const val PAGE_SIZE_LIMIT = 200
    internal const val MAX_SYNC_LOOPS = 10
    internal const val MAX_ENTRY_BYTES = 20480

    internal const val PREF_BASE = "watani_logbook"
    internal const val KEY_ENTRIES = "entries_json"
    internal const val KEY_LAST_PULL = "last_pull_ms"

    internal var ownerUid: String? = null
    private var loaded = false
    internal val entries = mutableListOf<LogbookEntry>()
    internal var lastPullMs: Long = 0L

    internal val entriesFlowBacking = MutableStateFlow<List<LogbookEntry>>(emptyList())
    val entriesFlow: StateFlow<List<LogbookEntry>> = entriesFlowBacking.asStateFlow()

    internal val syncInfoBacking = MutableStateFlow(LogbookSyncInfo())
    val syncInfo: StateFlow<LogbookSyncInfo> = syncInfoBacking.asStateFlow()

    private val syncMutex = Mutex()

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
        val target = entries.firstOrNull { it.id == id }
        // حارس محتوى بنفس المستودع (لا اعتماد على فحص المستدعي): إدخال يحمل
        // أي محتوى لا يُرمى أبدًا بهذا المسار — حذفه قرار صريح بقبر.
        if (target != null && target.syncedUpdatedAt == 0L && !target.hasContent()) {
            entries.removeAll { it.id == id }
            persist(context)
            publish()
        }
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
        val current = entries.getOrNull(idx)
        // قبر قائم لا يُحيى بتفريغ مسودة أبدًا.
        val unchanged = current != null &&
            current.toDataJson().toString() == draft.toDataJson().toString() &&
            current.deleted == draft.deleted
        if (current != null && !current.deleted && !unchanged) {
            entries[idx] = draft.copy(
                updatedAt = maxOf(System.currentTimeMillis(), current.updatedAt + 1),
                syncedUpdatedAt = current.syncedUpdatedAt,
                syncBlocked = false
            )
            persist(context)
            publish()
        }
    }

    @Synchronized
    internal fun findById(id: String): LogbookEntry? = entries.firstOrNull { it.id == id }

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
                syncInfoBacking.value = syncInfoBacking.value.copy(state = LogbookSyncState.AUTH_ERROR)
            } else {
                // The cycle itself (switchAccount for this user,
                // push, pull, settle) lives in LogbookSync.kt.
                runSyncCycle(context, user)
            }
        } finally {
            syncMutex.unlock()
        }
    }
}
