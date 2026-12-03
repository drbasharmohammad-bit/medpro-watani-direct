package sy.medpro.watani.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import sy.medpro.watani.data.ActivationRevokedException
import sy.medpro.watani.data.CasesEnvelope
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.DAWRA_SESSIONS_PREFIX
import sy.medpro.watani.data.DawraSubjectSessions
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.FullDawraLock
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.SectionIndex
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.UworldEnglishDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.YearsEnvelope
import sy.medpro.watani.data.buildDawraQuiz
import sy.medpro.watani.data.buildDawraQuizFromRecords
import sy.medpro.watani.data.dawraSessionInputs
import sy.medpro.watani.data.dawraSessionPath
import sy.medpro.watani.data.explanationsIncompleteMessage
import sy.medpro.watani.data.officialSubjectRank
import sy.medpro.watani.data.prefetchConceptImagesResilient
import sy.medpro.watani.data.questionsForYear
import sy.medpro.watani.data.uworldMediaIncompleteMessage
import sy.medpro.watani.data.yearsPathFor
import sy.medpro.watani.ui.quiz.withUworldEnglish

enum class AppTab(val title: String) {
    HOME("الرئيسية"),
    BANK("بنك الأسئلة"),
    UNIVERSITIES("الجامعات"),
    UWORLD("UWorld"),
    CASES("المريض الافتراضي"),
    LIBRARY("المكتبة"),
    FIRSTAID("First Aid - Med Pro"),
    DAVIDSON("Davidson"),
    LEADERBOARD("الصدارة"),
    TOOLS("أدوات")
}

sealed class ScreenState {
    object Home : ScreenState()
    data class TopicSelection(val path: String, val subjectName: String) : ScreenState()
    data class UniversitySubjects(val universityKey: String, val universityName: String) : ScreenState()
    data class Quiz(
        val title: String,
        val questions: List<QuestionDto>,
        /** Section path the quiz was opened from (share-card
         * subject-label fallback). */
        val sourcePath: String? = null,
        /** Envelope subject_name when known (share-card subject label). */
        val subjectName: String? = null,
        /** English-bank quizzes (questions_en/): stems/options render
         * LTR while chrome and explanations stay RTL (Nov 2026). */
        val ltr: Boolean = false,
        /** «دورة كاملة» (1.2.26): per-subject spans over the flat
         * question list of an assembled full-dawra quiz. Empty for
         * every ordinary quiz — QuizScreen then renders exactly as
         * before (no separators, no per-subject results card). */
        val sections: List<QuizSectionSpan> = emptyList(),
        /** UWorld enrichment (1.2.63): responder statistics + original
         * figures per question id, loaded only for uworld/ quizzes.
         * Empty for every other bank. */
        val enrichment: Map<String, UworldEnrichDto> = emptyMap(),
        /** UWorld English sidecar (1.2.65): the proven English
         * original per question id (uworlden/), loaded only for
         * uworld/ quizzes. Questions without a record stay Arabic
         * in both views. Empty for every other bank. */
        val english: Map<String, UworldEnglishDto> = emptyMap(),
        /** The pristine Arabic question list of a UWorld quiz: the
         * language toggle re-derives the rendered list from it, so
         * switching back restores the Arabic exactly. */
        val baseQuestions: List<QuestionDto> = emptyList(),
        /** UWorld quiz display language (1.2.65): true = Arabic
         * (the default); false = English where a record exists. */
        val uwLangAr: Boolean = true
    ) : ScreenState()
    /** «دورة كاملة» (1.2.26): the named-dawra list, assembled from
     * the downloaded questions/ shards. */
    object FullDawraList : ScreenState()
    /** «دورة كاملة» (1.2.26): one dawra's assembly/coverage detail. */
    data class FullDawraDetail(val dawraName: String) : ScreenState()
    data class CasePlayer(val caseItem: ClinicalCaseDto) : ScreenState()
    /** «ادرس مع ميد برو» unit page opened from a quiz question's
     * «شرح فكرة هالسؤال» link (build 1.2.13) — the Library entry
     * point navigates inside LibraryScreen itself; this state is
     * only the cross-screen path from QuizScreen, and back returns
     * to the quiz through the shared back stack. */
    data class ConceptUnit(val unitId: String) : ScreenState()
}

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
    val screenState: ScreenState = ScreenState.Home
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WataniRepository(application)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val downloadedSections: StateFlow<List<DownloadedSectionEntity>> = repository.downloadedSectionsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    init {
        // Cache-first manifest seed (cache audit fix F1, 1.2.45):
        // the signed manifest cached on disk from the last session
        // fills the section lists SYNCHRONOUSLY, before any network
        // answer — a cold start on a black network no longer sits
        // behind the «جاري جلب الفهرس» spinner for up to the 60 s
        // connect timeout while a complete manifest sits on disk.
        // The fetch below still runs as the background refresh: its
        // success replaces the seed, its failure leaves it standing
        // (and the failure path's registry fallback only applies
        // when files are still empty, i.e. no seed existed).
        // 1.2.70 M2: the synchronous seed is now the MINIATURE seed
        // (version + section names only — a tiny raw file), and the
        // FULL cached manifest (decrypt + Moshi parse of the whole
        // encrypted cache) loads on Dispatchers.IO and replaces the
        // seed when it lands. Before M2, init decrypted and parsed
        // the entire manifest synchronously on the main thread.
        repository.cachedManifestSeed()?.let { seed ->
            _uiState.update {
                it.copy(
                    manifestVersion = seed.version,
                    files = seed.files ?: emptyMap()
                )
            }
        }
        viewModelScope.launch {
            repository.loadCachedManifestAsync()?.let { cached ->
                _uiState.update {
                    it.copy(
                        manifestVersion = cached.version,
                        files = cached.files ?: emptyMap()
                    )
                }
            }
        }
        fetchManifest()
    }

    fun fetchManifest() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingManifest = true, manifestError = null) }
            val result = repository.fetchManifest()
            result.fold(
                onSuccess = { manifest ->
                    _uiState.update {
                        it.copy(
                            isLoadingManifest = false,
                            manifestVersion = manifest.version,
                            files = manifest.files ?: emptyMap()
                        )
                    }
                },
                onFailure = { error ->
                    // Offline-activation fix (Nov 2026, doctor's order):
                    // when the manifest cannot be fetched at all (no
                    // network and no cache) but sections are already
                    // downloaded, show them from the local registry so an
                    // activated account works offline instead of hitting
                    // the "connection error" wall. The error is still
                    // reported (banner), and a previously loaded manifest
                    // is never replaced by the registry.
                    val fallbackFiles = if (_uiState.value.files.isEmpty()) {
                        downloadedSections.value.associate { entity ->
                            entity.sectionPath to ManifestFileEntry(
                                hash = entity.hash,
                                size = null,
                                count = entity.count,
                                version = entity.version
                            )
                        }
                    } else {
                        _uiState.value.files
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingManifest = false,
                            manifestError = error.localizedMessage ?: "تعذر جلب الفهرس",
                            files = fallbackFiles
                        )
                    }
                }
            )
        }
    }

    fun setTab(tab: AppTab) {
        _uiState.update {
            it.copy(
                currentTab = tab,
                backStack = emptyList(),
                screenState = ScreenState.Home,
                subjectYearsPath = null
            )
        }
    }

    /**
     * توأم السنوات لقسم جامعي كما يظهر بالمانيفست الحي (مسار +
     * مدخل)، أو null: لا توأم للعائلات الأخرى ولا لملف السنوات
     * نفسه، ولا توأم ما دام مدخله غائبًا عن المانيفست.
     */
    private fun yearsTwinOf(path: String): Pair<String, ManifestFileEntry>? {
        val twinPath = yearsPathFor(path)
        val twinEntry = twinPath?.let { _uiState.value.files[it] }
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
    private suspend fun runSectionDownload(
        path: String,
        entry: ManifestFileEntry,
        twin: Pair<String, ManifestFileEntry>?
    ): Result<Int> {
        return if (twin != null) {
            repository.downloadSectionPair(path, entry, twin.first, twin.second) { p ->
                _uiState.update { st ->
                    st.copy(
                        downloadingProgress = st.downloadingProgress +
                            (path to (p * 2f).coerceAtMost(1f)) +
                            (twin.first to ((p - 0.5f) * 2f).coerceIn(0f, 1f))
                    )
                }
            }
        } else {
            repository.downloadSection(path, entry) { p ->
                _uiState.update { st -> st.copy(downloadingProgress = st.downloadingProgress + (path to p)) }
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
    private fun downloadGateBlocks(path: String): Boolean {
        val dawraLocked = FullDawraLock.isLocked && path.startsWith(DAWRA_SESSIONS_PREFIX)
        val needsActivation = !dawraLocked &&
            WorkerActivationApi.requiresActivation(path) &&
            !WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)
        when {
            dawraLocked -> _uiState.update { it.copy(downloadError = FullDawraLock.LOCK_MESSAGE) }
            needsActivation -> _activationPromptRequests.tryEmit(Unit)
        }
        return dawraLocked || needsActivation
    }

    fun downloadSection(path: String, entry: ManifestFileEntry) {
        if (downloadGateBlocks(path)) return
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
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingPaths = it.downloadingPaths + activePaths,
                    downloadingProgress = it.downloadingProgress +
                        activePaths.associateWith { 0f },
                    downloadError = null
                )
            }
            val result = runSectionDownload(path, entry, twin)
            result.fold(
                onSuccess = { _ ->
                    // Bundle rule: a section download is not complete until
                    // its explanations are on the device too.
                    val prefetchError = prefetchExplanations(path)
                    // 1.2.70 O3: for uworld sections the bundle also
                    // includes the enrichment FIGURES — the section
                    // is not complete until every uwenrich_media
                    // file its enrichment payload lists is on disk.
                    val mediaError = if (prefetchError == null) {
                        prefetchUworldMedia(path)
                    } else null
                    _uiState.update { st ->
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
                },
                onFailure = { error ->
                    _uiState.update {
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
    fun redownloadSection(path: String) {
        val entry = _uiState.value.files[path] ?: return
        downloadSection(path, entry)
    }

    /** Reloads the downloaded list after an external wipe (sign-out,
     * deactivation, revocation) so badges stop showing wiped sections. */
    fun refreshDownloadedSections() {
        repository.refreshDownloadedSections()
    }

    private var bankRefreshRunning = false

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
    fun refreshInstalledBanksInBackground() {
        if (bankRefreshRunning) return
        bankRefreshRunning = true
        viewModelScope.launch {
            try {
                repository.refreshInstalledBankSections(
                    excludePaths = _uiState.value.downloadingPaths
                )
            } catch (_: Exception) {
                // Silent by contract: a failed sweep keeps every
                // working copy and surfaces nothing.
            } finally {
                bankRefreshRunning = false
            }
        }
    }

    /** Publishes one section's live bundle counter (1.2.72 D1). */
    private fun publishBundleProgress(path: String, label: String, done: Int, total: Int) {
        _uiState.update { st ->
            st.copy(
                bundleProgressByPath = st.bundleProgressByPath +
                    (path to sy.medpro.watani.data.BundleCounter(label, done, total))
            )
        }
    }

    /** Drops a section's bundle counter when its phase ends. */
    private fun clearBundleProgress(path: String) {
        if (!_uiState.value.bundleProgressByPath.containsKey(path)) return
        _uiState.update { st ->
            st.copy(bundleProgressByPath = st.bundleProgressByPath - path)
        }
    }

    /** Prefetches the explanation shards for a downloaded section's questions.
     * Returns null when explanations are complete (or the section has no
     * questions / no layer), else the Arabic incomplete message for the banner. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun prefetchExplanations(path: String): String? {
        return try {
            val envelope = repository.getSubjectEnvelope(path) ?: return null
            // Unified explanation rule (Nov 2026, doctor's order — a
            // section download is complete in ONE step, never partial):
            // a question whose EMBEDDED explanation is non-blank never
            // enters the separate-layer prefetch and never counts as
            // missing. Only questions with a blank embedded explanation
            // (legacy sections that genuinely rely on the layer) may
            // prefetch, keyed by id.
            val ids = (envelope.topics.orEmpty().flatMap { it.questions.orEmpty() } +
                envelope.sessions.orEmpty().flatMap { it.questions.orEmpty() })
                .filter { it.explanation.isNullOrBlank() }
                // id-or-qid, normalized (Damascus readiness, 1.2.67):
                // a university-bank question whose layer key is its
                // numeric qid prefetches exactly like an id question.
                .mapNotNull { sy.medpro.watani.ui.explanation.explanationKeyOf(it.id, it.qid) }
            if (ids.isEmpty()) return null
            // Shared process-lifetime repository (not a fresh instance):
            // its in-memory index + shard cache are the same ones the
            // question screens read, so a background prefetch on section
            // open warms them and repeat opens do not re-download the
            // layer index network-first every time.
            val repo = sy.medpro.watani.ui.explanation.explanationRepository(
                getApplication<Application>().applicationContext
            )
            // 1.2.72 D1: the bundle phase publishes its counter
            // while it runs, tolerates failed shards (they are
            // collected, the rest completes), and its incomplete
            // message names exactly how many shards remain.
            val report = repo.prefetchForQuestionIdsWithProgress(ids) { done, total ->
                publishBundleProgress(
                    path, sy.medpro.watani.data.BUNDLE_LABEL_EXPLANATIONS, done, total
                )
            }
            if (report.complete) null
            else sy.medpro.watani.data.explanationsIncompleteMessage(
                report.remaining, report.totalShards
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // D-31.3 / catch convention §1.2/3: log the real cause; the
            // returned message stays the existing incomplete notice and
            // no new counter is fabricated here.
            android.util.Log.w("MainViewModel", "explanation prefetch failed for $path", e)
            sy.medpro.watani.data.explanationsIncompleteMessage(0, 0)
        } finally {
            clearBundleProgress(path)
        }
    }

    /**
     * 1.2.70 O3: downloads every enrichment figure the uworld
     * section's enrichment payload lists (records' images, all
     * positions — a figure needed at the stem must be on the
     * device before the first offline open, not fetched on
     * demand). Returns null when complete (or the section is not
     * a uworld one / carries no figures), else the Arabic
     * incomplete message for the banner. Already-present figures
     * are no-op successes inside downloadUworldMedia, so a retry
     * only fetches what is missing.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun prefetchUworldMedia(path: String): String? {
        if (!path.startsWith("uworld/")) return null
        return try {
            val envelope = repository.getSubjectEnvelope(path) ?: return null
            val subject = envelope.subjectName ?: return null
            val enrich = repository.getUworldEnrichment(subject) ?: return null
            val files = enrich.records.orEmpty().values
                .flatMap { it.images.orEmpty() }
                .mapNotNull { it.file?.takeIf { f -> f.isNotBlank() } }
                .distinct()
            if (files.isEmpty()) return null
            // 1.2.72 D1: was a sequential loop that aborted the
            // whole bundle on the FIRST failed figure, silently.
            // Now the resilient gather: failures are collected,
            // the rest completes, the counter is published while
            // the phase runs, and the incomplete message names
            // the remainder (the retry fetches only the missing —
            // downloadUworldMedia is a no-op success when present).
            val outcome = sy.medpro.watani.data.prefetchConceptImagesResilient(
                paths = files,
                fetch = { file -> repository.downloadUworldMedia(file).isSuccess },
                onProgress = { done, total ->
                    publishBundleProgress(
                        path, sy.medpro.watani.data.BUNDLE_LABEL_UWORLD_MEDIA, done, total
                    )
                }
            )
            if (outcome.complete) null
            else sy.medpro.watani.data.uworldMediaIncompleteMessage(
                outcome.remaining, outcome.total
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "uworld media prefetch failed for $path", e)
            sy.medpro.watani.data.uworldMediaIncompleteMessage(0, 0)
        } finally {
            clearBundleProgress(path)
        }
    }

    /** Retries only the figure prefetch for the failed uworld
     * path — questions and enrichment are never re-downloaded. */
    fun retryUworldMediaPrefetch() {
        val path = _uiState.value.uworldMediaFailedPath ?: return
        viewModelScope.launch {
            val error = prefetchUworldMedia(path)
            _uiState.update { st ->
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
    fun retryExplanationPrefetch() {
        val path = _uiState.value.explanationFailedPath ?: return
        viewModelScope.launch {
            val error = prefetchExplanations(path)
            _uiState.update { st ->
                st.copy(
                    downloadError = if (error != null) error
                        else if (st.explanationFailedPath == path) null else st.downloadError,
                    explanationFailedPath = if (error != null) path
                        else if (st.explanationFailedPath == path) null else st.explanationFailedPath
                )
            }
        }
    }


    /** Step-by-step back navigation: every detail screen pushes the screen
     * it came from, so back restores it instead of jumping to Home. */
    private fun navigateTo(state: ScreenState) {
        _uiState.update { current ->
            if (current.screenState == state) current
            else current.copy(
                backStack = (current.backStack + current.screenState).takeLast(BACK_STACK_MAX_ENTRIES),
                screenState = state
            )
        }
    }

    fun goBack() {
        _uiState.update { current ->
            val previous = current.backStack.lastOrNull()
            if (previous != null) current.copy(
                backStack = current.backStack.dropLast(1),
                screenState = previous
            )
            else current.copy(backStack = emptyList(), screenState = ScreenState.Home)
        }
    }

    fun clearGateMessage() {
        _uiState.update { it.copy(gateMessage = null) }
    }

    fun navigateToHome() {
        _uiState.update {
            it.copy(backStack = emptyList(), screenState = ScreenState.Home, subjectYearsPath = null)
        }
    }

    fun openSubject(path: String, subjectName: String, tab: AppTab) {
        // «حسب السنوات»: مسار ملف سنوات المادة يُحسب من مسار
        // شاردتها ويُعرَض بالحالة فقط إن وُجد بالمانيفست — لغير
        // عائلة الجامعات يرجع yearsPathFor بـnull فلا أثر إطلاقًا.
        val yearsPath = yearsPathFor(path)?.takeIf { _uiState.value.files.containsKey(it) }
        _uiState.update { it.copy(subjectYearsPath = yearsPath) }
        viewModelScope.launch {
            navigateTo(ScreenState.TopicSelection(path, subjectName))
        }
        // Silent bundle completion (no separate user action): a section
        // opened from an older download has questions but possibly no
        // explanation shards. Fetch them in the background (resumable,
        // cached, idempotent) so explanations land offline by use.
        // Failures are silent here — the next open retries, and the
        // question-level retry remains the explicit fallback.
        viewModelScope.launch {
            // D-31.3: no outer catch — prefetchExplanations converts every
            // non-cancellation failure to its return value internally, and
            // the old generic catch also swallowed the CancellationException
            // the callee deliberately rethrows (convention §1.1/4).
            prefetchExplanations(path)
        }
    }

    /**
     * Quiz-entry activation prompt requests (M4/M8): MainActivity
     * collects this and opens the activation prompt. A restricted quiz
     * tapped without a live activation must prompt, never open from
     * downloaded files that outlived the activation.
     */
    private val _activationPromptRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val activationPromptRequests: SharedFlow<Unit> = _activationPromptRequests.asSharedFlow()

    fun openTopicQuiz(path: String, topicName: String) {
        viewModelScope.launch {
            // M8: re-check the device gate at quiz entry (a debugger
            // attached mid-session is caught here, not only at tab entry).
            // The quiz only opens restricted bank content, so the gate
            // applies whenever the path is restricted.
            if (WorkerActivationApi.requiresActivation(path)) {
                val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(
                    getApplication<Application>().applicationContext
                )
                if (!gate.allowed) {
                    _uiState.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                // M4: re-check activation too — an expired token with no
                // network fetch yet must not keep opening quizzes offline
                // from files downloaded under the old activation.
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    _activationPromptRequests.tryEmit(Unit)
                    return@launch
                }
            }
            val envelope = repository.getSubjectEnvelope(path)
            val topic = envelope?.topics?.find { it.name == topicName }
            val questions = topic?.questions ?: emptyList()
            // UWorld enrichment (1.2.63): stats + original figures for
            // this subject's questions, from the dormant uwenrich files.
            val enrichment = if (path.startsWith("uworld/")) {
                envelope?.subjectName?.let { repository.getUworldEnrichment(it)?.records }
                    ?: emptyMap()
            } else emptyMap()
            // UWorld English sidecar (1.2.65): the proven English
            // originals for this subject's questions, from the
            // uworlden files — the quiz opens in Arabic and offers
            // the language toggle when any record exists.
            val english = if (path.startsWith("uworld/")) {
                envelope?.subjectName?.let { repository.getUworldEnglish(it)?.records }
                    ?: emptyMap()
            } else emptyMap()
            navigateTo(
                ScreenState.Quiz(
                    topicName,
                    questions,
                    sourcePath = path,
                    subjectName = envelope?.subjectName,
                    ltr = path.startsWith("questions_en/"),
                    enrichment = enrichment,
                    english = english,
                    baseQuestions = questions
                )
            )
        }
    }

    /**
     * UWorld quiz language toggle (1.2.65, the Step 1 bank pattern):
     * re-derives the rendered questions from the pristine Arabic
     * list — English where a proven uworlden record exists, Arabic
     * otherwise, and the exact Arabic again on switching back. The
     * same remap is applied to a copy waiting in the back stack, so
     * returning to the quiz keeps the chosen language.
     */
    fun setUworldQuizLanguage(ar: Boolean) {
        fun remap(screen: ScreenState): ScreenState {
            val quiz = screen as? ScreenState.Quiz
            val stale = quiz?.takeIf {
                it.english.isNotEmpty() && it.baseQuestions.isNotEmpty() && it.uwLangAr != ar
            }
            return stale?.let { q ->
                val rendered = if (ar) {
                    q.baseQuestions
                } else {
                    q.baseQuestions.map { it.withUworldEnglish(q.english[it.id]) }
                }
                q.copy(questions = rendered, uwLangAr = ar)
            } ?: screen
        }
        _uiState.update { current ->
            current.copy(
                screenState = remap(current.screenState),
                backStack = current.backStack.map { remap(it) }
            )
        }
    }

    /**
     * «حسب السنوات»: فتح أسئلة جلسة بعينها من الشاردة نفسها — موازٍ
     * تمامًا لـ[openTopicQuiz] بالبوابات ذاتها (الجهاز ثم التفعيل على
     * المسارات المقيدة) وبنفس شاشة الكويز والشروحات والمشاركة.
     */
    fun openSessionQuiz(path: String, sessionKey: String, sessionName: String, subjectName: String) {
        viewModelScope.launch {
            if (WorkerActivationApi.requiresActivation(path)) {
                val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(
                    getApplication<Application>().applicationContext
                )
                if (!gate.allowed) {
                    _uiState.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    _activationPromptRequests.tryEmit(Unit)
                    return@launch
                }
            }
            val envelope = repository.getSubjectEnvelope(path)
            val session = envelope?.sessions?.firstOrNull { (it.id ?: it.name ?: "") == sessionKey }
                ?: envelope?.sessions?.firstOrNull { it.name == sessionName }
            val questions = session?.questions ?: emptyList()
            navigateTo(
                ScreenState.Quiz(
                    sessionName,
                    questions,
                    sourcePath = path,
                    subjectName = envelope?.subjectName,
                    ltr = path.startsWith("questions_en/")
                )
            )
        }
    }

    /**
     * «حسب السنوات»: فتح كويز سنة كاملة من ملف السنوات المستقل —
     * أسئلة السنة كما هي قائمة واحدة مباشرة، بلا مستوى مواضيع
     * (تصحيح الدكتور 23 Nov 2026 10:33). مرآة [openSessionQuiz]
     * حرفيًا بالبوابات ذاتها وبنفس الترتيب (بوابة الجهاز للمحتوى
     * المقيد، ثم التفعيل، ثم الإيجار المنتهي), والتنقّل إلى نفس
     * ScreenState.Quiz لكن بـsourcePath = مسار ملف السنوات لا
     * شاردة المادة، وعنوان الكويز هو اسم السنة كما بالملف.
     */
    fun openYearQuiz(
        yearsPath: String,
        year: Int,
        yearName: String
    ) {
        viewModelScope.launch {
            if (WorkerActivationApi.requiresActivation(yearsPath)) {
                val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(
                    getApplication<Application>().applicationContext
                )
                if (!gate.allowed) {
                    _uiState.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    _activationPromptRequests.tryEmit(Unit)
                    return@launch
                }
            }
            val envelope = repository.getYearsEnvelope(yearsPath)
            val questions = questionsForYear(envelope, year)
            navigateTo(
                ScreenState.Quiz(
                    yearName,
                    questions,
                    sourcePath = yearsPath,
                    subjectName = envelope?.subjectName,
                    ltr = yearsPath.startsWith("questions_en/")
                )
            )
        }
    }

    suspend fun getYearsEnvelope(path: String): YearsEnvelope? {
        return repository.getYearsEnvelope(path)
    }

    fun openFullDawraList() {
        // 1.2.49 HARD LOCK: «دورة كاملة» is closed for everyone
        // (FullDawraLock) — the entry tap shows the lock message
        // only and never navigates, whatever the activation state.
        if (FullDawraLock.isLocked) {
            _uiState.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        navigateTo(ScreenState.FullDawraList)
        loadFullDawraData()
    }

    fun openFullDawraDetail(dawraName: String) {
        // 1.2.49 HARD LOCK: see openFullDawraList — no route into
        // the detail screen exists while the feature is locked.
        if (FullDawraLock.isLocked) {
            _uiState.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        navigateTo(ScreenState.FullDawraDetail(dawraName))
        loadFullDawraData()
    }

    private var fullDawraLoadRunning = false

    /** Fingerprint (path→registry hash) of the downloaded set the
     * current fullDawraInputs were built from (1.2.27). */
    private var fullDawraInputsSignature: Map<String, String> = emptyMap()

    /** Bounded parallelism for shard sweeps (1.2.27): four parses
     * at a time — fast on multi-core phones, gentle on memory. */
    private val shardSweepSemaphore = Semaphore(SHARD_SWEEP_PARALLELISM)

    /** Splits [shardPaths] into the «دورة كاملة» inputs the
     * persisted session-count index can serve directly (no shard
     * body is parsed for them) and the paths that still need an
     * envelope fetch (1.2.48, performance item 3). */
    private fun indexedDawraInputs(
        shardPaths: List<String>
    ): Pair<MutableList<DawraSubjectSessions>, List<String>> {
        val inputs = mutableListOf<DawraSubjectSessions>()
        val unindexedPaths = mutableListOf<String>()
        for (path in shardPaths) {
            val indexed = repository.sessionCountsIndexEntry(path)
            val indexedCounts = indexed?.counts
            if (indexed != null && indexedCounts != null) {
                inputs += DawraSubjectSessions(
                    subjectName = indexed.subjectName
                        ?: path.removePrefix("questions/").removeSuffix(".json"),
                    path = path,
                    sessionCounts = LinkedHashMap(indexedCounts)
                )
            } else {
                unindexedPaths += path
            }
        }
        return inputs to unindexedPaths
    }

    /**
     * Fetches the envelopes of [paths] with bounded parallelism,
     * preserving the input order in the result (nulls dropped).
     * Every fetch goes through the repository's hash-stamped
     * envelope cache, so a repeat sweep is map hits, not re-parses.
     */
    private suspend fun fetchEnvelopesParallel(
        paths: List<String>
    ): List<Pair<String, SubjectEnvelope>> = coroutineScope {
        paths.map { path ->
            async {
                shardSweepSemaphore.withPermit {
                    repository.getSubjectEnvelope(path)?.let { path to it }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /**
     * «دورة كاملة» (1.2.26): (re)builds the light session tables of
     * the downloaded questions/ shards. Called when the dawra list /
     * detail opens and whenever the downloaded set changes while
     * they are shown, so a subject downloaded from the coverage list
     * joins the assembly immediately. A second call while a load is
     * running is a no-op.
     *
     * 1.2.27: when the downloaded set is unchanged since the last
     * build (same paths, same registry hashes) the rebuild is
     * skipped outright — opening the detail right after the list
     * costs nothing. A real rebuild reads through the envelope
     * cache with bounded parallelism.
     */
    fun loadFullDawraData() {
        if (fullDawraLoadRunning) return
        // 1.2.32: the signature covers BOTH sources of dawra tables —
        // the questions/ shards and the standalone dawrat_sessions
        // files — so downloading (or refreshing) either one rebuilds.
        val signature = downloadedSections.value
            .filter {
                (it.sectionPath.startsWith("questions/") || it.sectionPath.startsWith(DAWRA_SESSIONS_PREFIX)) &&
                    it.sectionPath.endsWith(".json")
            }
            .associate { it.sectionPath to it.hash }
        if (signature == fullDawraInputsSignature &&
            (_uiState.value.fullDawraInputs.isNotEmpty() || _uiState.value.fullDawraFileInputs.isNotEmpty())
        ) {
            return
        }
        fullDawraLoadRunning = true
        viewModelScope.launch {
            _uiState.update { it.copy(fullDawraLoading = true) }
            try {
                val shardPaths = signature.keys.filter { it.startsWith("questions/") }
                // Light session-count index first (1.2.48, performance
                // item 3): indexed shards contribute their tables with
                // NO body parse; the rest go through the envelope
                // sweep (which builds their index entries in turn).
                val (inputs, unindexedPaths) = indexedDawraInputs(shardPaths)
                inputs += fetchEnvelopesParallel(unindexedPaths).map { (path, envelope) ->
                    DawraSubjectSessions(
                        subjectName = envelope.subjectName
                            ?: path.removePrefix("questions/").removeSuffix(".json"),
                        path = path,
                        sessionCounts = SectionIndex.sessionCounts(envelope)
                    )
                }
                inputs.sortWith(
                    compareBy({ officialSubjectRank(it.subjectName) }, { it.subjectName })
                )
                // Standalone dawra files: per-subject tables parsed
                // from each downloaded file itself (bounded parallel,
                // same semaphore as the shard sweep).
                val dawraPaths = signature.keys
                    .filter { it.startsWith(DAWRA_SESSIONS_PREFIX) }
                    .sorted()
                val fileInputs = coroutineScope {
                    dawraPaths.map { path ->
                        async {
                            shardSweepSemaphore.withPermit {
                                repository.getDawraSessionRecords(path)
                                    ?.let { records -> dawraSessionInputs(records, path) }
                                    ?: emptyList()
                            }
                        }
                    }.awaitAll().flatten()
                }.toMutableList()
                fileInputs.sortWith(
                    compareBy({ officialSubjectRank(it.subjectName) }, { it.subjectName })
                )
                fullDawraInputsSignature = signature
                _uiState.update {
                    it.copy(fullDawraInputs = inputs, fullDawraFileInputs = fileInputs)
                }
            } finally {
                fullDawraLoadRunning = false
                _uiState.update { it.copy(fullDawraLoading = false) }
            }
        }
    }

    /**
     * «دورة كاملة» (1.2.26): opens one named dawra assembled from
     * EVERY downloaded subject shard, in the official subject
     * order, on the same QuizScreen as every other quiz. The gates
     * mirror [openSessionQuiz] exactly (device gate, activation,
     * gentle lease), checked against a representative questions/
     * path — the whole bank shares the one restriction class.
     */
    fun openFullDawra(dawraName: String) {
        // 1.2.49 HARD LOCK: checked synchronously, BEFORE the
        // activation gates below — a dawra never starts while the
        // feature is locked, not even from a restored screen state
        // or a file already sitting in a student's cache.
        if (FullDawraLock.isLocked) {
            _uiState.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val representativePath = downloadedSections.value
                .firstOrNull {
                    it.sectionPath.startsWith("questions/") && it.sectionPath.endsWith(".json")
                }?.sectionPath
                // 1.2.32: a device holding ONLY a standalone dawra file
                // (no subject shard yet) still passes the same gates —
                // the dawra file is the same restriction class.
                ?: dawraSessionPath(dawraName).takeIf { path ->
                    downloadedSections.value.any { it.sectionPath == path }
                }
            if (representativePath != null && WorkerActivationApi.isRestrictedPath(representativePath)) {
                val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
                if (!gate.allowed) {
                    _uiState.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                if (!WorkerActivationApi.isActivated(context)) {
                    _activationPromptRequests.tryEmit(Unit)
                    return@launch
                }
            }
            // 1.2.32: the standalone dawra file wins when it is on
            // the device — the whole dawra runs from its own file
            // alone. Any failure (not downloaded, unreadable, empty)
            // falls through to the shard assembly below, unchanged.
            val sessionPath = dawraSessionPath(dawraName)
            if (downloadedSections.value.any { it.sectionPath == sessionPath }) {
                val records = repository.getDawraSessionRecords(sessionPath)
                if (!records.isNullOrEmpty()) {
                    val fromFile = buildDawraQuizFromRecords(records)
                    if (fromFile.questions.isNotEmpty()) {
                        navigateTo(
                            ScreenState.Quiz(
                                title = "دورة $dawraName",
                                questions = fromFile.questions,
                                sourcePath = null,
                                subjectName = null,
                                sections = fromFile.sections
                            )
                        )
                        return@launch
                    }
                }
            }
            val downloadedPaths = downloadedSections.value
                .map { it.sectionPath }
                .filter { it.startsWith("questions/") && it.endsWith(".json") }
            // 1.2.27: bounded-parallel fetch through the envelope
            // cache — after the list build this is cache hits only,
            // so the start press assembles near-instantly. The
            // assembly itself (official order, spans) is unchanged.
            val subjectQuestions = fetchEnvelopesParallel(downloadedPaths).mapNotNull { (path, envelope) ->
                val questions = SectionIndex.sessionQuestions(envelope, dawraName)
                if (questions.isEmpty()) {
                    null
                } else {
                    (envelope.subjectName
                        ?: path.removePrefix("questions/").removeSuffix(".json")) to questions
                }
            }
            val assembled = buildDawraQuiz(subjectQuestions)
            if (assembled.questions.isEmpty()) return@launch
            navigateTo(
                ScreenState.Quiz(
                    title = "دورة $dawraName",
                    questions = assembled.questions,
                    sourcePath = null,
                    subjectName = null,
                    sections = assembled.sections
                )
            )
        }
    }

    fun openUniversity(universityKey: String, universityName: String) {
        navigateTo(ScreenState.UniversitySubjects(universityKey, universityName))
    }

    fun openCasePlayer(caseItem: ClinicalCaseDto) {
        navigateTo(ScreenState.CasePlayer(caseItem))
    }

    /** Quiz -> concept unit (1.2.13): opens the unit page over the
     * quiz; the shared back stack returns to the same quiz. */
    fun openConceptUnit(unitId: String) {
        navigateTo(ScreenState.ConceptUnit(unitId))
    }

    /**
     * Concept self-test -> bank question (1.2.13): resolves the
     * question by id in the downloaded banks and opens it in
     * QuizScreen as a one-question quiz. When the question is not on
     * the device nothing happens — the unit screen only shows the
     * button after the same lookup succeeded there.
     */
    fun openQuestionById(qid: String) {
        viewModelScope.launch {
            val found = repository.findQuestionById(qid) ?: return@launch
            val (question, title) = found
            navigateTo(
                ScreenState.Quiz(
                    title = title.ifBlank { "سؤال من البنك" },
                    questions = listOf(question)
                )
            )
        }
    }

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? {
        return repository.getSubjectEnvelope(path)
    }

    suspend fun getCasesEnvelope(): CasesEnvelope? {
        return repository.getCasesEnvelope()
    }

    /** Silent background refresh of one installed section (cache
     * audit fix F7, 1.2.45): true when a newer copy was downloaded
     * and installed. Used by the cases list, which previously
     * re-read its on-disk envelope on every registry change but
     * never asked the network whether cases.json had moved on —
     * the German cases screen already refreshed its own file the
     * same way. */
    suspend fun refreshSectionIfStale(path: String): Boolean {
        return repository.refreshSectionIfStale(path)
    }
}
