package sy.medpro.watani.ui.simulator

import kotlin.random.Random
import sy.medpro.watani.data.MistakeKeys

/**
 * Exam-simulator pool construction — the pure core of the
 * simulator, unit-testable.
 *
 * THE REAL NATIONAL EXAM FORMAT (build 1.2.78 — the fix that
 * makes the simulator a real full exam instead of 15 questions
 * in 15 minutes):
 *
 *  - The Syrian national unified medical exam (الامتحان الطبي
 *    الموحد) is TWO blocks (كتلتين), 120 questions each, 2 hours
 *    per block — 240 questions / 4 hours for the full exam.
 *    Pass mark: 60% in EACH block.
 *  - Sources: (1) the national bank itself — the 15 single-session
 *    files under dawrat_sessions/ hold 234–247 questions each
 *    (mode 240; the complete تشرين 2021 session is exactly 240
 *    unique questions), and their per-subject composition splits
 *    exactly 120 / 120 by the block rule below (verified on
 *    تشرين 2021: block 1 = 72 internal + 36 pediatrics + 12
 *    dermatology; block 2 = 48 OB/GYN + 48 surgery + 12
 *    ophthalmology + 12 ENT). (2) The National Authority for
 *    Quality and Accreditation's official announcement
 *    (SANA / الهيئة الوطنية للجودة والاعتمادية): «تستمر كل جلسة
 *    ساعتين، وتتضمن 120 سؤالاً» — each session lasts two hours
 *    and holds 120 questions; the exam runs over two days.
 *    (3) MedBOSS FAQ: «يقسم إلى كتلتين، كل كتلة مؤلفة من
 *    120 سؤال. الكتلة الأولى تشمل الداخليات والأطفال والجلدية.
 *    الكتلة الثانية تشمل النسائية والتوليد والجراحات والعينية
 *    والأذنية. ويجب الحصول على محصلة 60% في الكتلتين للنجاح».
 *
 * 1.2.71 fixes preserved verbatim (scope / dedup / fallback
 * shuffle / off-main-thread read — the read itself lives in
 * ExamSimulatorScreen and is unchanged):
 *  - B-2 (scope): scopes are explicit subject-name sets,
 *    verified against the banks' real subject names. The old
 *    «الباطنة والجراحة» / «الأطفال والنسائية» chips did not
 *    match the real blocks at all (surgery is block 2, pediatrics
 *    is block 1), so they are replaced by the real blocks.
 *  - B-3 (duplicates): the pool dedupes by question id,
 *    falling back to the normalized stem hash.
 *  - B-6 (fallback): the five built-in sample questions all
 *    carry their correct answer at index 0 in authored order;
 *    the fallback shuffles each sample's options and remaps
 *    its correct index.
 */
data class ExamPoolQuestion(
    val id: String?,
    val specialty: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

/** The real blocks of the national exam (see the file header). */
enum class ExamScope { BLOCK_1, BLOCK_2, FULL_EXAM }

/** A session split by its real blocks (see [ExamPoolBuilder.splitSessionByBlock]). */
data class BlockSplit(
    val block1: List<ExamPoolQuestion>,
    val block2: List<ExamPoolQuestion>,
    val unassigned: List<ExamPoolQuestion>
)

@Suppress("TooManyFunctions")
object ExamPoolBuilder {

    /** One real block (كتلة): 120 questions. */
    const val BLOCK_QUESTIONS = 120

    /** The full national exam (دورة كاملة): two blocks. */
    const val FULL_EXAM_QUESTIONS = 240

    /** Real time per block: 2 hours. */
    const val BLOCK_MINUTES = 120

    /** Real time for the full exam: two blocks. */
    const val FULL_EXAM_MINUTES = 240

    /** The real pass mark: 60% in each block. */
    const val PASS_PERCENT = 60

    /**
     * A downloaded session file is replayable as a real past
     * exam only when it holds a single session's worth of
     * questions: the 15 single-session files hold 234–247
     * questions, while the archival bundles hold 182 (partial
     * شباط 2019) to 1,578 questions and are not one exam.
     */
    const val MIN_REPLAYABLE_SESSION_QUESTIONS = 200
    const val MAX_REPLAYABLE_SESSION_QUESTIONS = 300

    /** Internal-medicine subject names across the banks: the
     * national bank's own names plus the university variants the
     * free-bank alias table also knows (قلبية / باطنة قلبية /
     * كلية / أمراض الكلية الباطنة) and the display variants the
     * built-in samples use («الباطنة القلبية»). Neurology and
     * psychiatry sit in block 1 with internal medicine (the
     * bank's تشرين 2021 composition counts them in the
     * block-1 72). */
    private val INTERNAL_SUBJECTS = setOf(
        "القلبية", "قلبية", "باطنة قلبية", "الباطنة القلبية",
        "الصدرية", "الباطنة الصدرية",
        "الهضمية والكبد", "الهضمية",
        "الكلية والشوارد", "كلية", "أمراض الكلية الباطنة",
        "الغدية والسكري",
        "الدموية",
        "الخمجية", "الإنتانية",
        "العصبية",
        "الرثوية",
        "الطب النفسي"
    )

    /** Medical pediatrics only — pediatric SURGERY («جراحة
     * الأطفال») is surgery and belongs to block 2. */
    private val PEDS_MEDICAL_SUBJECTS = setOf(
        "الأطفال 1", "الأطفال 2", "أطفال", "الأطفال", "طب الأطفال"
    )

    private val OBGYN_SUBJECTS = setOf(
        "التوليد", "توليد", "طب التوليد", "النسائية", "الأمراض النسائية",
        "النسائية والتوليد"
    )

    /** Subject-name normalization (1.2.92): the supporting pack's
     * source files name subjects with dashes («الهضمية-والكبد»,
     * «الأطفال-1») while the block scopes carry the bank names
     * («الهضمية والكبد», «الأطفال 1») — dashes become spaces and
     * runs of whitespace collapse, so no subject silently falls
     * out of its block. */
    fun normalizeSubjectName(subjectName: String): String =
        subjectName.trim().replace('-', ' ').replace(Regex("\\s+"), " ")

    fun scopeMatches(scope: ExamScope, subjectName: String): Boolean {
        val name = normalizeSubjectName(subjectName)
        return when (scope) {
            ExamScope.BLOCK_1 ->
                name in INTERNAL_SUBJECTS || name in PEDS_MEDICAL_SUBJECTS ||
                    name == "الجلدية"
            ExamScope.BLOCK_2 ->
                name in OBGYN_SUBJECTS || name.contains("جراح") ||
                    name == "العينية" || name == "الأذنية"
            ExamScope.FULL_EXAM -> true
        }
    }

    /** The real block a subject belongs to (1 or 2), or null
     * when the subject is in neither block (a non-exam subject
     * such as an archival bucket). */
    fun blockOfSubject(subjectName: String): Int? {
        val name = normalizeSubjectName(subjectName)
        return when {
            scopeMatches(ExamScope.BLOCK_1, name) -> 1
            scopeMatches(ExamScope.BLOCK_2, name) -> 2
            else -> null
        }
    }

    /**
     * The deduplicated, scope-filtered, gradable pool: a question
     * enters only with a non-blank stem, at least two options and
     * a correct index inside them (the F-08 rule the simulator
     * always applied), and only ONCE per identity.
     */
    fun buildPool(
        candidates: List<ExamPoolQuestion>,
        scope: ExamScope
    ): List<ExamPoolQuestion> {
        val seen = mutableSetOf<String>()
        val pool = mutableListOf<ExamPoolQuestion>()
        for (candidate in candidates) {
            if (scopeMatches(scope, candidate.specialty) && isUsable(candidate)) {
                if (seen.add(identityOf(candidate))) pool += candidate
            }
        }
        return pool
    }

    /** One sitting: the whole pool when it fits, else a random
     * sample of [size] — 120 for one block, 240 for the full
     * exam. A short pool is served whole and the caller reports
     * the shortfall (the student is told the exam is incomplete
     * because banks are missing, never silently padded). */
    fun takeExam(pool: List<ExamPoolQuestion>, size: Int, random: Random): List<ExamPoolQuestion> =
        if (pool.size <= size) pool else pool.shuffled(random).take(size)

    /**
     * One past session's exam (the replay path): the session
     * file's questions, deduplicated and F-08 filtered, in the
     * file's own order — a replay serves the real exam order,
     * never a shuffle. [block] null serves the whole session
     * (240 questions); 1 or 2 serves that block alone (120).
     */
    /** Whether [question] belongs to [block] (null = the whole session). */
    private fun belongsToBlock(question: ExamPoolQuestion, block: Int?): Boolean =
        block == null || blockOfSubject(question.specialty) == block

    fun sessionExam(questions: List<ExamPoolQuestion>, block: Int?): List<ExamPoolQuestion> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<ExamPoolQuestion>()
        for (question in questions) {
            if (isUsable(question) && seen.add(identityOf(question)) &&
                belongsToBlock(question, block)
            ) {
                out += question
            }
        }
        return out
    }

    /**
     * Splits one session's questions into its real blocks by
     * subject (the replay path): block 1 = internal + medical
     * pediatrics + dermatology, block 2 = OB/GYN + surgery +
     * ophthalmology + ENT. Order inside each block is the
     * session file's own order — a replay serves the real exam
     * order, never a shuffle. [unassigned] holds questions
     * whose subject is in neither block (empty for every real
     * national session: all 27 subjects map).
     */
    fun splitSessionByBlock(questions: List<ExamPoolQuestion>): BlockSplit {
        val block1 = mutableListOf<ExamPoolQuestion>()
        val block2 = mutableListOf<ExamPoolQuestion>()
        val unassigned = mutableListOf<ExamPoolQuestion>()
        val seen = mutableSetOf<String>()
        for (question in questions) {
            if (isUsable(question) && seen.add(identityOf(question))) {
                when (blockOfSubject(question.specialty)) {
                    1 -> block1 += question
                    2 -> block2 += question
                    else -> unassigned += question
                }
            }
        }
        return BlockSplit(block1, block2, unassigned)
    }

    /** The dedup identity (B-3): the question id, falling back
     * to the normalized stem hash when the record has no id. */
    private fun identityOf(question: ExamPoolQuestion): String =
        question.id?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "id:$it" }
            ?: ("stem:" + MistakeKeys.stemHash(question.stem))

    /** The F-08 hygiene rule, factored out of the pool loop
     * (1.2.71 detekt pass): a usable question has a non-blank
     * stem, at least [MIN_OPTIONS] options and its correct index
     * inside them. */
    private fun isUsable(candidate: ExamPoolQuestion): Boolean =
        candidate.stem.isNotBlank() &&
            candidate.options.size >= MIN_OPTIONS &&
            candidate.correctIndex in candidate.options.indices

    /** The real pass rule: [correct] of [total] passes when it
     * reaches 60% — the per-block pass mark of the national
     * exam. Cross-multiplied so no rounding decides a pass. */
    fun isPass(correct: Int, total: Int): Boolean =
        total > 0 && correct * PERCENT_FACTOR >= PASS_PERCENT * total

    /** One block's score as a whole percent (0 when empty). */
    fun blockPercent(correct: Int, total: Int): Int =
        if (total <= 0) 0 else (correct * PERCENT_FACTOR) / total

    /** The built-in samples, in authored order (correct = index 0). */
    fun sampleQuestions(): List<ExamPoolQuestion> = SAMPLE_QUESTIONS

    /**
     * The fallback sitting (B-6): the samples with each question's
     * options shuffled and its correct index remapped, so the
     * correct answer is no longer predictably the first option.
     * Serves ONLY when nothing is downloaded at all — and the
     * screen labels it a sample, never a real exam.
     */
    fun fallbackExam(random: Random): List<ExamPoolQuestion> =
        SAMPLE_QUESTIONS.map { question ->
            val order = question.options.indices.shuffled(random)
            question.copy(
                options = order.map { question.options[it] },
                correctIndex = order.indexOf(question.correctIndex)
            )
        }

    private const val MIN_OPTIONS = 2
    private const val PERCENT_FACTOR = 100
}

/**
 * The five built-in sample questions, byte-for-byte the ones the
 * simulator has always carried (moved here from
 * ExamSimulatorScreen in 1.2.71). Authored with the correct
 * answer first — [ExamPoolBuilder.fallbackExam] is the only
 * serving path and it shuffles before serving.
 */
private val SAMPLE_QUESTIONS: List<ExamPoolQuestion> = listOf(
    ExamPoolQuestion(
        id = "SAMPLE-1",
        specialty = "الباطنة القلبية",
        stem = "مريض 62 عاماً مدخن ومرض سكري راجع الإسعاف بألم صدري عاصر خلف القص منذ ساعتين مع تعرق غزير. " +
            "تخطيط القلب أظهر ارتفاع القطعة ST في المساري II, III, aVF مع هبوط ضغط (85/55 ملم زئبقي) واحتقان " +
            "وداجيين وإصغاء رئتين صافٍ. ما الخطوة العلاجية الإسعافية الأولى لرفع الضغط؟",
        options = listOf(
            "إعطاء السوائل الوريدية (Normal Saline 0.9%) بحذر",
            "إعطاء النتروغليسرين تحت اللسان فوراً",
            "إعطاء الفوروسيميد وريدياً",
            "إعطاء حاصرات بيتا الوريدية بجرعة عالية"
        ),
        correctIndex = 0,
        explanation = "احتشاء سفلي (II, III, aVF) مترافق بالثلاثية السريرية لاحتشاء البطين الأيمن (هبوط ضغط + ارتفاع " +
            "JVP + رئتين صافيتين). البطين الأيمن يعتمد على الحمل القبلي (Preload) لذلك يعالج بالسوائل " +
            "الوريدية وتُمنع النترات والمدرات لأنها تسبب وهطاً دورانياً.",
    ),
    ExamPoolQuestion(
        id = "SAMPLE-2",
        specialty = "الجراحة العامة",
        stem = "مريضة 44 عاماً بدينة راجعت بألم في المراق الأيمن ينتشر للكتف الأيمن مع ترفع حروري (38.8°C) " +
            "واصفرار صلبتين وتخليط ذهني وهبوط ضغط (80/50 ملم زئبقي). ما الإجراء النوعي الإسعافي لتصريف الطرق " +
            "الصفراوية بعد الإنعاش؟",
        options = listOf(
            "تصوير وتصريف الطرق الصفراوية بالتنظير الراجع (ERCP)",
            "استئصال المرارة التنظيري الفوري",
            "تفتيت الحصيات بالأمواج الصادمة من خارج الجسم",
            "المراقبة المحافظة بالصادات الفموية فقط"
        ),
        correctIndex = 0,
        explanation = "خماسية رينولدز (ثلاثية شاركو + صدمة + تبدل وعي) تشخص التهاب الطرق الصفراوية الصاعد الوخيم، والـ " +
            "ERCP هو الإجراء المعياري الأول لفك الانسداد وتصريف القيح.",
    ),
    ExamPoolQuestion(
        id = "SAMPLE-3",
        specialty = "طب الأطفال",
        stem = "رضيع بعمر 4 أسابيع أُحضر بشكوى إقياءات نافورية غير صفراوية تزداد تدريجياً بعد كل رضاعة، مع بقاء " +
            "الرضيع جائعاً. ما الاضطراب الشاردي والاستقلابي الكلاسيكي المتوقع؟",
        options = listOf(
            "قلاء استقلابي ناقص الكلور وناقص البوتاسيوم",
            "حماض استقلابي مرتفع الفجوة الأنيونية",
            "حماض استقلابي مفرط الكلور",
            "قلاء تنفسي مع فرط بوتاسيوم الدم"
        ),
        correctIndex = 0,
        explanation = "في تضيق البواب الضخامي الوليدي يفقد الرضيع حمض كلور الماء المعدي (HCl) بالإقياءات المتكررة مع " +
            "تفعيل الألدوستيرون الثانوي للتجفاف، مما يسبب قلاءً استقلابياً ناقص الكلور وناقص البوتاسيوم.",
    ),
    ExamPoolQuestion(
        id = "SAMPLE-4",
        specialty = "النسائية والتوليد",
        stem = "حامل في الأسبوع 33 راجعت بنزف تناسلي أحمر قانئ غزير غير مؤلم تماماً بدأ أثناء النوم. الرحم لينة " +
            "غير متقبضة ودقات قلب الجنين 145/د. ما الإجراء المحظور قطعياً في هذه اللحظة؟",
        options = listOf(
            "إجراء المس المهبلي الإصبعي لفحص عنق الرحم",
            "إجراء الإيكو لتحديد موقع المشيمة",
            "فتح خطين وريديين وسحب زمرة وتصالب",
            "مراقبة تخطيط قلب الجنين (CTG)"
        ),
        correctIndex = 0,
        explanation = "النزف الأحمر القانئ غير المؤلم في الثلث الثالث يوجه للمشيمة المنزاحة (Placenta Previa)، ويُمنع " +
            "المس المهبلي منعاً باتاً قبل نفي المشيمة المنزاحة بالإيكو لتجنب النزف الصاعق.",
    ),
    ExamPoolQuestion(
        id = "SAMPLE-5",
        specialty = "الباطنة الصدرية",
        stem = "مريض 70 عاماً راجع بذات رئة مكتسبة من المجتمع، وبدء تخليط ذهني حديث، وتسرع تنفس (34/د)، وتوتر " +
            "شرياني 85/55 ملم زئبقي، ويوريا الدم 52 ملغ/دل. كم يبلغ حرز CURB-65 وما مكان التدبير المعتمد؟",
        options = listOf(
            "حرز 5 من 5 — قبول في العناية المشددة (ICU)",
            "حرز 1 من 5 — علاج خارج المشفى بصاد فموي",
            "حرز 2 من 5 — مراقبة منزلية",
            "حرز 0 من 5 — لا يحتاج صادات"
        ),
        correctIndex = 0,
        explanation = "معايير CURB-65 الخمسة متحققة جميعاً (تخليط ذهني، يوريا > 42 ملغ/دل أو BUN > 19، تنفس ≥ 30، ضغط " +
            "< 90/60، عمر ≥ 65) مما يستوجب القبول في العناية المشددة.",
    )
)
