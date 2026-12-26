@file:Suppress("TooManyFunctions", "MagicNumber", "ReturnCount") // 1.2.106 download system
package sy.medpro.watani.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import sy.medpro.watani.data.ActivationRevokedException
import sy.medpro.watani.data.DAWRA_SESSIONS_PREFIX
import sy.medpro.watani.data.FullDawraLock
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.yearsPathFor

/**
 * توأم السنوات لقسم جامعي كما يظهر بالمانيفست الحي (مسار +
 * مدخل)، أو null: لا توأم للعائلات الأخرى ولا لملف السنوات
 * نفسه، ولا توأم ما دام مدخله غائبًا عن المانيفست.
 */
private fun MainViewModel.yearsTwinOf(path: String): Pair<String, ManifestFileEntry>? {
    val twinPath = yearsPathFor(path)
    val twinEntry = twinPath?.let { uiStateFlow.value.files[it] }
    return if (twinPath != null && twinEntry != null) twinPath to twinEntry else null
}

/**
 * The repository call behind [downloadSection]: with a years
 * twin, the pair downloads ATOMICALLY via downloadSectionPair
 * (cache audit fix F4, 1.2.45) — both files are staged and
 * fully verified before either is installed, so a twin failure
 * no longer leaves a NEW subject file beside an OLD years file;
 * the working pair on disk stays exactly as it was. The pair
 * progress (subject half, then twin half) is split back onto
 * the two per-path progress slots.
 */
private suspend fun MainViewModel.runSectionDownload(
    path: String,
    entry: ManifestFileEntry,
    twin: Pair<String, ManifestFileEntry>?
): Result<Int> {
    // 1.2.77 (lag fix 4): the copy loop reports progress per 8 KB
    // chunk — ~1,400 reports for one subject — and every report
    // used to rewrite uiStateFlow (a full state copy + broadcast
    // that re-evaluates the composed screens). Emit only when the
    // value moved >= 1% or >= 200 ms elapsed since the last emit
    // (plus always the final 100%), so the bar still moves smoothly
    // while the UI stops churning. Throttle at the state-update
    // point only: buffer size and resume logic are untouched. The
    // initial 0% was already published by downloadSectionBody, so
    // the first emit waits for real movement.
    var lastEmittedAtMs = SystemClock.uptimeMillis()
    var lastEmittedProgress = 0f
    val shouldEmit: (Float) -> Boolean = { progress ->
        val now = SystemClock.uptimeMillis()
        val due = progress >= 1f ||
            progress - lastEmittedProgress >= DOWNLOAD_PROGRESS_MIN_STEP ||
            now - lastEmittedAtMs >= DOWNLOAD_PROGRESS_MIN_INTERVAL_MS
        if (due) {
            lastEmittedProgress = progress
            lastEmittedAtMs = now
        }
        due
    }
    return if (twin != null) {
        repository.downloadSectionPair(path, entry, twin.first, twin.second) { p ->
            if (shouldEmit(p)) {
                uiStateFlow.update { st ->
                    st.copy(
                        downloadingProgress = st.downloadingProgress +
                            (path to (p * 2f).coerceAtMost(1f)) +
                            (twin.first to ((p - 0.5f) * 2f).coerceIn(0f, 1f))
                    )
                }
            }
        }
    } else {
        repository.downloadSection(path, entry) { p ->
            if (shouldEmit(p)) {
                uiStateFlow.update { st -> st.copy(downloadingProgress = st.downloadingProgress + (path to p)) }
            }
        }
    }
}

/**
 * The two synchronous refusals ahead of any download work
 * (extracted from [downloadSection] in the 1.2.71 detekt
 * pass — the gates accreted past its complexity ceiling).
 * True = the tap is fully handled here and no download may
 * start:
 *  - 1.2.49 HARD LOCK: the standalone dawra files
 *    (dawrat_sessions/) belong to the locked «دورة كاملة»
 *    feature — while it is locked they are not downloadable
 *    through any surface; the tap shows the lock message.
 *  - 1.2.71 paywall package (the doctor's order 2 Dec 2026):
 *    a locked subject's DOWNLOAD tap must open the
 *    activation/payment page — the Library model — not start
 *    a download whose only possible outcome was the banner
 *    text «هذا القسم يحتاج كود تفعيل» with no way forward.
 *    The quiz entries already request the prompt through
 *    this same flow; downloads join them here, at the one
 *    choke point every download surface funnels through
 *    (subject cards, the subject screen, the empty-quiz
 *    retry via redownloadSection). Free subjects
 *    (requiresActivation = false) are untouched, and an
 *    activated student downloads exactly as before.
 */
private fun MainViewModel.downloadGateBlocks(path: String): Boolean {
    val dawraLocked = FullDawraLock.isLocked && path.startsWith(DAWRA_SESSIONS_PREFIX)
    val needsActivation = !dawraLocked &&
        WorkerActivationApi.requiresActivation(getApplication<Application>().applicationContext, path) &&
        !WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)
    when {
        dawraLocked -> uiStateFlow.update { it.copy(downloadError = FullDawraLock.LOCK_MESSAGE) }
        needsActivation -> activationPromptRequestsFlow.tryEmit(Unit)
    }
    return dawraLocked || needsActivation
}

internal fun MainViewModel.downloadSectionBody(path: String, entry: ManifestFileEntry) {
    if (downloadGateBlocks(path)) return
    // 1.2.75: a second tap while this path is already downloading
    // is a no-op — two coroutines must never interleave writes
    // to the same .tmp file (including a tap landing during a
    // retry backoff).
    if (uiStateFlow.value.downloadingPaths.contains(path)) return
    // Unified pair download (doctor's spec 23 Nov 2026,
    // all-or-nothing): a university subject whose years twin
    // exists in the manifest downloads BOTH files as ONE
    // operation — the twin is pulled automatically in the same
    // call, and any twin failure fails the whole download, so
    // no surface can ever present a half-downloaded subject
    // (see isSectionPairUpToDate). Every other path keeps the
    // exact single-file behaviour (yearsPathFor is null outside
    // the university family, and null for the years file itself).
    val twin = yearsTwinOf(path)
    val activePaths: Set<String> = setOfNotNull(path, twin?.first)
    val job = viewModelScope.launch {
        uiStateFlow.update {
            it.copy(
                downloadingPaths = it.downloadingPaths + activePaths,
                downloadingProgress = it.downloadingProgress +
                    activePaths.associateWith { 0f },
                pausedPaths = it.pausedPaths - activePaths,
                downloadError = null
            )
        }
        try {
            val result = runSectionDownload(path, entry, twin)
            result.fold(
                onSuccess = { _ ->
                    // Subject state releases immediately after
                    // install: it opens offline now, explanations
                    // continue as separate bundle state.
                    uiStateFlow.update { st ->
                        st.copy(
                            downloadingPaths = st.downloadingPaths - activePaths,
                            downloadingProgress = st.downloadingProgress - activePaths
                        )
                    }
                    val prefetchError = prefetchExplanations(path)
                    // 1.2.70 O3: for uworld sections the bundle also
                    // includes the enrichment FIGURES — the section
                    // is not complete until every uwenrich_media
                    // file its enrichment payload lists is on disk.
                    val mediaError = if (prefetchError == null) {
                        prefetchUworldMedia(path)
                    } else null
                    applyDownloadSuccess(path, activePaths, prefetchError, mediaError)
                },
                onFailure = { error -> applyDownloadFailure(activePaths, error) }
            )
        } finally {
            // 1.2.75: the spinner clears even when the download
            // dies with an Error (not an Exception) — the fold's
            // success/failure updates already cleared these paths,
            // so this is a no-op on the normal path.
            uiStateFlow.update {
                it.copy(
                    downloadingPaths = it.downloadingPaths - activePaths,
                    downloadingProgress = it.downloadingProgress - activePaths
                )
            }
            if (sectionJobs[path]?.isCompleted == true) sectionJobs.remove(path)
        }
    }
    sectionJobs[path] = job
}

internal fun MainViewModel.pauseSectionDownloadBody(path: String) {
    val twin = yearsTwinOf(path)?.first
    sectionJobs[path]?.cancel()
    sectionJobs.remove(path)
    uiStateFlow.update { st ->
        st.copy(
            downloadingPaths = st.downloadingPaths - path - setOfNotNull(twin),
            downloadingProgress = st.downloadingProgress - path - setOfNotNull(twin),
            pausedPaths = st.pausedPaths + path + setOfNotNull(twin),
            downloadError = "أُوقف التحميل مؤقتاً — اضغط استئناف ليكمل من حيث توقف."
        )
    }
}

internal fun MainViewModel.cancelSectionDownloadBody(path: String) {
    val twin = yearsTwinOf(path)?.first
    sectionJobs[path]?.cancel()
    sectionJobs.remove(path)
    uiStateFlow.update { st ->
        st.copy(
            downloadingPaths = st.downloadingPaths - path - setOfNotNull(twin),
            downloadingProgress = st.downloadingProgress - path - setOfNotNull(twin),
            pausedPaths = st.pausedPaths - path - setOfNotNull(twin),
            downloadError = "أُلغي التحميل — ما نزل بقي محفوظاً ويُستأنف عند التحميل مجدداً."
        )
    }
}

internal fun MainViewModel.redownloadSubjectFromScratchBody(path: String) {
    val entry = uiStateFlow.value.files[path] ?: return
    viewModelScope.launch {
        repository.clearSectionCache(path)
        yearsPathFor(path)?.let { repository.clearSectionCache(it) }
        repository.refreshDownloadedSections()
        downloadSection(path, entry)
    }
}

/** The success half of [downloadSection]'s state update (extracted
 * verbatim in batch 5.4): clears the active paths and folds the two
 * bundle-prefetch outcomes into the banner/failure-path fields. */
private fun MainViewModel.applyDownloadSuccess(
    path: String,
    activePaths: Set<String>,
    prefetchError: String?,
    mediaError: String?
) {
    uiStateFlow.update { st ->
        st.copy(
            downloadingPaths = st.downloadingPaths - activePaths,
            downloadingProgress = st.downloadingProgress - activePaths,
            downloadError = mediaError ?: prefetchError
                ?: if (st.explanationFailedPath == path || st.uworldMediaFailedPath == path) {
                    null
                } else st.downloadError,
            explanationFailedPath = if (prefetchError != null) path
                else if (st.explanationFailedPath == path) null else st.explanationFailedPath,
            uworldMediaFailedPath = if (mediaError != null) path
                else if (st.uworldMediaFailedPath == path) null else st.uworldMediaFailedPath
        )
    }
}

/** The failure half of [downloadSection]'s state update (extracted
 * verbatim in batch 5.4): clears the active paths and maps the
 * error to its banner text. */
private fun MainViewModel.applyDownloadFailure(activePaths: Set<String>, error: Throwable) {
    uiStateFlow.update {
        it.copy(
            downloadingPaths = it.downloadingPaths - activePaths,
            downloadingProgress = it.downloadingProgress - activePaths,
            // M3: revocation text stands alone (Arabic,
            // no "download failed" prefix); the prompt
            // itself fires from the repository event.
            downloadError = if (error is ActivationRevokedException) {
                error.localizedMessage
            } else {
                // M14 stays for RAW technical text (English
                // exception strings never reach the UI), but
                // our own Arabic user-facing reasons (the
                // SectionVerification / repository messages)
                // are shown as-is — Fix 1.2.1: masking them
                // made real defects undiagnosable on device
                // (the 1.2 download failures, 10 Nov 2026).
                val reason = error.localizedMessage?.takeIf { m ->
                    m.any { it.code in ARABIC_BLOCK_START..ARABIC_BLOCK_END }
                }
                // Sweep fix M-3: the raw section path
                // (e.g. questions/<subject>.json) is an
                // internal identifier and must never be
                // shown to the student; the banner names
                // the section generically and keeps the
                // Arabic reason when there is one.
                if (reason != null) {
                    "فشل تحميل القسم — $reason"
                } else {
                    "فشل تحميل القسم — تحقق من الاتصال وحاول مجددًا."
                }
            }
        )
    }
}

/**
 * 1.2.70 O5: re-downloads a section by path for the empty-quiz
 * retry — the manifest entry is looked up from the current
 * state (the same entry every download surface uses); a path
 * the manifest no longer carries is a no-op (the empty state
 * then stays a decided dead end, with the subject screen's own
 * download surface behind it).
 */
internal fun MainViewModel.redownloadSectionBody(path: String) {
    val entry = uiStateFlow.value.files[path] ?: return
    downloadSection(path, entry)
}

/**
 * Bank auto-update trigger (build 1.2.21): the bank section/subject
 * screens call this when they are shown, and the installed question
 * banks then refresh silently in the background through
 * [WataniRepository.refreshInstalledBankSections] — the same
 * stale-check the self-loading packs use — without blocking the
 * screen. Sections being downloaded manually right now are
 * excluded so the sweep never races a manual download on the same
 * file; a second trigger while a sweep is running is a no-op.
 */
internal fun MainViewModel.refreshInstalledBanksInBackgroundBody() {
    if (bankRefreshRunning) return
    bankRefreshRunning = true
    viewModelScope.launch {
        try {
            val manifest = repository.fetchManifest().getOrNull()
            if (manifest?.files != null) {
                uiStateFlow.update {
                    it.copy(manifestVersion = manifest.version, files = manifest.files)
                }
            }
            val notices = repository.refreshInstalledBankSections(
                excludePaths = uiStateFlow.value.downloadingPaths
            )
            showCourseUpdateNotices(notices)
            if (notices.isNotEmpty()) {
                val context = getApplication<Application>().applicationContext
                val groups = notices.groupBy {
                    sy.medpro.watani.data.downloadGroupKeyForPath(it.path) ?: "watani"
                }
                groups.forEach { (group, groupNotices) ->
                    sy.medpro.watani.notify.ContentUpdateNotifications.notifyOnce(
                        context,
                        uiStateFlow.value.manifestVersion,
                        groupLabelOf(group),
                        groupNotices.size,
                        groupNotices.joinToString(",") { it.path }
                    )
                }
            }
        } catch (_: Exception) {
            // Silent by contract: a failed sweep keeps every
            // working copy and surfaces nothing.
        } finally {
            bankRefreshRunning = false
        }
    }
}

/** Retries only the figure prefetch for the failed uworld
 * path — questions and enrichment are never re-downloaded. */
internal fun MainViewModel.retryUworldMediaPrefetchBody() {
    val path = uiStateFlow.value.uworldMediaFailedPath ?: return
    viewModelScope.launch {
        val error = prefetchUworldMedia(path)
        uiStateFlow.update { st ->
            st.copy(
                downloadError = if (error != null) error
                    else if (st.uworldMediaFailedPath == path) null else st.downloadError,
                uworldMediaFailedPath = if (error != null) path
                    else if (st.uworldMediaFailedPath == path) null else st.uworldMediaFailedPath
            )
        }
    }
}

/** Retries only the explanation prefetch for the failed path — the
 * questions are already on disk and are never re-downloaded. */
internal fun MainViewModel.retryExplanationPrefetchBody() {
    val path = uiStateFlow.value.explanationFailedPath ?: return
    viewModelScope.launch {
        val error = prefetchExplanations(path)
        uiStateFlow.update { st ->
            st.copy(
                downloadError = if (error != null) error
                    else if (st.explanationFailedPath == path) null else st.downloadError,
                explanationFailedPath = if (error != null) path
                    else if (st.explanationFailedPath == path) null else st.explanationFailedPath
            )
        }
    }
}

/** يعرض تنبيهات الأسئلة الجديدة ويحفظها معلّقة حتى يغلقها الطالب. */
internal fun MainViewModel.showCourseUpdateNotices(
    notices: List<sy.medpro.watani.data.CourseUpdateNotice>
) {
    if (notices.isEmpty()) return
    val context = getApplication<Application>().applicationContext
    val pending = sy.medpro.watani.data.CourseUpdateNoticeStore.add(context, notices)
    uiStateFlow.update { it.copy(courseUpdateNotices = pending) }
}

/** أغلق الطالب التنبيه بنفسه: يُمسح المعلّق فلا يعود. */
internal fun MainViewModel.dismissCourseUpdateNoticesBody() {
    val context = getApplication<Application>().applicationContext
    sy.medpro.watani.data.CourseUpdateNoticeStore.clear(context)
    uiStateFlow.update { it.copy(courseUpdateNotices = emptyList()) }
}

internal fun MainViewModel.dismissDownloadAllMessageBody() {
    uiStateFlow.update { it.copy(downloadAll = it.downloadAll.copy(message = null)) }
}

/**
 * مراقبة الأسئلة الجديدة والتطبيق مفتوح (2026-12-23): فحص
 * دوري كل نصف ساعة فوق فحص فتح شاشات البنك، فمن كان داخل
 * التطبيق وقت نشر أسئلة جديدة لملف حمّله يصله التنبيه
 * دون أن يغلق ويفتح. الفشل صامت والنسخة العاملة تبقى.
 */
internal fun MainViewModel.startCourseUpdateWatchBody() {
    viewModelScope.launch {
        // تنبيهات معلّقة من جلسة سابقة تظهر فور الفتح.
        val context = getApplication<Application>().applicationContext
        val pending = sy.medpro.watani.data.CourseUpdateNoticeStore.load(context)
        if (pending.isNotEmpty()) {
            uiStateFlow.update { it.copy(courseUpdateNotices = pending) }
        }
        // فحص أول بعد الفتح بقليل (حارس bankRefreshRunning
        // يمنع التكرار مع فحص شاشات البنك)، ثم كل نصف ساعة.
        kotlinx.coroutines.delay(COURSE_UPDATE_FIRST_CHECK_MS)
        while (true) {
            refreshInstalledBanksInBackground()
            kotlinx.coroutines.delay(COURSE_UPDATE_WATCH_MS)
        }
    }
}

private const val COURSE_UPDATE_WATCH_MS = 30L * 60L * 1000L
private const val COURSE_UPDATE_FIRST_CHECK_MS = 5_000L
private const val DOWNLOAD_ALL_CONCURRENCY = 3

/**
 * «تحميل كل ملفات الدورات» بضغطة واحدة من اللوحة الجانبية
 * (أمر المالك 2026-12-23): مانيفست حيّ أولاً، ثم كل ملف
 * دورة يحقّ للطالب به وليس محمّلاً محدّثاً ينزل بمسار
 * التحميل القائم نفسه (زوج السنوات ذرّياً، تحقق كامل،
 * وإكمال الشروحات)، بتقدّم حيّ على الزر وإيقاف بضغطة
 * ثانية. المحدّث لا يُعاد، والمقفل بالتفعيل يُتخطّى
 * ويُقال عدده، وفشل ملف لا يوقف الباقي. تحديث ملف محمّل
 * سابقاً زاد عدد أسئلته يُنبَّه به كالفحص الدوري تماماً،
 * وإجابات الطالب وتقدمه بمخازنهما لا يمسّهما التنزيل.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod") // one cohesive download-all flow
internal fun MainViewModel.downloadAllCourseFilesBody() {
    if (uiStateFlow.value.downloadAll.running) {
        downloadAllJob?.cancel()
        uiStateFlow.update {
            it.copy(
                downloadAll = it.downloadAll.copy(
                    running = false, paused = true,
                    message = "أُوقف تحميل الكل مؤقتاً — اضغط مجدداً للاستئناف من حيث توقف."
                )
            )
        }
        return
    }
    downloadAllJob = viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        uiStateFlow.update {
            it.copy(downloadAll = DownloadAllState(running = true, paused = false))
        }
        try {
            val manifest = repository.fetchManifest().getOrNull()
            val files = manifest?.files
            if (files.isNullOrEmpty()) {
                finishDownloadAll("تعذّر جلب فهرس الملفات — تحقق من الاتصال وحاول مجددًا.")
                return@launch
            }
            uiStateFlow.update {
                it.copy(manifestVersion = manifest.version, files = files)
            }
            val downloaded = repository.downloadedSectionsState.value
            val activated = WorkerActivationApi.isActivated(context)
            val plan = sy.medpro.watani.data.planCourseDownloads(files, downloaded) { path ->
                activated || !WorkerActivationApi.requiresActivation(context, path)
            }
            if (plan.toDownload.isEmpty()) {
                finishDownloadAll(
                    if (plan.lockedSkipped > 0) {
                        "كل ملفات الدورات المفتوحة لك محمّلة ومحدّثة. " +
                            "${plan.lockedSkipped} ملفاً يحتاج تفعيل الحساب."
                    } else {
                        "كل ملفات الدورات محمّلة عندك ومحدّثة — لا جديد ينزل."
                    }
                )
                return@launch
            }
            val totalBytes = plan.toDownload.sumOf { path ->
                val twin = yearsPathFor(path)
                (files[path]?.size ?: 0L) + (twin?.let { files[it]?.size } ?: 0L)
            }
            if (!sy.medpro.watani.data.DiskSpace.hasRoomFor(context.filesDir, totalBytes)) {
                finishDownloadAll(sy.medpro.watani.data.DiskSpace.INSUFFICIENT_MESSAGE)
                return@launch
            }
            val pendingNotices = sy.medpro.watani.data
                .detectCourseUpdateNotices(files, downloaded)
                .associateBy { it.path }
            uiStateFlow.update {
                it.copy(
                    downloadAll = DownloadAllState(
                        running = true, done = 0, total = plan.toDownload.size,
                        doneBytes = 0L, totalBytes = totalBytes
                    )
                )
            }
            val progressByPath = mutableMapOf<String, Float>()
            val donePaths = mutableSetOf<String>()
            fun publishAll() {
                val doneBytes = plan.toDownload.sumOf { path ->
                    val twin = yearsPathFor(path)?.takeIf { files.containsKey(it) }
                    val total = (files[path]?.size ?: 0L) +
                        (twin?.let { files[it]?.size } ?: 0L)
                    if (path in donePaths) total
                    else ((progressByPath[path] ?: 0f) * total).toLong()
                }
                uiStateFlow.update { st ->
                    st.copy(
                        downloadAll = st.downloadAll.copy(
                            done = donePaths.size,
                            doneBytes = doneBytes.coerceAtMost(totalBytes),
                            totalBytes = totalBytes
                        )
                    )
                }
            }
            val semaphore = kotlinx.coroutines.sync.Semaphore(DOWNLOAD_ALL_CONCURRENCY)
            val outcomes = kotlinx.coroutines.coroutineScope {
                plan.toDownload.map { path ->
                    async {
                        semaphore.withPermit {
                            val ok = downloadOneCourseFile(path, files) { fraction ->
                                synchronized(progressByPath) {
                                    progressByPath[path] = fraction.coerceAtMost(0.99f)
                                }
                                publishAll()
                            }
                            synchronized(progressByPath) {
                                if (ok) donePaths += path
                            }
                            publishAll()
                            path to ok
                        }
                    }
                }.awaitAll()
            }
            val succeeded = outcomes.filter { it.second }.map { it.first }
            val failed = outcomes.size - succeeded.size
            showCourseUpdateNotices(
                pendingNotices.values.filter { it.path in succeeded.toSet() }
            )
            finishDownloadAll(
                buildString {
                    append("نزل ${succeeded.size} ملفاً من ملفات الدورات")
                    if (plan.alreadyCurrent > 0) {
                        append("، و${plan.alreadyCurrent} كان محمّلاً محدّثاً")
                    }
                    if (plan.lockedSkipped > 0) {
                        append("، و${plan.lockedSkipped} يحتاج تفعيل الحساب")
                    }
                    if (failed > 0) {
                        append("، وتعذّر $failed — أعد الضغط لإكماله")
                    }
                    append(".")
                }
            )
        } catch (_: kotlinx.coroutines.CancellationException) {
            uiStateFlow.update {
                it.copy(
                    downloadAll = it.downloadAll.copy(
                        running = false, paused = true,
                        message = "أُوقف تحميل الكل مؤقتاً — اضغط مجدداً للاستئناف من حيث توقف."
                    )
                )
            }
            throw kotlinx.coroutines.CancellationException()
        } catch (_: Exception) {
            finishDownloadAll("تعذّر إكمال تحميل الكل — تحقق من الاتصال وأعد الضغط لإكمال الباقي.")
        }
    }
}

private fun MainViewModel.finishDownloadAll(message: String) {
    uiStateFlow.update {
        it.copy(
            downloadAll = it.downloadAll.copy(running = false, message = message)
        )
    }
}

/** ملف دورة واحد بمسار التحميل القائم: زوج السنوات ذرّياً
 * إن وُجد، ثم إكمال الشروحات كقاعدة الحزمة. */
internal suspend fun MainViewModel.downloadOneCourseFile(
    path: String,
    files: Map<String, ManifestFileEntry>,
    onProgress: (Float) -> Unit = {}
): Boolean {
    val entry = files[path] ?: return false
    val twinPath = yearsPathFor(path)?.takeIf { files.containsKey(it) }
    val twinEntry = twinPath?.let { files[it] }
    val result = if (twinPath != null && twinEntry != null) {
        repository.downloadSectionPair(path, entry, twinPath, twinEntry, onProgress)
    } else {
        repository.downloadSection(path, entry, onProgress)
    }
    if (result.isFailure) return false
    // الشروحات جزء من اكتمال الملف؛ فشلها لا يلغي الأسئلة
    // النازلة، والضغطة التالية تكملها لأن الملف يبقى غير مكتمل
    // بلا شروحاته عند فحص الحزمة القائم.
    prefetchExplanations(path)
    return true
}

internal fun groupLabelOf(groupKey: String): String = when {
    groupKey == "watani" -> "دورات الوطني"
    groupKey == "uworld" -> "UWorld"
    groupKey == "cases" -> "الحالات السريرية"
    groupKey.startsWith("uni:") -> "دورات الجامعة"
    else -> "الدورات"
}

private fun MainViewModel.setGroupState(groupKey: String, state: GroupDownloadState) {
    uiStateFlow.update { it.copy(groupDownloads = it.groupDownloads + (groupKey to state)) }
}

/** زر قسم/جامعة واحد: ينزّل الناقص والمتغير فقط، بعدّاد
 * ملفات وبايتات حقيقي، وإيقاف مؤقت يستأنف بالـRange. */
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun MainViewModel.downloadGroupBody(groupKey: String, label: String) {
    if (uiStateFlow.value.groupDownloads[groupKey]?.running == true) return
    groupJobs[groupKey] = viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        setGroupState(groupKey, GroupDownloadState(running = true))
        try {
            val manifest = repository.fetchManifest().getOrNull()
            val files = manifest?.files
            if (files.isNullOrEmpty()) {
                setGroupState(
                    groupKey,
                    GroupDownloadState(message = "تعذّر جلب فهرس الملفات — تحقق من الاتصال وحاول مجددًا.")
                )
                return@launch
            }
            uiStateFlow.update { it.copy(manifestVersion = manifest.version, files = files) }
            val downloaded = repository.downloadedSectionsState.value
            val activated = WorkerActivationApi.isActivated(context)
            val plan = sy.medpro.watani.data.planGroupDownloads(files, downloaded, groupKey) { path ->
                activated || !WorkerActivationApi.requiresActivation(context, path)
            }
            if (plan.toDownload.isEmpty()) {
                setGroupState(
                    groupKey,
                    GroupDownloadState(
                        message = if (plan.lockedSkipped > 0) {
                            "كل المفتوح لك في $label محمّل ومحدّث. ${plan.lockedSkipped} ملفاً يحتاج تفعيل الحساب."
                        } else {
                            "كل مواد $label محمّلة ومحدّثة — لا جديد ينزل."
                        }
                    )
                )
                return@launch
            }
            if (!sy.medpro.watani.data.DiskSpace.hasRoomFor(context.filesDir, plan.totalBytes)) {
                setGroupState(
                    groupKey,
                    GroupDownloadState(message = sy.medpro.watani.data.DiskSpace.INSUFFICIENT_MESSAGE)
                )
                return@launch
            }
            val fileBytes = plan.toDownload.associateWith { path ->
                val twin = yearsPathFor(path)?.takeIf { files.containsKey(it) }
                (files[path]?.size ?: 0L) + (twin?.let { files[it]?.size } ?: 0L)
            }
            val progressByPath = mutableMapOf<String, Float>()
            val donePaths = mutableSetOf<String>()
            fun publish() {
                val doneBytes = plan.toDownload.sumOf { path ->
                    val total = fileBytes[path] ?: 0L
                    when {
                        path in donePaths -> total
                        else -> ((progressByPath[path] ?: 0f) * total).toLong()
                    }
                }
                setGroupState(
                    groupKey,
                    GroupDownloadState(
                        running = true,
                        doneFiles = donePaths.size,
                        totalFiles = plan.toDownload.size,
                        doneBytes = doneBytes.coerceAtMost(plan.totalBytes),
                        totalBytes = plan.totalBytes
                    )
                )
            }
            // Partial bytes already on disk count from the start.
            plan.toDownload.forEach { path ->
                val twin = yearsPathFor(path)?.takeIf { files.containsKey(it) }
                val partial = repository.sectionTempBytes(path) +
                    (twin?.let { repository.sectionTempBytes(it) } ?: 0L)
                val total = fileBytes[path] ?: 0L
                if (total > 0 && partial > 0) {
                    progressByPath[path] = (partial.toFloat() / total).coerceAtMost(0.99f)
                }
            }
            publish()
            val semaphore = kotlinx.coroutines.sync.Semaphore(DOWNLOAD_ALL_CONCURRENCY)
            val outcomes = kotlinx.coroutines.coroutineScope {
                plan.toDownload.map { path ->
                    async {
                        semaphore.withPermit {
                            val ok = downloadOneCourseFile(path, files) { fraction ->
                                synchronized(progressByPath) {
                                    progressByPath[path] = fraction.coerceAtMost(0.99f)
                                }
                                publish()
                            }
                            synchronized(progressByPath) {
                                if (ok) donePaths += path
                            }
                            publish()
                            path to ok
                        }
                    }
                }.awaitAll()
            }
            val succeeded = outcomes.filter { it.second }.map { it.first }
            val failed = outcomes.size - succeeded.size
            if (succeeded.isNotEmpty()) {
                val remaining = sy.medpro.watani.data.CourseUpdateNoticeStore
                    .remove(context, succeeded)
                uiStateFlow.update { it.copy(courseUpdateNotices = remaining) }
            }
            setGroupState(
                groupKey,
                GroupDownloadState(
                    doneFiles = succeeded.size,
                    totalFiles = plan.toDownload.size,
                    doneBytes = if (failed == 0) plan.totalBytes else
                        uiStateFlow.value.groupDownloads[groupKey]?.doneBytes ?: 0L,
                    totalBytes = plan.totalBytes,
                    message = buildString {
                        append("نزل ${succeeded.size} ملفاً في $label")
                        if (plan.alreadyCurrent > 0) append("، و${plan.alreadyCurrent} كان محدّثاً")
                        if (plan.lockedSkipped > 0) append("، و${plan.lockedSkipped} يحتاج تفعيل الحساب")
                        if (failed > 0) append("، وتعذّر $failed — اضغط مجدداً لإكماله من حيث توقف")
                        append(".")
                    }
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            val current = uiStateFlow.value.groupDownloads[groupKey]
            setGroupState(
                groupKey,
                (current ?: GroupDownloadState()).copy(
                    running = false, paused = true,
                    message = "أُوقف التحميل مؤقتاً — اضغط استئناف ليكمل من حيث توقف."
                )
            )
            throw e
        } catch (_: Exception) {
            setGroupState(
                groupKey,
                GroupDownloadState(message = "تعذّر إكمال التحميل — تحقق من الاتصال واضغط مجدداً للإكمال.")
            )
        } finally {
            if (groupJobs[groupKey]?.isCompleted == true) groupJobs.remove(groupKey)
        }
    }
}

internal fun MainViewModel.pauseGroupBody(groupKey: String) {
    groupJobs[groupKey]?.cancel()
}

internal fun MainViewModel.cancelGroupBody(groupKey: String) {
    groupJobs[groupKey]?.cancel()
    groupJobs.remove(groupKey)
    setGroupState(
        groupKey,
        GroupDownloadState(message = "أُلغي التحميل — ما نزل بقي محفوظاً ويُستأنف عند التحميل مجدداً.")
    )
}
