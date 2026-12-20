package sy.medpro.watani.data

/**
 * The free-national-month window (build 1.2.79, pure logic):
 * during the window, the NATIONAL bank — its 27 subjects in
 * `questions/`, `questions_en/` and their explanation shards —
 * opens to every signed-in student with no activation, exactly
 * like the three free-bank subjects of 1.2.47. The gateway
 * carries the mirror set (watani-api/worker.js,
 * NATIONAL_SUBJECTS — keep the two in sync).
 *
 * Scope (the doctor's order): the national bank + the «ادرس مع
 * ميد برو» concepts pack. The concepts pack is NOT a path here:
 * `concepts.json` is not itself a restricted path — its gate is
 * the Library tab entry, carved out separately in TabGate.
 *
 * Explanation shards are shared by subject NAME across banks,
 * so a freed national shard also shows explanations on a
 * same-named university subject. Unavoidable with the shared-
 * shard design; the window therefore frees `explanations/` only
 * for the 27 national names. The layer index
 * (`explanations/index.json`) is freed too: the app fetches it
 * first before any shard, and without it no national
 * explanation could load at all (same rule as
 * FreeBankSubjects).
 */
object FreeNationalWindow {

    /** The 27 national-bank subjects — the exact file names under
     * `questions/` in the live manifest (verified 2026-12-08). */
    val NATIONAL_SUBJECTS: Set<String> = setOf(
        "الأذنية",
        "الأطفال 1",
        "الأطفال 2",
        "التوليد",
        "الجراحة البولية",
        "الجراحة التجميلية",
        "الجراحة العامة",
        "الجراحة العصبية",
        "الجراحة العظمية",
        "الجلدية",
        "الخمجية",
        "الدموية",
        "الرثوية",
        "الصدرية",
        "الطب النفسي",
        "العصبية",
        "العينية",
        "الغدية والسكري",
        "القلبية",
        "الكلية والشوارد",
        "النسائية",
        "الهضمية والكبد",
        "جراحة الأطفال",
        "جراحة الأورام",
        "جراحة الأوعية",
        "جراحة الصدر",
        "جراحة القلب"
    )

    /** Pure window test (unit-tested): active only while the end
     * is set and still in the future. */
    fun isActive(untilMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        untilMs > 0L && nowMs < untilMs

    /**
     * True when [rawPath] is a national-bank file: `questions/`
     * or `questions_en/` with one subject file, or an
     * `explanations/` shard of a national subject — plus the
     * layer index itself (metadata the shards cannot be reached
     * without). Owner order 2026-12-19 (1.2.91): the full-dawra
     * session files (`dawrat_sessions/<دورة>.json` + their index)
     * are national-bank files too, so «دورة كاملة» by years opens
     * to signed-in students inside the same window. Everything
     * else — university banks (`dawrat_jami3at/`), UWorld, books,
     * library — is false.
     */
    fun isNationalBankPath(rawPath: String): Boolean {
        val rel = rawPath.trim().trimStart('/').substringBefore('?').substringBefore('#')
        val segments = rel.split('/').filter { it.isNotEmpty() }
        return rel == "explanations/index.json" ||
            rel == "dawrat_sessions.json" ||
            rel == "parallel_questions.json" ||
            isDawraSessionFile(segments) ||
            (segments.size == NATIONAL_PATH_SEGMENTS && isNationalSubjectFile(segments))
    }

    private fun isDawraSessionFile(segments: List<String>): Boolean =
        segments.size == NATIONAL_PATH_SEGMENTS &&
            segments.firstOrNull() == "dawrat_sessions" &&
            segments.lastOrNull()?.endsWith(".json") == true

    /** A two-segment national file: a questions/questions_en/
     * explanations head plus a `<subject>.json` name from the 27. */
    private fun isNationalSubjectFile(segments: List<String>): Boolean {
        val head = segments.firstOrNull()
        val name = segments.lastOrNull()
        return isNationalHead(head) && isNationalFileName(name)
    }

    private fun isNationalHead(head: String?): Boolean =
        head == "questions" || head == "questions_en" || head == "explanations"

    private fun isNationalFileName(name: String?): Boolean =
        name != null && name.endsWith(".json") && name.removeSuffix(".json") in NATIONAL_SUBJECTS

    private const val NATIONAL_PATH_SEGMENTS = 2
}
