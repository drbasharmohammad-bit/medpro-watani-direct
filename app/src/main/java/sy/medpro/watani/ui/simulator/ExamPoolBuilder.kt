package sy.medpro.watani.ui.simulator

import kotlin.random.Random
import sy.medpro.watani.data.MistakeKeys

/**
 * Exam-simulator pool construction (build 1.2.71) — the pure core
 * extracted from ExamSimulatorScreen so the diagnosis fixes are
 * unit-testable:
 *
 *  - B-2 (scope): the specialty chips used to substring-match the
 *    subject NAME. No bank subject is named with «باطنة», so the
 *    «الباطنة والجراحة» chip silently built a surgery-only exam,
 *    and «الأطفال والنسائية» never matched «التوليد» (its name
 *    carries no «نسائية»), so obstetrics silently vanished.
 *    Scopes are now explicit subject-name sets, verified against
 *    the banks' real subject names (national + university
 *    variants).
 *  - B-3 (duplicates): the pool used to take every parsed copy —
 *    the same question entered once per downloaded file (the
 *    Arabic bank and its English twin share question ids; the
 *    same stem recurs across bank files), so one exam could ask
 *    the same question twice. The pool now dedupes by question
 *    id, falling back to the normalized stem hash.
 *  - B-6 (fallback): the five built-in sample questions all carry
 *    their correct answer at index 0 in authored order, and the
 *    old code served them unshuffled — whenever the fallback
 *    fired, EVERY correct answer was the first option. The
 *    fallback now shuffles each sample's options and remaps its
 *    correct index.
 */
data class ExamPoolQuestion(
    val id: String?,
    val specialty: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

enum class ExamScope { ALL, INTERNAL_AND_SURGERY, PEDS_AND_OBGYN }

object ExamPoolBuilder {

    const val EXAM_SIZE = 15

    /** Internal-medicine subject names across the banks: the
     * national bank's own names plus the university variants the
     * free-bank alias table also knows (قلبية / باطنة قلبية /
     * كلية / أمراض الكلية الباطنة). Surgery is decided by the
     * «جراح» discriminator every surgical subject carries. */
    private val INTERNAL_SUBJECTS = setOf(
        "القلبية", "قلبية", "باطنة قلبية",
        "الصدرية",
        "الهضمية والكبد", "الهضمية",
        "الكلية والشوارد", "كلية", "أمراض الكلية الباطنة",
        "الغدية والسكري",
        "الدموية",
        "الخمجية", "الإنتانية",
        "العصبية",
        "الرثوية"
    )

    private val PEDS_SUBJECTS = setOf(
        "الأطفال 1", "الأطفال 2", "أطفال", "الأطفال", "جراحة الأطفال"
    )

    private val OBGYN_SUBJECTS = setOf(
        "التوليد", "توليد", "طب التوليد", "النسائية", "الأمراض النسائية"
    )

    fun scopeMatches(scope: ExamScope, subjectName: String): Boolean {
        val name = subjectName.trim()
        return when (scope) {
            ExamScope.ALL -> true
            ExamScope.INTERNAL_AND_SURGERY ->
                name in INTERNAL_SUBJECTS || name.contains("جراح")
            ExamScope.PEDS_AND_OBGYN ->
                name in PEDS_SUBJECTS || name in OBGYN_SUBJECTS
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
                val identity = candidate.id?.trim()?.takeIf { it.isNotEmpty() }
                    ?.let { "id:$it" }
                    ?: ("stem:" + MistakeKeys.stemHash(candidate.stem))
                if (seen.add(identity)) pool += candidate
            }
        }
        return pool
    }

    /** The F-08 hygiene rule, factored out of the pool loop
     * (1.2.71 detekt pass): a usable question has a non-blank
     * stem, at least [MIN_OPTIONS] options and its correct index
     * inside them. */
    private fun isUsable(candidate: ExamPoolQuestion): Boolean =
        candidate.stem.isNotBlank() &&
            candidate.options.size >= MIN_OPTIONS &&
            candidate.correctIndex in candidate.options.indices

    /** One sitting: the whole pool when it fits, else a random
     * sample of [EXAM_SIZE]. */
    fun takeExam(pool: List<ExamPoolQuestion>, random: Random): List<ExamPoolQuestion> =
        if (pool.size <= EXAM_SIZE) pool else pool.shuffled(random).take(EXAM_SIZE)

    /** The built-in samples, in authored order (correct = index 0). */
    fun sampleQuestions(): List<ExamPoolQuestion> = SAMPLE_QUESTIONS

    /**
     * The fallback sitting (B-6): the samples with each question's
     * options shuffled and its correct index remapped, so the
     * correct answer is no longer predictably the first option.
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
