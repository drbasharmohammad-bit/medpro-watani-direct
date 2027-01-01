@file:Suppress("LongMethod", "MagicNumber", "TooGenericExceptionCaught", "CyclomaticComplexMethod")

package sy.medpro.watani.data

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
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

    /** نص الفهرسة: المطبّع + صور بلا لواصق (والرئة ← رئه)
     * حتى يجد الاستعلام الكلمة ولو التصقت بها واو/أل. */
    fun expandForIndex(raw: String): String {
        val normalized = normalize(raw)
        val variants = normalized.split(Regex("[^\\p{L}\\p{N}]+"))
            .flatMap { token ->
                listOf(token.removePrefix("وال"), token.removePrefix("ال"), token.removePrefix("و"))
            }
            .filter { it.length >= 2 }
        return normalized + " " + variants.joinToString(" ")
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

class QuestionSearchIndex(context: Context, dbName: String? = DB_NAME) {

    private val connection: SQLiteConnection = BundledSQLiteDriver().open(
        if (dbName == null) ":memory:"
        else context.applicationContext.getDatabasePath(dbName).absolutePath
    )

    init {
        connection.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS q_fts USING fts5(" +
                "body, subject, topic, " +
                "qid UNINDEXED, section UNINDEXED, raw_text UNINDEXED, " +
                "options UNINDEXED, correct UNINDEXED, explanation UNINDEXED, " +
                "subject_raw UNINDEXED, topic_raw UNINDEXED, " +
                "tokenize='unicode61')"
        )
        connection.execSQL("CREATE TABLE IF NOT EXISTS q_meta(k TEXT PRIMARY KEY, v TEXT)")
    }

    fun close() = connection.close()

    fun fingerprint(): String? =
        connection.prepare("SELECT v FROM q_meta WHERE k='fp'").use { stmt ->
            if (stmt.step()) stmt.getText(0) else null
        }

    fun count(): Int =
        connection.prepare("SELECT COUNT(*) FROM q_fts").use { stmt ->
            if (stmt.step()) stmt.getLong(0).toInt() else 0
        }

    /** إعادة بناء كاملة من وثائق جاهزة (تُستدعى عند تغيّر البصمة). */
    fun rebuild(docs: List<SearchDoc>, fingerprint: String) {
        connection.execSQL("BEGIN")
        try {
            connection.execSQL("DELETE FROM q_fts")
            connection.prepare(
                "INSERT INTO q_fts(body,subject,topic,qid,section,raw_text,options,correct,explanation,subject_raw,topic_raw)" +
                    " VALUES(?,?,?,?,?,?,?,?,?,?,?)"
            ).use { stmt ->
                for (d in docs) {
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindText(1, ArabicSearchNormalize.expandForIndex(d.text + " " + d.options.joinToString(" ")))
                    stmt.bindText(2, ArabicSearchNormalize.normalize(d.subject))
                    stmt.bindText(3, ArabicSearchNormalize.normalize(d.topic))
                    stmt.bindText(4, d.qid)
                    stmt.bindText(5, d.sectionPath)
                    stmt.bindText(6, d.text)
                    stmt.bindText(7, d.options.joinToString("\u0001"))
                    stmt.bindLong(8, d.correctIndex.toLong())
                    stmt.bindText(9, d.explanation)
                    stmt.bindText(10, d.subject)
                    stmt.bindText(11, d.topic)
                    stmt.step()
                }
            }
            connection.prepare("INSERT OR REPLACE INTO q_meta(k,v) VALUES('fp',?)").use { stmt ->
                stmt.bindText(1, fingerprint)
                stmt.step()
            }
            connection.execSQL("COMMIT")
        } catch (e: Exception) {
            connection.execSQL("ROLLBACK")
            throw e
        }
    }

    /** بحث مرتب بالصلة (bm25 الأصغر أولاً) مع مقتطف. */
    fun search(rawQuery: String, limit: Int = 50): List<QuestionSearchHit> {
        val query = ArabicSearchNormalize.ftsQuery(rawQuery) ?: return emptyList()
        val hits = mutableListOf<QuestionSearchHit>()
        connection.prepare(
            "SELECT qid,section,subject_raw,topic_raw,raw_text,options,correct,explanation," +
                " snippet(q_fts,0,'«','»','…',18) AS snip, bm25(q_fts) AS rank" +
                " FROM q_fts WHERE q_fts MATCH ? ORDER BY rank LIMIT ?"
        ).use { stmt ->
            stmt.bindText(1, query)
            stmt.bindLong(2, limit.toLong())
            while (stmt.step()) {
                hits += QuestionSearchHit(
                    doc = SearchDoc(
                        qid = stmt.getText(0),
                        sectionPath = stmt.getText(1),
                        subject = stmt.getText(2),
                        topic = stmt.getText(3),
                        text = stmt.getText(4),
                        options = stmt.getText(5).split("\u0001").filter { it.isNotEmpty() },
                        correctIndex = stmt.getLong(6).toInt(),
                        explanation = stmt.getText(7)
                    ),
                    snippet = stmt.getText(8)
                )
            }
        }
        return hits
    }

    /** Finds one indexed question by its id, or by its exact
     * stem when it carried no id (1.2.119: heals legacy
     * favorites that stored only the heart key). */
    fun findByQidOrText(key: String): SearchDoc? {
        if (key.isBlank()) return null
        var found: SearchDoc? = null
        connection.prepare(
            "SELECT qid,section,subject_raw,topic_raw,raw_text," +
                "options,correct,explanation FROM q_fts " +
                "WHERE qid = ? OR raw_text = ? LIMIT 1"
        ).use { stmt ->
            stmt.bindText(1, key)
            stmt.bindText(2, key)
            if (stmt.step()) {
                found = SearchDoc(
                    qid = stmt.getText(0),
                    sectionPath = stmt.getText(1),
                    subject = stmt.getText(2),
                    topic = stmt.getText(3),
                    text = stmt.getText(4),
                    options = stmt.getText(5).split("\u0001")
                        .filter { it.isNotEmpty() },
                    correctIndex = stmt.getLong(6).toInt(),
                    explanation = stmt.getText(7)
                )
            }
        }
        return found
    }

    companion object {
        const val DB_NAME = "question_search.db"
    }
}

/** بناء الفهرس من الحزم المحمّلة فقط؛ يعيد عدد الأسئلة المفهرسة. */
suspend fun ensureQuestionSearchIndex(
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
