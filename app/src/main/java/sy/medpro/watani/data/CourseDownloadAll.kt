package sy.medpro.watani.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * «تحميل الكل» لملفات الدورات + تنبيه الأسئلة الجديدة
 * (أمر المالك 2026-12-23): زر باللوحة الجانبية يحمّل كل
 * ملفات الدورات بضغطة واحدة، وإن نُشرت أسئلة جديدة لملف
 * حمّله الطالب سابقاً يُنبَّه بوضوح باسم المادة وعدد
 * الأسئلة الجديدة — لا تحديث صامت يمرّ دون أن يعرف.
 *
 * ملف دورة = شاردة مادة بالبنك الوطني (`questions/<مادة>.json`)
 * أو مادة جامعية (`dawrat_jami3at/<جامعة>/<مادة>.json`).
 * ملف السنوات التوأم (`<جامعة>_years`) ليس ملفاً مستقلاً هنا:
 * تحميل المادة يسحبه معها زوجاً ذرّياً كما هو قائم، وعدّه
 * وحده كان سيضاعف التنبيه لنفس الأسئلة. `doctorate` خارج
 * العرض بأمر المالك فخارج التحميل الكلي أيضاً، و`private`
 * بلا ملفات بعد.
 *
 * المنطق النقي هنا قابل للاختبار الوحدوي؛ التنزيل نفسه
 * يمرّ بمسار التحميل القائم (تحقق الحجم والبصمة والعدد،
 * وتثبيت ذرّي) فلا يمسّ تقدم الطالب وإجاباته المحفوظة
 * بمخازنها المنفصلة بمفاتيح الأسئلة نفسها.
 */

/** تنبيه واحد: مادة وصلتها أسئلة جديدة فوق ما كان محمّلاً. */
data class CourseUpdateNotice(
    val path: String,
    val displayName: String,
    val oldCount: Int,
    val newCount: Int
) {
    val addedCount: Int get() = (newCount - oldCount).coerceAtLeast(0)
}

private val COURSE_UNIVERSITY_NAMES = mapOf(
    "damascus" to "جامعة دمشق",
    "aleppo" to "جامعة حلب",
    "lattakia" to "جامعة اللاذقية",
    "homs" to "جامعة حمص",
    "hama" to "جامعة حماة",
    "idlib" to "جامعة إدلب",
    "tartus" to "جامعة طرطوس",
    "important" to "دورات هامة للوطني",
    "watani_important" to "دورات هامة للوطني",
    "نماذج وزارية" to "نماذج وزارية"
)

/** True لشاردة مادة دورة أساسية (لا توأم سنوات ولا عائلة أخرى). */
fun isCourseFilePath(path: String): Boolean {
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (!path.endsWith(".json")) return false
    return when {
        parts.size == 2 && parts[0] == "questions" -> true
        parts.size == 3 && parts[0] == "dawrat_jami3at" ->
            !parts[1].endsWith("_years") && parts[1] != "doctorate" && parts[1] != "private"
        else -> false
    }
}

/** اسم المادة كما يعرفه الطالب، مع جامعته إن كانت جامعية. */
fun courseFileDisplayName(path: String): String {
    val parts = path.split('/').filter { it.isNotEmpty() }
    val subject = parts.lastOrNull()?.removeSuffix(".json").orEmpty()
    if (parts.size == 3 && parts[0] == "dawrat_jami3at") {
        val university = COURSE_UNIVERSITY_NAMES[parts[1]] ?: parts[1]
        return "$subject — $university"
    }
    return subject
}

/**
 * خطة «تحميل الكل»: ملفات الدورات التي يحقّ للطالب بها
 * وليست محمّلة محدّثة (حكم الزوج للجامعية: المادة وتوأم
 * سنواتها معاً). المحدّث يُترك، والمقفل بالتفعيل يُترك
 * ويُعدّ وحده ليعرف الطالب لماذا لم ينزل.
 */
data class CourseDownloadPlan(
    val toDownload: List<String>,
    val alreadyCurrent: Int,
    val lockedSkipped: Int
)

fun planCourseDownloads(
    files: Map<String, ManifestFileEntry>,
    downloaded: Collection<DownloadedSectionEntity>,
    entitled: (String) -> Boolean
): CourseDownloadPlan {
    val coursePaths = files.keys.filter { isCourseFilePath(it) }.sorted()
    val toDownload = mutableListOf<String>()
    var current = 0
    var locked = 0
    for (path in coursePaths) {
        if (isSectionPairUpToDate(path, files, downloaded)) {
            current++
        } else if (!entitled(path)) {
            locked++
        } else {
            toDownload += path
        }
    }
    return CourseDownloadPlan(toDownload, current, locked)
}

/**
 * تنبيهات الأسئلة الجديدة: ملف دورة محمّل سابقاً صار عدد
 * أسئلته بالمانيفست أكبر مما على الجهاز. زيادة العدد فقط
 * هي «أسئلة جديدة»؛ تصحيح بنفس العدد يصل صامتاً كما كان.
 */
fun detectCourseUpdateNotices(
    files: Map<String, ManifestFileEntry>,
    downloaded: Collection<DownloadedSectionEntity>
): List<CourseUpdateNotice> = downloaded.mapNotNull { entity ->
    if (!isCourseFilePath(entity.sectionPath)) return@mapNotNull null
    val entry = files[entity.sectionPath] ?: return@mapNotNull null
    val newCount = entry.count ?: return@mapNotNull null
    if (newCount <= entity.count) return@mapNotNull null
    CourseUpdateNotice(
        path = entity.sectionPath,
        displayName = courseFileDisplayName(entity.sectionPath),
        oldCount = entity.count,
        newCount = newCount
    )
}.sortedBy { it.displayName }

/**
 * التنبيهات المعلّقة تبقى على الجهاز حتى يراها الطالب
 * ويغلقها بنفسه: إن أُغلق التطبيق قبل رؤيتها ظهرت عند
 * الفتح التالي، فلا يضيع خبر الأسئلة الجديدة أبداً.
 * نفس المسار يُستبدل لا يُكرَّر (أحدث عدد يفوز).
 */
object CourseUpdateNoticeStore {
    private const val PREFS = "watani_course_update_notices"
    private const val KEY = "pending_json"

    @Synchronized
    fun load(context: Context): List<CourseUpdateNotice> = try {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val path = obj.optString("path")
                if (path.isBlank()) return@mapNotNull null
                CourseUpdateNotice(
                    path = path,
                    displayName = obj.optString("name").ifBlank { courseFileDisplayName(path) },
                    oldCount = obj.optInt("old", 0),
                    newCount = obj.optInt("new", 0)
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** يضيف تنبيهات جديدة فوق المعلّقة ويرجع القائمة الكاملة. */
    @Synchronized
    fun add(context: Context, notices: List<CourseUpdateNotice>): List<CourseUpdateNotice> {
        if (notices.isEmpty()) return load(context)
        val merged = (load(context).associateBy { it.path } +
            notices.associateBy { it.path }).values
            .sortedBy { it.displayName }
        save(context, merged)
        return merged
    }

    @Synchronized
    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }

    private fun save(context: Context, notices: List<CourseUpdateNotice>) {
        val arr = JSONArray()
        notices.forEach { notice ->
            arr.put(
                JSONObject()
                    .put("path", notice.path)
                    .put("name", notice.displayName)
                    .put("old", notice.oldCount)
                    .put("new", notice.newCount)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}
