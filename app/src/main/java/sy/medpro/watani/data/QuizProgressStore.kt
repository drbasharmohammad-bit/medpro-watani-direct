package sy.medpro.watani.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject

/**
 * Per-quiz answer progress (build 1.2.71, Dr. Morhaf's
 * recommendation) — the persistence [QuizScreen] never had.
 *
 * The investigation behind the build: every bank renders through
 * QuizScreen, whose answers lived only in the composition (and in
 * `rememberSaveable`, which the screen-state navigation discards).
 * Any detour — back to the subject, a concept detour, another
 * screen — zeroed the sitting, which is exactly what the doctor
 * reported («after I press show-explanation everything I did
 * disappears» — the button itself erases nothing; LEAVING does).
 *
 * Shape, following [MistakesBank]: per-account SharedPreferences
 * (`watani_quiz_progress`, suffixed with the account uid), one
 * org.json book, an in-memory cache behind a lock. The book is
 * keyed per QUIZ (source path + subject + title) and, inside a
 * quiz, per QUESTION — by the question's own id (or qid, or a
 * normalized stem hash), NEVER by its presented index, so a
 * shuffled order or a language switch can never rebind an answer
 * to the wrong question.
 *
 * Pure core ([QuizProgressKeys] + [QuizProgressBook]) is
 * unit-tested; the store half is a thin persistence shell.
 *
 * 1.2.75 universal resume: [QuizProgress.lastQuestionKey] is
 * the key (never the index) of the last question the student
 * was looking at — the same identity the answers use, so a
 * shuffled order or a language switch can never misplace it.
 * The screen restores the scroll to that question when the
 * quiz re-opens ([QuizPositionKeys] maps between a question
 * key and its LazyColumn item index: since 1.2.100 the stats
 * strip is fixed chrome above the list, so item 0 IS the
 * first question and index == display position).
 */
data class QuizProgress(
    val answers: Map<String, Int> = emptyMap(),
    val ruledOut: Map<String, Set<Int>> = emptyMap(),
    val updatedAt: Long = 0L,
    val lastQuestionKey: String? = null,
    // 1.2.114: أزمنة حلّ الأسئلة المجابة (ثوانٍ، بمفتاح السؤال
    // نفسه) ووقت الجلسة المتراكم والأزمنة الجزئية لغير المجاب —
    // كانت الأزمنة تضيع عند مغادرة الشاشة فيرجع المتوسط من الصفر.
    val questionTimes: Map<String, Int> = emptyMap(),
    val questionPartialTimes: Map<String, Int> = emptyMap(),
    val sessionSeconds: Int = 0
)

/**
 * The scroll position of a quiz, in question-key terms.
 * Pure (unit-tested): `displayOrder` is the presented order
 * (original indices), `questionKeys` the per-question keys in
 * ORIGINAL order — the same two lists the screen derives.
 */
object QuizPositionKeys {

    /** The LazyColumn item index of a question key, or -1 when
     * the key is null or no longer in this quiz (a question
     * removed by a bank update: the screen then stays at the
     * top instead of jumping to a stranger). */
    fun listIndexForQuestionKey(
        displayOrder: List<Int>,
        questionKeys: List<String>,
        questionKey: String?
    ): Int {
        val originalIndex = if (questionKey.isNullOrBlank()) {
            -1
        } else {
            questionKeys.indexOf(questionKey)
        }
        val displayPosition = if (originalIndex < 0) {
            -1
        } else {
            displayOrder.indexOf(originalIndex)
        }
        return displayPosition
    }

    /** The question key at a LazyColumn item index, or null for
     * anything out of range. */
    fun questionKeyForListIndex(
        displayOrder: List<Int>,
        questionKeys: List<String>,
        listIndex: Int
    ): String? {
        val displayPosition = listIndex
        if (displayPosition !in displayOrder.indices) return null
        val originalIndex = displayOrder[displayPosition]
        return questionKeys.getOrNull(originalIndex)
    }
}

object QuizProgressKeys {

    /**
     * One quiz's identity: its source path (which bank/file it was
     * opened from), its subject and its title. Two sittings of the
     * same topic share progress; the Arabic and English copies of
     * a bank are DIFFERENT quizzes (different source paths) even
     * though their questions share ids — the student answers each
     * copy separately.
     */
    fun quizKey(sourcePath: String?, subjectName: String?, title: String): String =
        listOf(sourcePath, subjectName, title)
            .joinToString(separator = "|") { it?.trim().orEmpty() }

    /**
     * One question's identity inside a quiz: its own id first
     * (the explanation-key rule — `id` beats `qid`), then a
     * numeric/string qid normalized to plain digits, then the
     * normalized stem hash (the same FNV hash [MistakeKeys] uses).
     */
    fun questionKey(id: String?, qid: Any?, stem: String?): String {
        val cleanId = id?.trim().orEmpty()
        val qidText = when (qid) {
            null -> ""
            is Double -> if (qid % 1.0 == 0.0) qid.toLong().toString() else qid.toString()
            is Float -> if (qid % 1.0f == 0.0f) qid.toLong().toString() else qid.toString()
            is Number -> qid.toString()
            else -> qid.toString().trim()
        }
        return when {
            cleanId.isNotEmpty() -> "id:$cleanId"
            qidText.isNotBlank() -> "id:$qidText"
            else -> "stem:" + MistakeKeys.stemHash(stem ?: "")
        }
    }
}

object QuizProgressBook {

    /** The book stays bounded: a student's whole library of
     * in-progress quizzes is small; anything past the cap is by
     * definition stale and pruned oldest-first on write. */
    const val MAX_QUIZZES = 100

    fun upsert(
        book: Map<String, QuizProgress>,
        quizKey: String,
        progress: QuizProgress
    ): Map<String, QuizProgress> {
        val next = book.toMutableMap()
        next[quizKey] = progress
        if (next.size > MAX_QUIZZES) {
            val oldestFirst = next.entries.sortedBy { it.value.updatedAt }
            val excess = next.size - MAX_QUIZZES
            oldestFirst.take(excess).forEach { next.remove(it.key) }
        }
        return next
    }

    fun remove(book: Map<String, QuizProgress>, quizKey: String): Map<String, QuizProgress> =
        if (quizKey in book) book - quizKey else book

    /**
     * تحديث ملف الدورة لا يمسح إجابات الطالب (2026-12-23):
     * إن حذف التحديث سؤالاً أجاب عنه الطالب، استعادته تتجاهله
     * لأنه غائب عن القائمة الجديدة، ثم كان أول حفظ يستبدل
     * السجل كله فيضيع جوابه نهائياً حتى لو عاد السؤال بتحديث
     * لاحق. الدمج هنا يحفظ إجابات وشطب الأسئلة الغائبة عن
     * القائمة الحالية، والحالة الحالية تفوز للأسئلة الحاضرة
     * (فإلغاء الشطب وزر إعادة التعيين يبقيان نافذين: التعيين
     * يمسح السجل أصلاً قبل أي حفظ جديد).
     */
    fun mergePreservingAbsent(
        stored: QuizProgress?,
        current: QuizProgress,
        presentQuestionKeys: Set<String>
    ): QuizProgress {
        if (stored == null) return current
        val keptAnswers = stored.answers.filterKeys { it !in presentQuestionKeys }
        val keptRuledOut = stored.ruledOut.filterKeys { it !in presentQuestionKeys }
        val keptTimes = stored.questionTimes.filterKeys { it !in presentQuestionKeys }
        val keptPartials = stored.questionPartialTimes.filterKeys { it !in presentQuestionKeys }
        return current.copy(
            answers = keptAnswers + current.answers,
            ruledOut = keptRuledOut + current.ruledOut,
            questionTimes = keptTimes + current.questionTimes,
            questionPartialTimes = keptPartials + current.questionPartialTimes
        )
    }
}

object QuizProgressStore {

    private const val PREF_BASE = "watani_quiz_progress"
    private const val KEY_BOOK_JSON = "book_json"

    private val lock = Any()
    private var cache: MutableMap<String, QuizProgress>? = null
    private var cacheOwner: String? = null

    private fun ownerUid(): String? = try {
        FirebaseAuth.getInstance().currentUser?.uid
    } catch (_: Exception) {
        null
    }

    private fun prefs(context: Context): SharedPreferences {
        val uid = ownerUid()
        val name = if (uid.isNullOrBlank()) PREF_BASE else "${PREF_BASE}_$uid"
        return context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    private fun loadLocked(context: Context): MutableMap<String, QuizProgress> {
        val owner = ownerUid()
        val cached = cache
        if (cached != null && cacheOwner == owner) return cached
        val raw = prefs(context).getString(KEY_BOOK_JSON, null)
        val loaded = if (raw.isNullOrBlank()) mutableMapOf() else parseBook(raw)
        cache = loaded
        cacheOwner = owner
        return loaded
    }

    private fun persistLocked(context: Context, book: Map<String, QuizProgress>) {
        prefs(context).edit().putString(KEY_BOOK_JSON, serializeBook(book)).apply()
    }

    /** The saved progress of one quiz, or null when the student
     * never answered in it (or reset it). */
    fun load(context: Context, quizKey: String): QuizProgress? = synchronized(lock) {
        loadLocked(context)[quizKey]
    }

    /** Writes one quiz's progress (stamped now). Answers to
     * questions a course-file update removed are preserved
     * ([QuizProgressBook.mergePreservingAbsent]) — an update
     * must never erase what the student already answered.
     * Called on every answer / rule-out tap. */
    fun save(
        context: Context,
        quizKey: String,
        progress: QuizProgress,
        presentQuestionKeys: Set<String> = emptySet()
    ) {
        synchronized(lock) {
            val book = loadLocked(context)
            val merged = QuizProgressBook.mergePreservingAbsent(
                book[quizKey], progress, presentQuestionKeys
            )
            val stamped = merged.copy(updatedAt = System.currentTimeMillis())
            val next = QuizProgressBook.upsert(book, quizKey, stamped)
            cache = next.toMutableMap()
            cacheOwner = ownerUid()
            persistLocked(context, next)
        }
    }

    /** The reset button: this quiz's entry is wiped; every other
     * quiz, the vault stats and the mistakes bank are untouched. */
    fun clear(context: Context, quizKey: String) {
        synchronized(lock) {
            val next = QuizProgressBook.remove(loadLocked(context), quizKey)
            cache = next.toMutableMap()
            cacheOwner = ownerUid()
            persistLocked(context, next)
        }
    }

    // ---------------------------------------------------------------
    // org.json shape:
    // {"quizzes":{"<quizKey>":{"answers":{"<qKey>":2},
    //   "ruledOut":{"<qKey>":[0,3]},"updatedAt":123}}}
    // ---------------------------------------------------------------

    private fun serializeBook(book: Map<String, QuizProgress>): String {
        val quizzes = JSONObject()
        for ((quizKey, progress) in book) {
            val answers = JSONObject()
            for ((qKey, option) in progress.answers) answers.put(qKey, option)
            val ruledOut = JSONObject()
            for ((qKey, indices) in progress.ruledOut) {
                val arr = org.json.JSONArray()
                indices.sorted().forEach { arr.put(it) }
                ruledOut.put(qKey, arr)
            }
            val times = JSONObject()
            for ((qKey, seconds) in progress.questionTimes) times.put(qKey, seconds)
            val partials = JSONObject()
            for ((qKey, seconds) in progress.questionPartialTimes) partials.put(qKey, seconds)
            quizzes.put(
                quizKey,
                JSONObject()
                    .put("answers", answers)
                    .put("ruledOut", ruledOut)
                    .put("updatedAt", progress.updatedAt)
                    .put("lastQuestionKey", progress.lastQuestionKey)
                    .put("questionTimes", times)
                    .put("questionPartialTimes", partials)
                    .put("sessionSeconds", progress.sessionSeconds)
            )
        }
        return JSONObject().put("quizzes", quizzes).toString()
    }

    // 1.2.71 detekt pass: the JSON walk nests by the book's own
    // shape (quizzes -> answers/ruledOut objects); accepted and
    // recorded as debt in RELEASE_1_2_71.md.
    @Suppress("NestedBlockDepth")
    @Suppress("CyclomaticComplexMethod") // 1.2.114 saved times/partials/session fields

    private fun parseBook(raw: String): MutableMap<String, QuizProgress> = try {
        val out = mutableMapOf<String, QuizProgress>()
        val quizzes = JSONObject(raw).optJSONObject("quizzes")
        if (quizzes != null) {
            val keys = quizzes.keys()
            while (keys.hasNext()) {
                val quizKey = keys.next()
                val entry = quizzes.optJSONObject(quizKey) ?: continue
                val answers = mutableMapOf<String, Int>()
                entry.optJSONObject("answers")?.let { obj ->
                    val answerKeys = obj.keys()
                    while (answerKeys.hasNext()) {
                        val qKey = answerKeys.next()
                        if (obj.has(qKey)) answers[qKey] = obj.getInt(qKey)
                    }
                }
                val ruledOut = mutableMapOf<String, Set<Int>>()
                entry.optJSONObject("ruledOut")?.let { obj ->
                    val ruledKeys = obj.keys()
                    while (ruledKeys.hasNext()) {
                        val qKey = ruledKeys.next()
                        val arr = obj.optJSONArray(qKey) ?: continue
                        val indices = mutableSetOf<Int>()
                        for (i in 0 until arr.length()) indices += arr.getInt(i)
                        ruledOut[qKey] = indices
                    }
                }
                val times = mutableMapOf<String, Int>()
                entry.optJSONObject("questionTimes")?.let { obj ->
                    val timeKeys = obj.keys()
                    while (timeKeys.hasNext()) {
                        val qKey = timeKeys.next()
                        if (obj.has(qKey)) times[qKey] = obj.getInt(qKey).coerceAtLeast(0)
                    }
                }
                val partials = mutableMapOf<String, Int>()
                entry.optJSONObject("questionPartialTimes")?.let { obj ->
                    val partialKeys = obj.keys()
                    while (partialKeys.hasNext()) {
                        val qKey = partialKeys.next()
                        if (obj.has(qKey)) partials[qKey] = obj.getInt(qKey).coerceAtLeast(0)
                    }
                }
                out[quizKey] = QuizProgress(
                    answers = answers,
                    ruledOut = ruledOut,
                    questionTimes = times,
                    questionPartialTimes = partials,
                    sessionSeconds = entry.optInt("sessionSeconds", 0).coerceAtLeast(0),
                    updatedAt = entry.optLong("updatedAt", 0L),
                    // Absent on pre-1.2.75 books: plain null, the
                    // quiz then opens at the top exactly as before.
                    lastQuestionKey = entry.optString("lastQuestionKey", null)
                        ?.takeIf { it.isNotBlank() }
                )
            }
        }
        out
    } catch (_: Exception) {
        // A corrupt book degrades to "no saved progress" — the
        // quizzes themselves are never affected.
        mutableMapOf()
    }
}
