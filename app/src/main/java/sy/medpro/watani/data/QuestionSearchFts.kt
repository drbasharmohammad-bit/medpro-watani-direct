package sy.medpro.watani.data

import android.content.ContentValues
import android.content.Context
import io.requery.android.database.sqlite.SQLiteDatabase
import io.requery.android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * بحث FTS5 داخل الأسئلة المحمّلة أوفلاين (1.2.114، أمر مالك —
 * يعيد البحث العام بصيغة FTS5 بعد حذفه سابقاً، ومكانه اللوحة
 * الجانبية). لا بحث شبكي: الفهرس يُبنى من الحزم المحمّلة على
 * الجهاز فقط، ويُعاد بناؤه عند تغيّر بصمة التحميلات.
 *
 * التطبيع العربي قبل الفهرسة والاستعلام معاً: إزالة التشكيل
 * والتطويل، توحيد الهمزات على الألف، التاء المربوطة هاءً،
 * الألف المقصورة ياءً، والهمزة على الواو/الياء واواً/ياءً —
 * فيجد الطالب «التهاب» ولو كتبها «إلتهاب» أو «التهاباً».
 * الترتيب بصلة FTS5 (bm25) مع مقتطف مظلَّل.
 */

data class SearchDoc(
    val qid: String,
    val sectionPath: String,
    val subject: String,
    val topic: String,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class QuestionSearchHit(
    val doc: SearchDoc,
    val snippet: String
)

object ArabicSearchNormalize {
    private val tashkeel = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    fun normalize(raw: String): String {
        var s = tashkeel.replace(raw, "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي')
            .replace('ؤ', 'و').replace('ئ', 'ي')
        return s.lowercase()
    }

    /** استعلام FTS5 آمن: كلمات مطبّعة، كلها مطلوبة، ببادئة. */
    fun ftsQuery(raw: String): String? {
        val terms = normalize(raw)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
        if (terms.isEmpty()) return null
        return terms.joinToString(" AND ") { "\"$it\"*" }
    }
}

class QuestionSearchIndex(context: Context, dbName: String? = DB_NAME) :
    SQLiteOpenHelper(context.applicationContext, dbName, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS q_fts USING fts5(" +
                "body, subject, topic, " +
                "qid UNINDEXED, section UNINDEXED, raw_text UNINDEXED, " +
                "options UNINDEXED, correct UNINDEXED, explanation UNINDEXED, " +
                "subject_raw UNINDEXED, topic_raw UNINDEXED, " +
                "tokenize='unicode61')"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS q_meta(k TEXT PRIMARY KEY, v TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        db.execSQL("DROP TABLE IF EXISTS q_fts")
        db.execSQL("DROP TABLE IF EXISTS q_meta")
        onCreate(db)
    }

    fun fingerprint(): String? =
        readableDatabase.rawQuery("SELECT v FROM q_meta WHERE k='fp'", null)
            .use { if (it.moveToFirst()) it.getString(0) else null }

    fun count(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM q_fts", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** إعادة بناء كاملة من وثائق جاهزة (تُستدعى عند تغيّر البصمة). */
    fun rebuild(docs: List<SearchDoc>, fingerprint: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("q_fts", null, null)
            val stmt = db.compileStatement(
                "INSERT INTO q_fts(body,subject,topic,qid,section,raw_text,options,correct,explanation,subject_raw,topic_raw)" +
                    " VALUES(?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (d in docs) {
                stmt.clearBindings()
                stmt.bindString(1, ArabicSearchNormalize.normalize(d.text + " " + d.options.joinToString(" ")))
                stmt.bindString(2, ArabicSearchNormalize.normalize(d.subject))
                stmt.bindString(3, ArabicSearchNormalize.normalize(d.topic))
                stmt.bindString(4, d.qid)
                stmt.bindString(5, d.sectionPath)
                stmt.bindString(6, d.text)
                stmt.bindString(7, d.options.joinToString("\u0001"))
                stmt.bindLong(8, d.correctIndex.toLong())
                stmt.bindString(9, d.explanation)
                stmt.bindString(10, d.subject)
                stmt.bindString(11, d.topic)
                stmt.executeInsert()
            }
            db.insertWithOnConflict(
                "q_meta", null,
                ContentValues().apply { put("k", "fp"); put("v", fingerprint) },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** بحث مرتب بالصلة (bm25 الأصغر أولاً) مع مقتطف. */
    fun search(rawQuery: String, limit: Int = 50): List<QuestionSearchHit> {
        val query = ArabicSearchNormalize.ftsQuery(rawQuery) ?: return emptyList()
        val hits = mutableListOf<QuestionSearchHit>()
        readableDatabase.rawQuery(
            "SELECT qid,section,subject_raw,topic_raw,raw_text,options,correct,explanation," +
                " snippet(q_fts,0,'«','»','…',18) AS snip, bm25(q_fts) AS rank" +
                " FROM q_fts WHERE q_fts MATCH ? ORDER BY rank LIMIT ?",
            arrayOf(query, limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                hits += QuestionSearchHit(
                    doc = SearchDoc(
                        qid = c.getString(0) ?: "",
                        sectionPath = c.getString(1) ?: "",
                        subject = c.getString(2) ?: "",
                        topic = c.getString(3) ?: "",
                        text = c.getString(4) ?: "",
                        options = (c.getString(5) ?: "").split("\u0001").filter { it.isNotEmpty() },
                        correctIndex = c.getInt(6),
                        explanation = c.getString(7) ?: ""
                    ),
                    snippet = c.getString(8) ?: ""
                )
            }
        }
        return hits
    }

    companion object {
        const val DB_NAME = "question_search.db"
    }
}

/** بناء الفهرس من الحزم المحمّلة فقط؛ يعيد عدد الأسئلة المفهرسة. */
suspend fun ensureQuestionSearchIndex(
    context: Context,
    repo: WataniRepository,
    index: QuestionSearchIndex
): Int = withContext(Dispatchers.IO) {
    val downloaded = repo.downloadedSectionsFlow.first()
    val fingerprint = downloaded
        .sortedBy { it.sectionPath }
        .joinToString("|") { "${it.sectionPath}:${it.hash}:${it.count}" }
    if (index.fingerprint() == fingerprint) return@withContext index.count()
    val docs = mutableListOf<SearchDoc>()
    for (section in downloaded) {
        val envelope = repo.getSubjectEnvelope(section.sectionPath) ?: continue
        val subject = envelope.subjectName ?: section.sectionPath
        fun addAll(questions: List<QuestionDto>?, topic: String) {
            for (q in questions.orEmpty()) {
                val text = q.text?.takeIf { it.isNotBlank() } ?: continue
                docs += SearchDoc(
                    qid = q.id ?: "",
                    sectionPath = section.sectionPath,
                    subject = subject,
                    topic = topic,
                    text = text,
                    options = q.options.orEmpty(),
                    correctIndex = parseCorrectIndexOrNull(q.correct, q.options, q.optionLabels) ?: -1,
                    explanation = q.explanation ?: q.summary ?: ""
                )
            }
        }
        envelope.topics.orEmpty().forEach { addAll(it.questions, it.name ?: "") }
        envelope.sessions.orEmpty().forEach { addAll(it.questions, it.name ?: "") }
    }
    // إزالة التكرار بنفس السؤال من أكثر من حزمة (يبقى أول ظهور).
    val unique = docs.distinctBy { it.qid.ifBlank { it.text } }
    index.rebuild(unique, fingerprint)
    unique.size
}
