@file:Suppress("MagicNumber", "LoopWithTooManyJumpStatements") // 1.2.106 download system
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
    val newCount: Int,
    val changedOnly: Boolean = false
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
    // 1.2.114: بنك شرائط تخطيط القلب الكامل ضمن «تحميل الكل».
    val coursePaths = files.keys
        .filter { isCourseFilePath(it) || it == "ecg_ptbxl.json" }
        .sorted()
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
    if (!isCourseFilePath(entity.sectionPath) && !isGroupManagedPath(entity.sectionPath)) {
        return@mapNotNull null
    }
    // Years twin rides with its subject: one notice per subject.
    val parts = entity.sectionPath.split('/')
    if (parts.size == 3 && parts[1].endsWith("_years")) {
        val parent = "dawrat_jami3at/${parts[1].removeSuffix("_years")}/${parts[2]}"
        if (files.containsKey(parent)) return@mapNotNull null
    }
    val entry = files[entity.sectionPath] ?: return@mapNotNull null
    if (!sectionNeedsRefresh(entity, entry) &&
        isSectionPairUpToDate(entity.sectionPath, files, downloaded)
    ) {
        return@mapNotNull null
    }
    val newCount = entry.count ?: entity.count
    CourseUpdateNotice(
        path = entity.sectionPath,
        displayName = courseFileDisplayName(entity.sectionPath),
        oldCount = entity.count,
        newCount = newCount,
        changedOnly = newCount <= entity.count
    )
}.distinctBy { it.path }.sortedBy { it.displayName }

/** Paths owned by a section/university «تحميل الكل / حمّل
 * الجديد» button: never auto-downloaded silently. */
fun isGroupManagedPath(path: String): Boolean =
    path == "cases.json" ||
        (path.startsWith("questions/") && path.endsWith(".json")) ||
        (path.startsWith("uworld/") && path.endsWith(".json")) ||
        (path.startsWith("dawrat_jami3at/") && path.endsWith(".json"))

/** Group key for a path: watani / uworld / cases / uni:<key>. */
fun downloadGroupKeyForPath(path: String): String? = when {
    path == "cases.json" -> "cases"
    path.startsWith("questions/") -> "watani"
    path.startsWith("uworld/") -> "uworld"
    path.startsWith("dawrat_jami3at/") -> {
        val key = path.split('/').getOrNull(1)?.removeSuffix("_years") ?: return null
        if (key == "doctorate" || key == "private") null else "uni:$key"
    }
    else -> null
}

/** Subject paths of one group (years twins ride with their
 * subject; years-only subjects are their own row). */
fun groupSubjectPaths(files: Map<String, ManifestFileEntry>, groupKey: String): List<String> {
    val paths = when {
        groupKey == "watani" -> files.keys.filter {
            it.startsWith("questions/") && it.endsWith(".json")
        }
        groupKey == "uworld" -> files.keys.filter {
            it.startsWith("uworld/") && it.endsWith(".json")
        }
        groupKey == "cases" -> files.keys.filter { it == "cases.json" }
        groupKey.startsWith("uni:") -> {
            val key = groupKey.removePrefix("uni:")
            val subjects = files.keys.filter {
                it.startsWith("dawrat_jami3at/$key/") && it.endsWith(".json")
            }
            val subjectNames = subjects.map { it.substringAfterLast('/') }.toSet()
            val yearsOnly = files.keys.filter {
                it.startsWith("dawrat_jami3at/${key}_years/") && it.endsWith(".json") &&
                    it.substringAfterLast('/') !in subjectNames
            }
            subjects + yearsOnly
        }
        else -> emptyList()
    }
    return paths.sorted()
}

data class GroupDownloadPlan(
    val groupKey: String,
    val toDownload: List<String>,
    val missing: List<String>,
    val stale: List<String>,
    val alreadyCurrent: Int,
    val lockedSkipped: Int,
    val totalBytes: Long
) {
    val hasUpdates: Boolean get() = stale.isNotEmpty()
    val isComplete: Boolean get() = toDownload.isEmpty() && lockedSkipped == 0
}

/** Changed-only plan for one group: current files are never
 * re-downloaded; missing and hash/count-changed files only. */
fun planGroupDownloads(
    files: Map<String, ManifestFileEntry>,
    downloaded: Collection<DownloadedSectionEntity>,
    groupKey: String,
    entitled: (String) -> Boolean
): GroupDownloadPlan {
    val byPath = downloaded.associateBy { it.sectionPath }
    val missing = mutableListOf<String>()
    val stale = mutableListOf<String>()
    var current = 0
    var locked = 0
    for (path in groupSubjectPaths(files, groupKey)) {
        if (isSectionPairUpToDate(path, files, downloaded)) {
            current++
            continue
        }
        if (!entitled(path)) {
            locked++
            continue
        }
        val twin = yearsPathFor(path)
        val anyDownloaded = byPath.containsKey(path) ||
            (twin != null && byPath.containsKey(twin))
        if (anyDownloaded) stale += path else missing += path
    }
    val toDownload = missing + stale
    val totalBytes = toDownload.sumOf { path ->
        val twin = yearsPathFor(path)?.takeIf { files.containsKey(it) }
        (files[path]?.size ?: 0L) + (twin?.let { files[it]?.size } ?: 0L)
    }
    return GroupDownloadPlan(groupKey, toDownload, missing, stale, current, locked, totalBytes)
}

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
                    newCount = obj.optInt("new", 0),
                    changedOnly = obj.optBoolean("changed", false)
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
    fun remove(context: Context, paths: Collection<String>): List<CourseUpdateNotice> {
        val remaining = load(context).filter { it.path !in paths.toSet() }
        if (remaining.isEmpty()) clear(context) else save(context, remaining)
        return remaining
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
                    .put("changed", notice.changedOnly)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}
