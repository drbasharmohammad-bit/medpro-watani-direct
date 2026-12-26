@file:Suppress("LongMethod", "TooManyFunctions", "ComplexCondition", "ReturnCount", "LoopWithTooManyJumpStatements")

package sy.medpro.watani.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.notify.FocusSessionService
import sy.medpro.watani.notify.StudyNotifications
import java.time.LocalDate

private const val CLASSIC_FOCUS_MINUTES = 25
private const val CLASSIC_BREAK_MINUTES = 5
private const val DEEP_FOCUS_MINUTES = 50
private const val DEEP_BREAK_MINUTES = 10
private const val FOCUS_SECONDS_PER_MINUTE = 60

/** أنماط جلسة التركيز (بناء 1.2.23): كلاسيك 25/5، عميق 50/10، ومخصص. */
enum class FocusMode(val focusMin: Int, val breakMin: Int) {
    CLASSIC(CLASSIC_FOCUS_MINUTES, CLASSIC_BREAK_MINUTES),
    DEEP(DEEP_FOCUS_MINUTES, DEEP_BREAK_MINUTES),
    CUSTOM(CLASSIC_FOCUS_MINUTES, CLASSIC_BREAK_MINUTES)
}

enum class FocusPhase { FOCUS, BREAK }

enum class FocusEvent { NONE, FOCUS_DONE, BREAK_DONE }

/**
 * One saved study session (owner order 2026-12-13): WHAT was
 * studied (subject + optional section/topic) and HOW LONG, kept
 * honestly on the student's device — never just «درس».
 */
data class FocusSessionRecord(
    val endedAtMs: Long,
    val subject: String,
    val section: String?,
    val minutes: Int,
    val plannedMinutes: Int,
    val completed: Boolean
)

/** Pure JSON codec for the saved session history (unit-tested
 * save/restore round-trip; newest first, capped). */
object FocusHistoryCodec {
    const val MAX_RECORDS = 200

    fun encode(records: List<FocusSessionRecord>): String {
        val array = JSONArray()
        records.take(MAX_RECORDS).forEach { r ->
            array.put(
                JSONObject()
                    .put("endedAtMs", r.endedAtMs)
                    .put("subject", r.subject)
                    .put("section", r.section ?: JSONObject.NULL)
                    .put("minutes", r.minutes)
                    .put("plannedMinutes", r.plannedMinutes)
                    .put("completed", r.completed)
            )
        }
        return array.toString()
    }

    fun decode(json: String?): List<FocusSessionRecord> {
        if (json.isNullOrBlank()) return emptyList()
        val out = mutableListOf<FocusSessionRecord>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val minutes = o.optInt("minutes", 0)
                if (minutes <= 0) continue
                out.add(
                    FocusSessionRecord(
                        endedAtMs = o.optLong("endedAtMs", 0L),
                        subject = o.optString("subject", "دراسة عامة")
                            .takeIf { it.isNotBlank() } ?: "دراسة عامة",
                        section = if (o.isNull("section")) null
                        else o.optString("section", "").takeIf { it.isNotBlank() },
                        minutes = minutes,
                        plannedMinutes = o.optInt("plannedMinutes", minutes),
                        completed = o.optBoolean("completed", false)
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out.take(MAX_RECORDS)
    }

    /** Prepend a finished session, newest first, capped. */
    fun prepend(
        records: List<FocusSessionRecord>,
        record: FocusSessionRecord
    ): List<FocusSessionRecord> =
        (listOf(record) + records).take(MAX_RECORDS)
}

/** حالة محرك مؤقت التركيز المشترك الوحيد بالتطبيق. */
data class FocusTimerState(
    val mode: FocusMode = FocusMode.CLASSIC,
    val phase: FocusPhase = FocusPhase.FOCUS,
    val timeLeftSec: Int = FocusTimerEngine.FULL_SESSION_SEC,
    val phaseTotalSec: Int = FocusTimerEngine.FULL_SESSION_SEC,
    val isRunning: Boolean = false,
    /** مادة الجلسة الحالية/الأخيرة كما اختارها الطالب عند البدء. */
    val subject: String? = null,
    /** قسم/موضوع الجلسة الحالية كما كتبه الطالب (اختياري). */
    val section: String? = null,
    /** تاريخ الجلسات المحفوظ على الجهاز، الأحدث أولاً. */
    val history: List<FocusSessionRecord> = emptyList(),
    val sessionsToday: Int = 0,
    /** دقائق التركيز المنجزة اليوم / آخر 7 أيام (من سجل المحرك). */
    val minutesToday: Int = 0,
    val minutesWeek: Int = 0,
    /** دقائق اليوم موزعة على المواد (لإحصاء الشاشة الخفيف). */
    val subjectMinutesToday: Map<String, Int> = emptyMap(),
    val keepScreenOn: Boolean = false,
    val customFocusMin: Int = 40,
    val customBreakMin: Int = 8,
    /** آخر حدث اكتمال (لتعرض الشاشة سطرها الختامي) + وقته. */
    val lastEvent: FocusEvent = FocusEvent.NONE,
    val lastEventAt: Long = 0L
) {
    val isIdle: Boolean
        get() = !isRunning && phase == FocusPhase.FOCUS && timeLeftSec == phaseTotalSec
}

/** تجميع إحصاءات التركيز (منطق صافٍ — يُختبر وحدويًا). */
object FocusStatsMath {

    private const val WEEK_LAST_OFFSET = 6

    /** مجموع دقائق آخر 7 أيام شاملاً اليوم، من خريطة yyyy-MM-dd ← دقائق. */
    fun weekTotal(minutesByDate: Map<String, Int>, today: LocalDate): Int {
        var total = 0
        for (offset in 0..WEEK_LAST_OFFSET) {
            total += minutesByDate[today.minusDays(offset.toLong()).toString()] ?: 0
        }
        return total
    }

    /** إسقاط الأيام الأقدم من نافذة الأسبوع من الخريطة قبل الحفظ. */
    fun pruned(minutesByDate: Map<String, Int>, today: LocalDate): Map<String, Int> {
        val keep = (0..WEEK_LAST_OFFSET).map { today.minusDays(it.toLong()).toString() }.toSet()
        return minutesByDate.filterKeys { it in keep }
    }

    /** تحليل خريطة الدقائق المحفوظة (JSON) — نُقلت من المحرك بلا تغيير. */
    fun parseMinutesMap(json: String?): MutableMap<String, Int> {
        val out = mutableMapOf<String, Int>()
        if (json.isNullOrBlank()) return out
        try {
            val obj = JSONObject(json)
            obj.keys().forEach { k -> out[k] = obj.optInt(k, 0) }
        } catch (_: Exception) {
        }
        return out
    }

    /** تحليل خريطة دقائق المواد المحفوظة ليوم [today] فقط. */
    fun parseSubjectMap(json: String?, today: String): MutableMap<String, Int> {
        val out = mutableMapOf<String, Int>()
        try {
            val root = JSONObject(json ?: "")
            val map = if (root.optString("date", "") == today) root.optJSONObject("subjects") else null
            if (map != null) {
                map.keys().forEach { k -> out[k] = map.optInt(k, 0) }
            }
        } catch (_: Exception) {
        }
        return out
    }
}

/**
 * محرك مؤقت التركيز (بومودورو) — مصدر الحقيقة الوحيد لحالة المؤقت.
 *
 * الحالة كانت تعيش بـremember محلية داخل FocusTimerScreen فتضيع عند
 * مغادرة الشاشة ولا تراها الرئيسية. الآن تعيش هنا بـStateFlow واحد،
 * وحلقة العدّ الوحيدة بالتطبيق هنا أيضًا — ممنوع أي منطق عدّ ثانٍ
 * بأي شاشة.
 *
 * ترقية 1.2.23: أنماط (كلاسيك/عميق/مخصص)، مرحلتا تركيز واستراحة،
 * وسم مادة عند بدء الجلسة تُسجَّل الجلسة لها، وإحصاءات دقائق محفوظة
 * (اليوم + آخر 7 أيام + توزيع اليوم على المواد). اكتمال التركيز
 * ينشر إشعار نظام عبر StudyNotifications (ضمن إذن الإشعارات) ويرفع
 * حدث FOCUS_DONE لشاشة التركيز. الجلسات المكتملة اليوم تُحفظ
 * بـSharedPreferences وتتصفّر عند تغيّر اليوم كما كانت.
 */
object FocusTimerEngine {
    const val FULL_SESSION_SEC = 25 * 60

    private const val DEFAULT_CUSTOM_FOCUS_MIN = 40
    private const val DEFAULT_CUSTOM_BREAK_MIN = 8
    private const val CUSTOM_FOCUS_MIN_MINUTES = 5
    private const val CUSTOM_FOCUS_MAX_MINUTES = 180
    private const val CUSTOM_BREAK_MAX_MINUTES = 60

    private const val PREFS_NAME = "watani_focus_timer"
    private const val KEY_SESSIONS_DATE = "sessions_date"
    private const val KEY_SESSIONS_COUNT = "sessions_count"
    private const val KEY_MINUTES_JSON = "minutes_by_date_json"
    private const val KEY_SUBJECTS_JSON = "subject_minutes_json"
    private const val KEY_MODE = "mode"
    private const val KEY_CUSTOM_FOCUS = "custom_focus_min"
    private const val KEY_CUSTOM_BREAK = "custom_break_min"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_LAST_SUBJECT = "last_subject"
    private const val KEY_LAST_SECTION = "last_section"
    private const val KEY_HISTORY_JSON = "session_history_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var appContext: Context? = null
    private var loadedDate: String? = null
    private var minutesByDate: MutableMap<String, Int> = mutableMapOf()
    private var subjectMinutesToday: MutableMap<String, Int> = mutableMapOf()

    private val _state = MutableStateFlow(FocusTimerState())
    val state: StateFlow<FocusTimerState> = _state.asStateFlow()

    private val ticker = FocusTicker(scope, _state, this) { current -> onPhaseCompleteLocked(current) }

    /** تُستدعى من أي قارئ للحالة: تحمل إعدادات المؤقت وإحصاءات اليوم
     * (وتُصفّر عدّادات اليوم عند تغيّره) مرة واحدة لكل يوم. */
    @Synchronized
    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val today = todayString()
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val mode = try {
            FocusMode.valueOf(prefs.getString(KEY_MODE, FocusMode.CLASSIC.name) ?: FocusMode.CLASSIC.name)
        } catch (_: Exception) {
            FocusMode.CLASSIC
        }
        val customFocus = prefs.getInt(KEY_CUSTOM_FOCUS, DEFAULT_CUSTOM_FOCUS_MIN)
            .coerceIn(CUSTOM_FOCUS_MIN_MINUTES, CUSTOM_FOCUS_MAX_MINUTES)
        val customBreak = prefs.getInt(KEY_CUSTOM_BREAK, DEFAULT_CUSTOM_BREAK_MIN)
            .coerceIn(1, CUSTOM_BREAK_MAX_MINUTES)
        val keepOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        val lastSubject = prefs.getString(KEY_LAST_SUBJECT, null)
        val lastSection = prefs.getString(KEY_LAST_SECTION, null)
        val history = FocusHistoryCodec.decode(prefs.getString(KEY_HISTORY_JSON, null))

        if (loadedDate != today) {
            val storedDate = prefs.getString(KEY_SESSIONS_DATE, null)
            val sessions = if (storedDate == today) prefs.getInt(KEY_SESSIONS_COUNT, 0) else 0
            if (storedDate != today) {
                prefs.edit().putString(KEY_SESSIONS_DATE, today).putInt(KEY_SESSIONS_COUNT, 0).apply()
            }
            minutesByDate = FocusStatsMath.parseMinutesMap(prefs.getString(KEY_MINUTES_JSON, null))
            subjectMinutesToday = FocusStatsMath.parseSubjectMap(prefs.getString(KEY_SUBJECTS_JSON, null), today)
            loadedDate = today
            _state.value = freshDayState(
                _state.value,
                FocusInitSettings(mode, customFocus, customBreak, keepOn, lastSubject, lastSection, history),
                FocusDayData(sessions, minutesByDate, subjectMinutesToday, today)
            )
        } else {
            // نفس اليوم: حدّث الإعدادات الخفيفة فقط إن تغيّرت من شاشة أخرى.
            val current = _state.value
            if (current.mode != mode || current.keepScreenOn != keepOn ||
                (current.history.isEmpty() && history.isNotEmpty())
            ) {
                _state.value = current.copy(
                    mode = mode,
                    keepScreenOn = keepOn,
                    history = if (current.history.isEmpty()) history else current.history
                )
            }
        }
    }

    // -----------------------------------------------------------------
    // إعدادات النمط
    // -----------------------------------------------------------------

    @Synchronized
    fun setMode(context: Context, mode: FocusMode) {
        init(context)
        val current = _state.value
        if (current.isRunning || current.mode == mode) return
        val total = focusSec(mode, current.customFocusMin)
        _state.value = current.copy(
            mode = mode,
            phase = FocusPhase.FOCUS,
            timeLeftSec = total,
            phaseTotalSec = total,
            isRunning = false
        )
        appContext?.let { ctx -> persistFocusSettings(ctx, _state.value) }
    }

    @Synchronized
    fun setCustomDurations(context: Context, focusMin: Int, breakMin: Int) {
        init(context)
        val current = _state.value
        if (current.isRunning) return
        val f = focusMin.coerceIn(CUSTOM_FOCUS_MIN_MINUTES, CUSTOM_FOCUS_MAX_MINUTES)
        val b = breakMin.coerceIn(1, CUSTOM_BREAK_MAX_MINUTES)
        val updated = current.copy(customFocusMin = f, customBreakMin = b)
        _state.value = if (updated.mode == FocusMode.CUSTOM && updated.phase == FocusPhase.FOCUS) {
            val total = f * FOCUS_SECONDS_PER_MINUTE
            updated.copy(timeLeftSec = total, phaseTotalSec = total)
        } else updated
        appContext?.let { ctx -> persistFocusSettings(ctx, _state.value) }
    }

    @Synchronized
    fun setKeepScreenOn(context: Context, on: Boolean) {
        init(context)
        _state.value = _state.value.copy(keepScreenOn = on)
        appContext?.let { ctx -> persistFocusSettings(ctx, _state.value) }
    }

    // -----------------------------------------------------------------
    // التحكم بالجلسة
    // -----------------------------------------------------------------

    /** بدء جلسة تركيز جديدة بمادة مختارة (من الشاشة الغامرة). */
    @Synchronized
    fun startSession(context: Context, subject: String?, section: String? = null) {
        init(context)
        val current = _state.value
        if (current.isRunning) return
        val total = focusSec(current.mode, current.customFocusMin)
        _state.value = current.copy(
            phase = FocusPhase.FOCUS,
            timeLeftSec = total,
            phaseTotalSec = total,
            isRunning = true,
            subject = subject?.takeIf { it.isNotBlank() } ?: current.subject,
            section = section?.trim()?.takeIf { it.isNotEmpty() },
            lastEvent = FocusEvent.NONE
        )
        appContext?.let { ctx -> persistFocusSettings(ctx, _state.value) }
        ticker.start()
        // بوابة الأدوات (1.2.54): بدء جلسة تركيز = استخدام مكتمل
        // للمؤقت (بأمر الدكتور: الجلسة المبدوءة تُحتسب).
        ToolUsageStore.recordUse(context, "focus_timer")
        // شريط القفل الحي (1.2.30): جلسة بدأت ⇒ الخدمة الأمامية تلحقها إن فعّلها الطالب.
        FocusSessionService.sync(context)
    }

    /** بدء/إيقاف مؤقت — نقطة الدخول الوحيدة لتشغيل العدّ وإيقافه. */
    @Synchronized
    fun toggle(context: Context) {
        init(context)
        val current = _state.value
        if (current.isRunning) {
            ticker.cancel()
            _state.value = current.copy(isRunning = false)
        } else {
            if (current.timeLeftSec <= 0) {
                val total = focusSec(current.mode, current.customFocusMin)
                _state.value = current.copy(
                    phase = FocusPhase.FOCUS, timeLeftSec = total, phaseTotalSec = total
                )
            }
            _state.value = _state.value.copy(isRunning = true)
            ticker.start()
        }
        FocusSessionService.sync(context)
    }

    /**
     * إنهاء نظيف بيد الطالب: دقائق التركيز المنقضية فعلًا (إن بلغت
     * دقيقة) تُسجَّل لليوم ولمادة الجلسة، ثم رجوع لخامل كامل. جلسة
     * منتهية مبكرًا لا تُحتسب «جلسة مكتملة» بعدّاد الجلسات.
     */
    @Synchronized
    fun finishSession(context: Context) {
        init(context)
        val current = _state.value
        ticker.cancel()
        if (current.phase == FocusPhase.FOCUS) {
            val elapsedSec = current.phaseTotalSec - current.timeLeftSec
            if (elapsedSec >= FOCUS_SECONDS_PER_MINUTE) {
                val outcome = recordedFocusMinutes(
                    FocusRecordBundle(
                        elapsedSec / FOCUS_SECONDS_PER_MINUTE, current.subject,
                        loadedDate, minutesByDate, subjectMinutesToday, _state.value, appContext
                    )
                )
                minutesByDate = outcome.minutesByDate
                subjectMinutesToday = outcome.subjectMinutesToday
                loadedDate = outcome.loadedDate
                _state.value = outcome.state
                appendHistory(
                    FocusSessionRecord(
                        endedAtMs = System.currentTimeMillis(),
                        subject = current.subject?.takeIf { it.isNotBlank() } ?: "دراسة عامة",
                        section = current.section,
                        minutes = elapsedSec / FOCUS_SECONDS_PER_MINUTE,
                        plannedMinutes = current.phaseTotalSec / FOCUS_SECONDS_PER_MINUTE,
                        completed = false
                    )
                )
            }
        }
        val total = focusSec(current.mode, current.customFocusMin)
        _state.value = _state.value.copy(
            phase = FocusPhase.FOCUS,
            timeLeftSec = total,
            phaseTotalSec = total,
            isRunning = false
        )
        FocusSessionService.sync(context)
    }

    /**
     * إعادة ضبط المؤقت (1.2.82، إصلاح 6): إيقاف والرجوع إلى جلسة
     * كاملة، بلا تسجيل وبلا مساس بعدد جلسات اليوم (السلوك
     * التاريخي لـreset قبل حذفها في 1.2.81 لانعدام زرّ لها —
     * الزر الآن في تحكّم الجلسة الجارية بشاشة التركيز). شريط
     * القفل الحي يُزامَن فيُمحى معها.
     */
    @Synchronized
    fun resetSession(context: Context) {
        init(context)
        ticker.cancel()
        _state.value = resetTimerState(_state.value)
        FocusSessionService.sync(context)
    }

    /** تخطي الاستراحة الجارية والعودة لخامل. */
    @Synchronized
    fun skipBreak(context: Context) {
        init(context)
        val current = _state.value
        if (current.phase != FocusPhase.BREAK) return
        ticker.cancel()
        val total = focusSec(current.mode, current.customFocusMin)
        _state.value = current.copy(
            phase = FocusPhase.FOCUS,
            timeLeftSec = total,
            phaseTotalSec = total,
            isRunning = false
        )
        FocusSessionService.sync(context)
    }

    /** حفظ جلسة منتهية في التاريخ المحفوظ (مادة/قسم/دقائق). */
    private fun appendHistory(record: FocusSessionRecord) {
        val updated = FocusHistoryCodec.prepend(_state.value.history, record)
        _state.value = _state.value.copy(history = updated)
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_HISTORY_JSON, FocusHistoryCodec.encode(updated))
            ?.apply()
    }

    /** انتقال المرحلة عند بلوغ الصفر (يُستدعى داخل القفل). */
    private fun onPhaseCompleteLocked(current: FocusTimerState) {
        val ctx = appContext
        val now = System.currentTimeMillis()
        when (current.phase) {
            FocusPhase.FOCUS -> {
                val focusMinutes = current.phaseTotalSec / FOCUS_SECONDS_PER_MINUTE
                val outcome = recordedFocusMinutes(
                    FocusRecordBundle(
                        focusMinutes, current.subject,
                        loadedDate, minutesByDate, subjectMinutesToday, _state.value, appContext
                    )
                )
                minutesByDate = outcome.minutesByDate
                subjectMinutesToday = outcome.subjectMinutesToday
                loadedDate = outcome.loadedDate
                _state.value = outcome.state
                val nextSessions = _state.value.sessionsToday + 1
                val breakTotal = breakSec(current.mode, current.customBreakMin)
                _state.value = _state.value.copy(
                    sessionsToday = nextSessions,
                    phase = FocusPhase.BREAK,
                    timeLeftSec = breakTotal,
                    phaseTotalSec = breakTotal,
                    isRunning = true,
                    lastEvent = FocusEvent.FOCUS_DONE,
                    lastEventAt = now
                )
                appendHistory(
                    FocusSessionRecord(
                        endedAtMs = now,
                        subject = current.subject?.takeIf { it.isNotBlank() } ?: "دراسة عامة",
                        section = current.section,
                        minutes = focusMinutes,
                        plannedMinutes = focusMinutes,
                        completed = true
                    )
                )
                appContext?.let { ctx -> minutesByDate = persistFocusStats(ctx, minutesByDate, subjectMinutesToday, _state.value.sessionsToday) }
                if (ctx != null) {
                    StudyNotifications.postFocusDone(ctx, current.subject)
                    // جلسة اكتملت ⇒ أرقام الهدف/العدّاد تغيّرت: حدّث بطاقة القفل الدائمة.
                    StudyNotifications.refreshCountdownCard(ctx)
                    FocusSessionService.sync(ctx)
                }
            }
            FocusPhase.BREAK -> {
                val total = focusSec(current.mode, current.customFocusMin)
                _state.value = current.copy(
                    phase = FocusPhase.FOCUS,
                    timeLeftSec = total,
                    phaseTotalSec = total,
                    isRunning = false,
                    lastEvent = FocusEvent.BREAK_DONE,
                    lastEventAt = now
                )
                if (ctx != null) {
                    StudyNotifications.postBreakDone(ctx)
                    FocusSessionService.sync(ctx)
                }
            }
        }
    }
}

private fun todayString(): String = LocalDate.now().toString()

private fun focusSec(mode: FocusMode, customFocusMin: Int): Int =
    (if (mode == FocusMode.CUSTOM) customFocusMin else mode.focusMin) * FOCUS_SECONDS_PER_MINUTE

/** حالة المؤقت بعد إعادة الضبط (1.2.82، إصلاح 6 — منطق صافٍ
 * يُختبر وحدويًا): جلسة تركيز كاملة خاملة بالنمط الحالي،
 * بلا تسجيل وبلا مساس بعدد الجلسات أو دقائق اليوم. */
internal fun resetTimerState(current: FocusTimerState): FocusTimerState {
    val total = focusSec(current.mode, current.customFocusMin)
    return current.copy(
        phase = FocusPhase.FOCUS,
        timeLeftSec = total,
        phaseTotalSec = total,
        isRunning = false,
        lastEvent = FocusEvent.NONE,
        lastEventAt = 0L
    )
}

private fun breakSec(mode: FocusMode, customBreakMin: Int): Int =
    (if (mode == FocusMode.CUSTOM) customBreakMin else mode.breakMin) * FOCUS_SECONDS_PER_MINUTE

/** ما يحمله تسجيل دقائق التركيز من حالة المحرك (حزمة واحدة). */
internal data class FocusRecordBundle(
    val minutes: Int,
    val subject: String?,
    val loadedDate: String?,
    val minutesByDate: MutableMap<String, Int>,
    val subjectMinutesToday: MutableMap<String, Int>,
    val state: FocusTimerState,
    val context: Context?
)

/** نتيجة تسجيل الدقائق: الخرائط والتاريخ والحالة بعد التسجيل. */
internal data class FocusRecordOutcome(
    val minutesByDate: MutableMap<String, Int>,
    val subjectMinutesToday: MutableMap<String, Int>,
    val loadedDate: String?,
    val state: FocusTimerState
)

/** تسجيل دقائق تركيز منجزة: لليوم، ولأسبوعه، ولمادة الجلسة
 * (نُقلت من المحرك بنفس الترتيب والمنطق؛ صفر أو أقل = لا شيء). */
private fun recordedFocusMinutes(input: FocusRecordBundle): FocusRecordOutcome {
    if (input.minutes <= 0) {
        return FocusRecordOutcome(input.minutesByDate, input.subjectMinutesToday, input.loadedDate, input.state)
    }
    var minutesByDate = input.minutesByDate
    var subjectMinutesToday = input.subjectMinutesToday
    var loadedDate = input.loadedDate
    var state = input.state
    val today = todayString()
    if (loadedDate != today) {
        // عبرنا منتصف الليل أثناء الجلسة: ابدأ يومًا جديدًا نظيفًا.
        minutesByDate = FocusStatsMath.pruned(minutesByDate, LocalDate.now()).toMutableMap()
        subjectMinutesToday = mutableMapOf()
        loadedDate = today
        state = state.copy(sessionsToday = 0)
    }
    minutesByDate[today] = (minutesByDate[today] ?: 0) + input.minutes
    val label = input.subject?.takeIf { it.isNotBlank() } ?: "دراسة عامة"
    subjectMinutesToday[label] = (subjectMinutesToday[label] ?: 0) + input.minutes
    state = state.copy(
        minutesToday = minutesByDate[today] ?: 0,
        minutesWeek = FocusStatsMath.weekTotal(minutesByDate, LocalDate.now()),
        subjectMinutesToday = subjectMinutesToday.toMap()
    )
    val ctx = input.context
    if (ctx != null) {
        minutesByDate = persistFocusStats(ctx, minutesByDate, subjectMinutesToday, state.sessionsToday)
    }
    return FocusRecordOutcome(minutesByDate, subjectMinutesToday, loadedDate, state)
}

/** الإعدادات المحفوظة كما تُقرأ عند init (حزمة واحدة لدالة اليوم الجديد). */
internal data class FocusInitSettings(
    val mode: FocusMode,
    val customFocusMin: Int,
    val customBreakMin: Int,
    val keepScreenOn: Boolean,
    val lastSubject: String?,
    val lastSection: String? = null,
    val history: List<FocusSessionRecord> = emptyList()
)

/** حالة اليوم الجديد عند init: الجلسات/الدقائق المحفوظة تُطوى في
 * الحالة، ومؤقت خامل يتبع النمط المحفوظ؛ جلسة جارية لا تُلمس. */
/** The stored day data freshDayState seeds from (bundle). */
internal data class FocusDayData(
    val sessions: Int,
    val minutesByDate: Map<String, Int>,
    val subjectMinutesToday: Map<String, Int>,
    val today: String
)

private fun freshDayState(
    current: FocusTimerState,
    settings: FocusInitSettings,
    day: FocusDayData
): FocusTimerState {
    val sessions = day.sessions
    val minutesByDate = day.minutesByDate
    val subjectMinutesToday = day.subjectMinutesToday
    val today = day.today
    val focusTotal = focusSec(settings.mode, settings.customFocusMin)
    val idleAtFull = !current.isRunning && current.phase == FocusPhase.FOCUS &&
        current.timeLeftSec == current.phaseTotalSec
    return current.copy(
        mode = settings.mode,
        customFocusMin = settings.customFocusMin,
        customBreakMin = settings.customBreakMin,
        keepScreenOn = settings.keepScreenOn,
        subject = current.subject ?: settings.lastSubject,
        section = current.section ?: settings.lastSection,
        history = if (current.history.isEmpty()) settings.history else current.history,
        sessionsToday = sessions,
        minutesToday = minutesByDate[today] ?: 0,
        minutesWeek = FocusStatsMath.weekTotal(minutesByDate, LocalDate.now()),
        subjectMinutesToday = subjectMinutesToday.toMap(),
        timeLeftSec = if (idleAtFull) focusTotal else current.timeLeftSec,
        phaseTotalSec = if (idleAtFull) focusTotal else current.phaseTotalSec
    )
}

/** حفظ الإحصاءات (نُقلت من المحرك بنفس ترتيب الكتابة)؛ يعيد خريطة
 * الدقائق بعد تقليمها لنافذة الأسبوع. */
private fun persistFocusStats(
    ctx: Context,
    minutesByDate: MutableMap<String, Int>,
    subjectMinutesToday: MutableMap<String, Int>,
    sessionsToday: Int
): MutableMap<String, Int> {
    val today = todayString()
    val pruned = FocusStatsMath.pruned(minutesByDate, LocalDate.now()).toMutableMap()
    val minutesObj = JSONObject()
    pruned.forEach { (k, v) -> minutesObj.put(k, v) }
    val subjectsObj = JSONObject()
    subjectMinutesToday.forEach { (k, v) -> subjectsObj.put(k, v) }
    val subjectRoot = JSONObject().put("date", today).put("subjects", subjectsObj)
    ctx.getSharedPreferences(FOCUS_PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putString("sessions_date", today)
        .putInt("sessions_count", sessionsToday)
        .putString("minutes_by_date_json", minutesObj.toString())
        .putString("subject_minutes_json", subjectRoot.toString())
        .apply()
    return pruned
}

/** حفظ الإعدادات الخفيفة (نُقلت من المحرك بنفس القيم). */
private fun persistFocusSettings(ctx: Context, s: FocusTimerState) {
    ctx.getSharedPreferences(FOCUS_PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putString("mode", s.mode.name)
        .putInt("custom_focus_min", s.customFocusMin)
        .putInt("custom_break_min", s.customBreakMin)
        .putBoolean("keep_screen_on", s.keepScreenOn)
        .putString("last_subject", s.subject)
        .putString("last_section", s.section)
        .apply()
}

private const val FOCUS_PREFS_NAME = "watani_focus_timer"
private const val FOCUS_TICK_MILLIS = 250L
private const val FOCUS_MILLIS_PER_SECOND = 1000L

/** حلقة العدّ الوحيدة للمؤقت: المتبقي محسوب من موعد نهائي
 * على ساعة رتيبة (elapsedRealtime) لا بعدّ نبضات delay، فلا
 * انحراف متراكم عبر جلسة طويلة. الإيقاف المؤقت يلغي الحلقة
 * والاستئناف يبني موعداً جديداً من المتبقي المعروض. بلوغ
 * الصفر يسلَّم لمعالج الانتقال تحت قفل المحرك نفسه، وإن
 * بدأت مرحلة جديدة جارية (الاستراحة) بُني موعدها من متبقيها. */
private class FocusTicker(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FocusTimerState>,
    private val lock: Any,
    private val onPhaseComplete: (FocusTimerState) -> Unit
) {
    private var tickJob: Job? = null

    fun start() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var deadlineMs = SystemClock.elapsedRealtime() +
                state.value.timeLeftSec * FOCUS_MILLIS_PER_SECOND
            while (true) {
                delay(FOCUS_TICK_MILLIS)
                var stopLoop = false
                synchronized(lock) {
                    val current = state.value
                    if (!current.isRunning) {
                        stopLoop = true
                    } else {
                        val left = remainingSecondsUntil(
                            deadlineMs, SystemClock.elapsedRealtime()
                        )
                        if (left > 0) {
                            if (left != current.timeLeftSec) {
                                state.value = current.copy(timeLeftSec = left)
                            }
                        } else {
                            onPhaseComplete(current)
                            val next = state.value
                            stopLoop = !next.isRunning
                            if (!stopLoop) {
                                deadlineMs = SystemClock.elapsedRealtime() +
                                    next.timeLeftSec * FOCUS_MILLIS_PER_SECOND
                            }
                        }
                    }
                }
                if (stopLoop) return@launch
            }
        }
    }

    fun cancel() {
        tickJob?.cancel()
        tickJob = null
    }
}
