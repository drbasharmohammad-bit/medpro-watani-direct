package sy.medpro.watani.ui.medsearch

/**
 * «بحث طبي عالمي» (1.2.85) — نماذج الشاشة وعقدها مع الخادم.
 *
 * المحتوى إنجليزي كما هو من مصادره العالمية الحرة تجارياً مع ذكر
 * المصدر في كل نتيجة: نشرات الأدوية من DailyMed + openFDA (نطاق عام
 * أمريكي)، الأبحاث من Europe PMC (ملخصات ونص كامل مفتوح)، الأمراض
 * النادرة من Orphadata (CC BY 4.0) وعلامات HPO (CC BY). لا مصدر
 * غير تجاري الترخيص هنا أبداً.
 *
 * العقد الكامل موثق في docs/MEDSEARCH_CONTRACT.md، وجهة الخادم
 * الجاهزة للنشر في server/medsearch/medsearch-worker.js (ينشرها
 * المنسق داخل بوابة watani-api الحالية، لا من هنا).
 */

/** تبويبات البحث الثلاثة + بحث العلامات المساعد لتبويب النادرة. */
enum class MedSearchTab(val wireName: String, val titleAr: String, val hintEn: String) {
    DRUGS("drugs", "أدوية", "Drug name, e.g. metformin"),
    RESEARCH("research", "أبحاث", "Topic, e.g. heart failure SGLT2"),
    RARE("rare", "أمراض نادرة", "Disease name, e.g. Marfan syndrome")
}

/** أقسام نشرة الدواء كما يعيدها الخادم (نص إنجليزي من النشرة). */
data class DrugSections(
    val indications: String?,
    val dosage: String?,
    val contraindications: String?,
    val warnings: String?,
    val adverseReactions: String?,
    val drugInteractions: String?
) {
    /** الأقسام الموجودة فعلاً بعناوينها الإنجليزية، بترتيب العرض. */
    fun present(): List<Pair<String, String>> = listOfNotNull(
        indications?.let { "Indications and usage" to it },
        dosage?.let { "Dosage and administration" to it },
        contraindications?.let { "Contraindications" to it },
        warnings?.let { "Warnings and precautions" to it },
        adverseReactions?.let { "Adverse reactions" to it },
        drugInteractions?.let { "Drug interactions" to it }
    )
}

data class DrugResult(
    val id: String,
    val name: String,
    val genericName: String?,
    val labeler: String?,
    val publishedDate: String?,
    val boxedWarning: String?,
    val sections: DrugSections,
    val source: String,
    val sourceUrl: String?
)

data class ResearchResult(
    val id: String,
    val title: String,
    val authors: String?,
    val journal: String?,
    val year: String?,
    val abstractText: String?,
    val isOpenAccess: Boolean,
    val fullTextUrl: String?,
    val doi: String?,
    val source: String
)

data class RareResult(
    val orphaCode: String,
    val name: String,
    val synonyms: List<String>,
    val definition: String?,
    val prevalence: String?,
    val inheritance: String?,
    val ageOfOnset: String?,
    val matchedSigns: List<String>,
    val source: String,
    val sourceUrl: String?
)

/** علامة HPO واحدة يختارها الطالب لبناء بحث بالأعراض. */
data class SignTerm(
    val id: String,
    val name: String,
    val source: String
)

/** مغلف رد الخادم الموحد لكل التبويبات. */
data class MedSearchEnvelope<T>(
    val query: String,
    val cachedOnServer: Boolean,
    val fetchedAt: Long,
    val results: List<T>
)

/** أخطاء البحث كما تصل الشاشة — كل حالة لها رسالة عربية واضحة. */
sealed interface MedSearchError {
    /** لا اتصال أو انتهت المهلة. */
    data object Offline : MedSearchError

    /** الجلسة غير متاحة (لا مستخدم مسجل أو تعذر التوكن). */
    data object NotSignedIn : MedSearchError

    /** الخادم لم ينشر نقاط البحث بعد (404 من البوابة). */
    data object NotDeployed : MedSearchError

    /** تجاوز حد الطلبات على الخادم. */
    data object RateLimited : MedSearchError

    /** المصدر العالمي تعذر مؤقتاً أو رد الخادم غير مفهوم. */
    data object Upstream : MedSearchError
}

sealed interface MedSearchOutcome<out T> {
    /** [rawBody] is kept verbatim so the phone cache can replay
     * this exact answer offline through the same parser. */
    data class Success<T>(
        val envelope: MedSearchEnvelope<T>,
        val rawBody: String
    ) : MedSearchOutcome<T>
    data class Failure(val error: MedSearchError) : MedSearchOutcome<Nothing>
}
