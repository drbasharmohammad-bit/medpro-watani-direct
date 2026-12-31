package sy.medpro.watani.ui.viewmodel

import sy.medpro.watani.data.DawraSubjectSessions
import sy.medpro.watani.data.ManifestFileEntry

data class UiState(
    val currentTab: AppTab = AppTab.HOME,
    val manifestVersion: String? = null,
    val files: Map<String, ManifestFileEntry> = emptyMap(),
    val isLoadingManifest: Boolean = false,
    val manifestError: String? = null,
    val downloadingPaths: Set<String> = emptySet(),
    /** Live download progress per section path (0f..1f), so a slow
     * section download shows a percentage instead of an endless
     * spinner — the same fix as the library book downloads. */
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val downloadError: String? = null,
    /** «تحميل كل ملفات الدورات» من اللوحة الجانبية (2026-12-23):
     * تقدّم حيّ (منجز/الكل) يظهر على الزر نفسه، ورسالة نتيجة
     * واحدة عند الانتهاء. */
    val downloadAll: DownloadAllState = DownloadAllState(),
    val groupDownloads: Map<String, GroupDownloadState> = emptyMap(),
    val pausedPaths: Set<String> = emptySet(),
    /** تنبيهات أسئلة جديدة وصلت لملفات محمّلة سابقاً، معلّقة
     * حتى يراها الطالب ويغلقها بنفسه (محفوظة على الجهاز). */
    val courseUpdateNotices: List<sy.medpro.watani.data.CourseUpdateNotice> = emptyList(),
    /** Section path whose questions downloaded but whose explanations did
     * not finish prefetching (bundle rule) — the Home error banner offers
     * a retry for this path only, without re-downloading the questions. */
    val explanationFailedPath: String? = null,
    /** 1.2.70 O3: uworld section path whose questions + enrichment
     * landed but whose enrichment FIGURES did not all download —
     * the section is not complete until they do (same bundle-rule
     * mechanism as explanations: banner + targeted retry). */
    val uworldMediaFailedPath: String? = null,
    /** Build 1.2.72 (downloads audit D1): the live «حزمة الإكمال»
     * counter per section path — the bundle phase (explanation
     * shards / UWorld figures) that follows the section file used
     * to run silently; the section card now shows
     * «جارٍ إكمال الشروحات 4/12» while it runs. An entry exists
     * only while that section's bundle phase is running. */
    val bundleProgressByPath: Map<String, sy.medpro.watani.data.BundleCounter> = emptyMap(),
    /** Back-stack of detail screens (Quiz → TopicSelection → … → Home),
     * so back steps through the menus the user came through instead of
     * jumping straight to Home. Cleared on tab switch and on Home. */
    val backStack: List<ScreenState> = emptyList(),
    /** تاريخ التبويبات (1.2.115): التبويب السابق يُدفع قبل كل
     * انتقال، فرجوع النظام من جذر تبويب يعود للتبويب السابق
     * الذي كان فيه الطالب — لا للرئيسية مباشرة. */
    val tabHistory: List<AppTab> = emptyList(),
    /** Device-gate block message (M8), shown as a dialog by MainActivity. */
    val gateMessage: String? = null,
    /** «دورة كاملة» (1.2.26): light per-subject session tables of the
     * downloaded questions/ shards (session name -> question count,
     * in official subject order). Question objects are never held
     * here — a dawra's questions load only when it is opened. */
    val fullDawraInputs: List<DawraSubjectSessions> = emptyList(),
    /** «دورة كاملة» (1.2.32): the same light session tables built
     * from the downloaded standalone dawrat_sessions files instead
     * of the subject shards — one entry per subject present in each
     * downloaded dawra file. A dawra present here is complete on the
     * device from its own file alone. */
    val fullDawraFileInputs: List<DawraSubjectSessions> = emptyList(),
    val fullDawraLoading: Boolean = false,
    /** «حسب السنوات»: مسار ملف سنوات المادة المفتوحة حاليًا، محسوب
     * عند فتح المادة من مسار شاردتها (yearsPathFor) ولا يُعرَض إلا
     * إن وُجد الملف بالمانيفست فعلًا — null لكل مادة بلا ملف سنوات
     * ولكل العائلات الأخرى، فلا وضع «حسب السنوات» عندها إطلاقًا. */
    val subjectYearsPath: String? = null,
    /** 1.2.77 (lag fix 1): the lightweight topic index of the open
     * subject (topic names + counts, session names/years + counts —
     * no question text), read synchronously from prefs when the
     * topic screen opens. The screen renders from this instantly
     * while the full envelope is still unparsed; null while no
     * index was built for these bytes, or between subjects
     * ([openSubject] clears it). */
    val subjectIndex: sy.medpro.watani.data.SubjectIndexEntry? = null,
    val subjectIndexPath: String? = null,
    val screenState: ScreenState = ScreenState.Home
)


/** حالة «تحميل كل ملفات الدورات»: جارٍ أم لا، كم ملفاً نزل
 * من كم، ورسالة النتيجة التي تُعرض مرة واحدة. */
data class DownloadAllState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val message: String? = null
)

/** حالة زر قسم/جامعة واحد: عدّاد ملفات وبايتات حقيقي. */
data class GroupDownloadState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val message: String? = null
)
