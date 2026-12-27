package sy.medpro.watani.data

import android.content.Context
import android.util.Log

/**
 * «دمشق هامة» + «بورد هامة» (1.2.104) — two question packs in the
 * exact envelope format of the supporting pack
 * ([ParallelEnvelope]: {version, count, questions[{id, subject,
 * topic, stem, options, correct, explanation}]}), so every
 * consumer (subject screen, national section, exam simulator)
 * reads them through the same model and the same usable-question
 * filter as parallel_questions.json.
 *
 * Delivery choice, after reading the existing mechanisms: the
 * packs ship as bundled assets (the anki.json / ecg_ptbxl.json
 * precedent), loaded on demand and cached per process. A server
 * pack would need a manifest entry in BOTH manifest copies plus
 * a gateway mirror entry before the private build could open a
 * single question, and the manifest is being republished by
 * another change at the same time — bundling keeps this build
 * self-contained and testable on the owner's phone with no
 * content publish. The JSON shape is already the server-pack
 * shape, so moving either file behind the gateway later is a
 * loader change only, not a data change.
 *
 * Damascus pack (1.2.105 STAR_REORDER_1_2_105): 1,825 questions,
 * star sections first, non-star only at high national similarity.
 * sources only), subjects named with the national-bank names,
 * topic = the plan row, ordered inside a topic by descending
 * similarity to past national questions. Board pack: 350
 * questions. Student-facing labels never go deeper than
 * «دمشق هامة» / «بورد هامة».
 */
object ImportantPacks {

    const val DAMASCUS_ASSET = "damascus_important.json"
    const val BOARD_ASSET = "board_important.json"
    const val DAMASCUS_COUNT = 1825 // STAR_REORDER_1_2_105
    const val BOARD_COUNT = 350

    // «حسب الدكاترة» (1.2.108): the Damascus doctors pack — same
    // envelope, topic = the doctor's name, subject = the Damascus
    // subject name, array ordered subject -> doctor -> course
    // newest first -> position inside the course file, plus the
    // doctor/course/order/zubda fields (ParallelQuestionDto).
    // Bundled asset like the two packs above, for the same reason.
    const val DOCTORS_ASSET = "damascus_doctors.json"

    /** Build marker: grep this in the built source to prove the
     * doctors classification is in the APK (release discipline). */
    const val DOCTORS_CLASSIFICATION_1_2_108 = "حسب الدكاترة"

    // Real usable-question count of damascus_doctors.json
    // (data report أعداد-حسب-الدكاترة, 2026-12-27): 14,352
    // attributed questions, 85 doctors across 20 Damascus
    // subjects, deduplicated inside each doctor.
    const val DOCTORS_COUNT = 14352

    /** Representative national-bank path for the quiz-entry gate:
     * these packs sit in the national section, so the gate is the
     * national bank's own (free window for signed-in students,
     * activated-only in the paid window) — the HardQuestions
     * representative-path pattern, without needing a download. */
    const val GATE_PATH = "questions/التوليد.json"

    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi
    private val cache = mutableMapOf<String, List<ParallelQuestionDto>>()

    /** Loads (and process-caches) one pack's usable questions.
     * Call off the main thread. A missing/corrupt asset yields an
     * empty list — bundled content must never crash a screen
     * (the BundledJsonContent contract). */
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun load(context: Context, asset: String): List<ParallelQuestionDto> {
        synchronized(cache) { cache[asset]?.let { return it } }
        val parsed = try {
            val text = context.applicationContext.assets.open(asset)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            moshi.adapter(ParallelEnvelope::class.java).fromJson(text)
                ?.usableQuestions() ?: emptyList()
        } catch (e: Exception) {
            Log.w("ImportantPacks", "Failed to load bundled pack $asset", e)
            emptyList()
        }
        synchronized(cache) { cache[asset] = parsed }
        return parsed
    }

    fun damascus(context: Context): List<ParallelQuestionDto> = load(context, DAMASCUS_ASSET)

    fun board(context: Context): List<ParallelQuestionDto> = load(context, BOARD_ASSET)

    fun doctors(context: Context): List<ParallelQuestionDto> = load(context, DOCTORS_ASSET)
}

/** Subject-name variants across the banks → the pack's national
 * subject name, so «دمشق هامة» appears inside the same subject
 * whichever bank the student opened it from. */
private val IMPORTANT_SUBJECT_ALIASES = mapOf(
    "طب التوليد" to "التوليد",
    "الأمراض النسائية" to "النسائية",
    "نسائية" to "النسائية",
    "النسائية والتوليد" to "النسائية",
    "جراحة عامة" to "الجراحة العامة",
    "أذن أنف حنجرة" to "الأذنية",
    "الأذن والأنف والحنجرة" to "الأذنية",
    "أمراض العين وجراحتها" to "العينية",
    "العين" to "العينية",
    "جراحة عظمية" to "الجراحة العظمية",
    "العظمية" to "الجراحة العظمية",
    "جراحة بولية" to "الجراحة البولية",
    "البولية" to "الجراحة البولية",
    "جراحة صدرية" to "جراحة الصدر",
    "الصدر" to "جراحة الصدر",
    "جراحة عصبية" to "الجراحة العصبية",
    "العصبية" to "الجراحة العصبية",
    "الأوعية" to "جراحة الأوعية",
    "التجميلية" to "الجراحة التجميلية",
    "القلب" to "جراحة القلب",
    "الأورام" to "جراحة الأورام",
    "علم الأورام" to "جراحة الأورام",
    "الأورام والدرق" to "جراحة الأورام"
)

/** The pack subject a bank subject name maps to (itself when it
 * already is a national name). */
fun importantPackSubject(subjectName: String): String {
    val name = subjectName.trim()
    return IMPORTANT_SUBJECT_ALIASES[name] ?: name
}

/** Topic rows (name to count, pack order) of one subject. */
fun importantTopicsFor(
    questions: List<ParallelQuestionDto>,
    subjectName: String
): List<Pair<String, Int>> {
    val subject = importantPackSubject(subjectName)
    return questions.filter { it.subject == subject }
        .groupingBy { it.topic ?: "عام" }
        .eachCount()
        .entries.map { it.key to it.value }
}

/** Subject rows (name to count, pack order) of a whole pack. */
fun importantSubjects(
    questions: List<ParallelQuestionDto>
): List<Pair<String, Int>> =
    questions.groupingBy { it.subject ?: "" }
        .eachCount()
        .entries.filter { it.key.isNotBlank() }
        .map { it.key to it.value }

/** One subject's questions, or one topic's inside it when
 * [topic] is given — pack order (most similar first). */
fun importantQuestionsFor(
    questions: List<ParallelQuestionDto>,
    subjectName: String,
    topic: String?
): List<ParallelQuestionDto> {
    val subject = importantPackSubject(subjectName)
    return questions.filter {
        it.subject == subject && (topic == null || (it.topic ?: "عام") == topic)
    }
}

/** Canonical key of a Damascus subject name for the doctors
 * pack: the important-pack aliases, a small variant table, and
 * the definite article stripped — so «أذنية» (the Damascus file
 * name) and «الأذنية» (the bank subject name) are one subject
 * whichever side of the comparison each came from. Applied to
 * BOTH the pack subject and the screen subject name. */
private val DOCTORS_SUBJECT_VARIANTS = mapOf(
    "أمراض الصدر" to "الصدرية",
    "الأمراض الصدرية" to "الصدرية",
    "طب الصدرية" to "الصدرية",
    "أمراض القلب" to "القلبية",
    "الأمراض القلبية" to "القلبية",
    "أمراض الكلية" to "الكلية",
    "الأمراض الكلوية" to "الكلية",
    "أمراض الدم" to "الدموية",
    "الأمراض الدموية" to "الدموية",
    "أمراض الغدد" to "الغدية",
    "الغدد الصم" to "الغدية",
    "الأمراض الهضمية" to "الهضمية",
    "أمراض الجهاز الهضمي" to "الهضمية",
    "الأمراض العصبية" to "العصبية",
    "الأمراض الرثوية" to "الرثوية",
    "الأمراض الخمجية" to "الخمجية",
    "الأمراض الجلدية" to "الجلدية",
    "طب الأطفال" to "الأطفال",
    "أمراض الأطفال" to "الأطفال"
)

fun doctorsSubjectKey(subjectName: String): String {
    val aliased = importantPackSubject(subjectName)
    val canonical = DOCTORS_SUBJECT_VARIANTS[aliased] ?: aliased
    return canonical.trim().removePrefix("ال").trim()
}

/** The doctor a doctors-pack question is attributed to: the
 * doctor field, falling back to the topic (the pack sets
 * topic = doctor name), null when neither names one — an
 * unattributed question belongs to no doctor's list. */
fun ParallelQuestionDto.doctorName(): String? =
    doctor?.trim()?.ifBlank { null } ?: topic?.trim()?.ifBlank { null }

/** Doctor rows (name to real count, pack order — the pack is
 * ordered subject -> doctor -> course newest first) of one
 * Damascus subject. Empty = the subject has no attributed
 * doctors and its screen shows no «حسب الدكاترة» chip. */
fun doctorsFor(
    questions: List<ParallelQuestionDto>,
    subjectName: String
): List<Pair<String, Int>> {
    val key = doctorsSubjectKey(subjectName)
    return questions
        .filter { doctorsSubjectKey(it.subject ?: "") == key }
        .mapNotNull { it.doctorName() }
        .groupingBy { it }
        .eachCount()
        .entries.map { it.key to it.value }
}

/** One doctor's questions inside one subject, in pack order:
 * course newest first, and inside a course the course file's
 * own order (the array order is authoritative; [order] is the
 * recorded file position, never a re-sort key across courses). */
fun doctorQuestionsFor(
    questions: List<ParallelQuestionDto>,
    subjectName: String,
    doctor: String
): List<ParallelQuestionDto> {
    val key = doctorsSubjectKey(subjectName)
    return questions.filter {
        doctorsSubjectKey(it.subject ?: "") == key && it.doctorName() == doctor
    }
}

/** The course tag shown with the question: the course as named
 * in its file, prefixed with «دورة» when the pack recorded only
 * the year/name without the word. Null = no course recorded. */
fun ParallelQuestionDto.courseTag(): String? {
    val name = course?.trim()?.ifBlank { null } ?: return null
    return if (name.startsWith("دورة")) name else "دورة $name"
}

/** A pack question as a quiz question: the same QuestionDto the
 * quiz screen serves for every bank, explanation carried as the
 * structured why-correct text. The doctors pack's zubda rides
 * QuestionDto.zubda (the quiz screen's «الشرح» | «الزبدة» tabs)
 * and its course tag rides QuestionDto.session — the field the
 * quiz card actually displays as a chip (QuizCardParts
 * QuestionMetaChips); QuestionDto.source is not displayed
 * there. Packs without the fields convert exactly as before. */
fun ParallelQuestionDto.toImportantQuestionDto(): QuestionDto = QuestionDto(
    id = id,
    text = stem,
    options = (options ?: emptyList()).map { it ?: "" },
    optionLabels = null,
    correct = correct,
    correctIndices = listOfNotNull(correct),
    explanation = explanation,
    whyCorrect = explanation,
    zubda = zubda?.trim()?.ifBlank { null },
    years = null,
    source = null,
    session = courseTag(),
    topics = listOfNotNull(topic),
    free = null
)
