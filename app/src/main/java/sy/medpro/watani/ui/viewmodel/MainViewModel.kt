package sy.medpro.watani.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import sy.medpro.watani.data.CasesEnvelope
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.DAWRA_SESSIONS_PREFIX
import sy.medpro.watani.data.DawraSubjectSessions
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.FullDawraLock
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.SectionIndex
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.SubjectIndexEntry
import sy.medpro.watani.data.UworldStatsDto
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

class MainViewModel(application: Application) : AndroidViewModel(application) {
    internal val repository = WataniRepository(application)

    internal val uiStateFlow = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = uiStateFlow.asStateFlow()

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
            uiStateFlow.update {
                it.copy(
                    manifestVersion = seed.version,
                    files = seed.files ?: emptyMap()
                )
            }
        }
        viewModelScope.launch {
            repository.loadCachedManifestAsync()?.let { cached ->
                uiStateFlow.update {
                    it.copy(
                        manifestVersion = cached.version,
                        files = cached.files ?: emptyMap()
                    )
                }
            }
        }
        fetchManifest()
        // 1.2.77 (lag fix 3): evaluate the device gate ONCE, on IO,
        // at app start and cache the verdict — quiz taps read the
        // cache (gateDecision()) instead of re-running PackageManager
        // IPC + root-path probes on Main on every tap.
        viewModelScope.launch(Dispatchers.IO) {
            sy.medpro.watani.ui.security.RestrictedContentGate.warmUp(
                getApplication<Application>().applicationContext
            )
        }
    }

    fun fetchManifest() {
        viewModelScope.launch {
            uiStateFlow.update { it.copy(isLoadingManifest = true, manifestError = null) }
            val result = repository.fetchManifest()
            result.fold(
                onSuccess = { manifest ->
                    uiStateFlow.update {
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
                    val fallbackFiles = if (uiStateFlow.value.files.isEmpty()) {
                        downloadedSections.value.associate { entity ->
                            entity.sectionPath to ManifestFileEntry(
                                hash = entity.hash,
                                size = null,
                                count = entity.count,
                                version = entity.version
                            )
                        }
                    } else {
                        uiStateFlow.value.files
                    }
                    uiStateFlow.update {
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
        uiStateFlow.update {
            it.copy(
                currentTab = tab,
                backStack = emptyList(),
                screenState = ScreenState.Home,
                subjectYearsPath = null
            )
        }
    }

    fun downloadSection(path: String, entry: ManifestFileEntry) = downloadSectionBody(path, entry)

    fun redownloadSection(path: String) = redownloadSectionBody(path)

    /** Reloads the downloaded list after an external wipe (sign-out,
     * deactivation, revocation) so badges stop showing wiped sections. */
    fun refreshDownloadedSections() {
        repository.refreshDownloadedSections()
    }

    internal var bankRefreshRunning = false

    fun refreshInstalledBanksInBackground() = refreshInstalledBanksInBackgroundBody()

    fun retryUworldMediaPrefetch() = retryUworldMediaPrefetchBody()

    fun retryExplanationPrefetch() = retryExplanationPrefetchBody()

    /** Step-by-step back navigation: every detail screen pushes the screen
     * it came from, so back restores it instead of jumping to Home. */
    private fun navigateTo(state: ScreenState) {
        uiStateFlow.update { current ->
            if (current.screenState == state) current
            else current.copy(
                backStack = (current.backStack + current.screenState).takeLast(BACK_STACK_MAX_ENTRIES),
                screenState = state
            )
        }
    }

    fun goBack() {
        uiStateFlow.update { current ->
            val previous = current.backStack.lastOrNull()
            if (previous != null) current.copy(
                backStack = current.backStack.dropLast(1),
                screenState = previous
            )
            else current.copy(backStack = emptyList(), screenState = ScreenState.Home)
        }
    }

    fun clearGateMessage() {
        uiStateFlow.update { it.copy(gateMessage = null) }
    }

    fun navigateToHome() {
        uiStateFlow.update {
            it.copy(backStack = emptyList(), screenState = ScreenState.Home, subjectYearsPath = null)
        }
    }

    fun openSubject(path: String, subjectName: String) {
        // «حسب السنوات»: مسار ملف سنوات المادة يُحسب من مسار
        // شاردتها ويُعرَض بالحالة فقط إن وُجد بالمانيفست — لغير
        // عائلة الجامعات يرجع yearsPathFor بـnull فلا أثر إطلاقًا.
        val yearsPath = yearsPathFor(path)?.takeIf { uiStateFlow.value.files.containsKey(it) }
        // 1.2.77 (lag fix 1): the previous subject's lightweight
        // index must not flash on the new subject's screen — the
        // topic effect loads this subject's own index right after.
        uiStateFlow.update { it.copy(subjectYearsPath = yearsPath, subjectIndex = null) }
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
    internal val activationPromptRequestsFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val activationPromptRequests: SharedFlow<Unit> = activationPromptRequestsFlow.asSharedFlow()

    /**
     * Solve-rate stats (DESIGN.md §3.3 B2): live gateway aggregates for
     * this quiz's questions — national + university + UWorld alike.
     * Cached per question set in memory; a failed fetch keeps the previous
     * cache (or empty on first open — the block simply stays hidden),
     * never a crash. Empty when there is no signed-in user or no live
     * activation. The cache key must identify the question set, not just
     * the file path: one subject path serves many sessions/years.
     */
    private suspend fun loadQuestionStats(
        cacheKey: String,
        questions: List<QuestionDto>,
    ): Map<String, UworldStatsDto> {
        statsCache[cacheKey]?.let { return it }
        val user = FirebaseAuth.getInstance().currentUser
        val loaded =
            if (user != null && WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                WorkerActivationApi.getQuestionStats(user, questions.mapNotNull { it.id }.distinct())
            } else emptyMap()
        statsCache[cacheKey] = loaded
        return loaded
    }

    /**
     * 1.2.77 (lag fix 2): lands background solve-rate stats on the
     * quiz they were fetched for — the current screen and any copy
     * of it in the back stack — and nowhere else. Matching is by
     * title + source path, not full equality: the UWorld language
     * toggle remaps the questions, and full equality would drop
     * the update after a toggle. A quiz the student already left
     * (no match) simply never receives them.
     */
    private fun applyQuestionStats(quiz: ScreenState.Quiz, stats: Map<String, UworldStatsDto>) {
        fun updated(screen: ScreenState): ScreenState {
            val current = screen as? ScreenState.Quiz
            return if (current != null && current.title == quiz.title && current.sourcePath == quiz.sourcePath) {
                current.copy(questionStats = stats)
            } else {
                screen
            }
        }
        uiStateFlow.update { current ->
            current.copy(
                screenState = updated(current.screenState),
                backStack = current.backStack.map { updated(it) }
            )
        }
    }

    /**
     * 1.2.77 (lag fix 3): the cached device-gate verdict (evaluated
     * once on IO at app start, re-evaluated only when the build
     * changes) — the quiz taps below read this, never the
     * synchronous RestrictedContentGate.check on Main.
     */
    private suspend fun gateDecision(): sy.medpro.watani.ui.security.RestrictedContentGate.GateDecision =
        sy.medpro.watani.ui.security.RestrictedContentGate.checkCached(
            getApplication<Application>().applicationContext
        )

    fun openTopicQuiz(path: String, topicName: String) {
        viewModelScope.launch {
            // M8: the device gate applies at quiz entry — 1.2.77
            // reads the verdict cached at app start (gateDecision),
            // not a fresh Main-thread evaluation per tap; a debugger
            // attached mid-session is caught at the next app start.
            // The quiz only opens restricted bank content, so the gate
            // applies whenever the path is restricted.
            if (WorkerActivationApi.requiresActivation(path)) {
                val gate = gateDecision()
                if (!gate.allowed) {
                    uiStateFlow.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                // M4: re-check activation too — an expired token with no
                // network fetch yet must not keep opening quizzes offline
                // from files downloaded under the old activation.
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    activationPromptRequestsFlow.tryEmit(Unit)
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
            // Solve-rate stats (DESIGN.md §3.3 B2): live gateway
            // aggregates for this topic's questions — every bank,
            // not only uworld/ (the enrichment load above stays
            // exactly as it is: UWorld figures still come from the
            // dormant uwenrich files).
            //
            // 1.2.77 (lag fix 2): the quiz opens the moment its
            // questions are ready — the stats are enrichment, not a
            // gate, so they must never hold the navigation hostage
            // behind a live network call. A cache hit still rides
            // along immediately; a miss loads in the background and
            // lands on the open quiz when it arrives.
            val cachedStats = statsCache[path]
            val quiz = ScreenState.Quiz(
                topicName,
                questions,
                sourcePath = path,
                subjectName = envelope?.subjectName,
                ltr = path.startsWith("questions_en/"),
                enrichment = enrichment,
                questionStats = cachedStats ?: emptyMap(),
                english = english,
                baseQuestions = questions
            )
            navigateTo(quiz)
            if (cachedStats == null) {
                viewModelScope.launch {
                    val stats = loadQuestionStats(path, questions)
                    if (stats.isNotEmpty()) applyQuestionStats(quiz, stats)
                }
            }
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
        uiStateFlow.update { current ->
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
                val gate = gateDecision()
                if (!gate.allowed) {
                    uiStateFlow.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    activationPromptRequestsFlow.tryEmit(Unit)
                    return@launch
                }
            }
            val envelope = repository.getSubjectEnvelope(path)
            val session = envelope?.sessions?.firstOrNull { (it.id ?: it.name ?: "") == sessionKey }
                ?: envelope?.sessions?.firstOrNull { it.name == sessionName }
            val questions = session?.questions ?: emptyList()
            // 1.2.77 (lag fix 2): navigate first, stats in the
            // background — see openTopicQuiz.
            val cacheKey = "$path#$sessionKey"
            val cachedStats = statsCache[cacheKey]
            val quiz = ScreenState.Quiz(
                sessionName,
                questions,
                sourcePath = path,
                subjectName = envelope?.subjectName,
                ltr = path.startsWith("questions_en/"),
                questionStats = cachedStats ?: emptyMap()
            )
            navigateTo(quiz)
            if (cachedStats == null) {
                viewModelScope.launch {
                    val stats = loadQuestionStats(cacheKey, questions)
                    if (stats.isNotEmpty()) applyQuestionStats(quiz, stats)
                }
            }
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
                val gate = gateDecision()
                if (!gate.allowed) {
                    uiStateFlow.update { it.copy(gateMessage = gate.userMessage) }
                    return@launch
                }
                if (!WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
                    activationPromptRequestsFlow.tryEmit(Unit)
                    return@launch
                }
            }
            val envelope = repository.getYearsEnvelope(yearsPath)
            val questions = questionsForYear(envelope, year)
            // 1.2.77 (lag fix 2): navigate first, stats in the
            // background — see openTopicQuiz.
            val cacheKey = "$yearsPath#$year"
            val cachedStats = statsCache[cacheKey]
            val quiz = ScreenState.Quiz(
                yearName,
                questions,
                sourcePath = yearsPath,
                subjectName = envelope?.subjectName,
                ltr = yearsPath.startsWith("questions_en/"),
                questionStats = cachedStats ?: emptyMap()
            )
            navigateTo(quiz)
            if (cachedStats == null) {
                viewModelScope.launch {
                    val stats = loadQuestionStats(cacheKey, questions)
                    if (stats.isNotEmpty()) applyQuestionStats(quiz, stats)
                }
            }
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
            uiStateFlow.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        navigateTo(ScreenState.FullDawraList)
        loadFullDawraData()
    }

    fun openFullDawraDetail(dawraName: String) {
        // 1.2.49 HARD LOCK: see openFullDawraList — no route into
        // the detail screen exists while the feature is locked.
        if (FullDawraLock.isLocked) {
            uiStateFlow.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        navigateTo(ScreenState.FullDawraDetail(dawraName))
        loadFullDawraData()
    }

    // Solve-rate stats (DESIGN.md §3.3 B2): in-memory cache of the live
    // gateway aggregates, keyed by topic path. The gateway is the source
    // of truth; the cache only avoids re-fetching on every quiz open. It
    // is NOT persisted: a cold start re-fetches (offline → empty → the
    // stats block stays hidden).
    private val statsCache = mutableMapOf<String, Map<String, UworldStatsDto>>()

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
            (uiStateFlow.value.fullDawraInputs.isNotEmpty() || uiStateFlow.value.fullDawraFileInputs.isNotEmpty())
        ) {
            return
        }
        fullDawraLoadRunning = true
        viewModelScope.launch {
            uiStateFlow.update { it.copy(fullDawraLoading = true) }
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
                uiStateFlow.update {
                    it.copy(fullDawraInputs = inputs, fullDawraFileInputs = fileInputs)
                }
            } finally {
                fullDawraLoadRunning = false
                uiStateFlow.update { it.copy(fullDawraLoading = false) }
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
            uiStateFlow.update { it.copy(gateMessage = FullDawraLock.LOCK_MESSAGE) }
            return
        }
        viewModelScope.launch {
            if (dawraGateBlocks(dawraName)) return@launch
            if (openFullDawraFromFile(dawraName)) return@launch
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

    /** The activation/device gates of [openFullDawra] (extracted
     * verbatim in batch 5.4): true when a gate stopped the open and
     * its message/prompt has already been published. */
    private suspend fun dawraGateBlocks(dawraName: String): Boolean {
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
        var blocked = false
        if (representativePath != null && WorkerActivationApi.isRestrictedPath(representativePath)) {
            val gate = gateDecision()
            if (!gate.allowed) {
                uiStateFlow.update { it.copy(gateMessage = gate.userMessage) }
                blocked = true
            } else if (!WorkerActivationApi.isActivated(context)) {
                activationPromptRequestsFlow.tryEmit(Unit)
                blocked = true
            }
        }
        return blocked
    }

    /** The standalone-file path of [openFullDawra] (extracted verbatim
     * in batch 5.4): true when the dawra was opened from its own
     * downloaded session file. */
    private suspend fun openFullDawraFromFile(dawraName: String): Boolean {
        // 1.2.32: the standalone dawra file wins when it is on
        // the device — the whole dawra runs from its own file
        // alone. Any failure (not downloaded, unreadable, empty)
        // falls through to the shard assembly in the caller, unchanged.
        val sessionPath = dawraSessionPath(dawraName)
        var opened = false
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
                    opened = true
                }
            }
        }
        return opened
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

    /**
     * 1.2.77 (lag fix 1): loads the persisted lightweight index for
     * [path] into [UiState.subjectIndex] and returns it — null when
     * no index was built from the bytes the registry currently
     * holds (never parsed, or re-downloaded since). A synchronous
     * prefs read, main-safe exactly like the session-counts index
     * read the «دورة كاملة» list already does on Main.
     */
    fun loadSubjectIndex(path: String): SubjectIndexEntry? {
        val index = repository.subjectIndexEntry(path)
        uiStateFlow.update { it.copy(subjectIndex = index) }
        return index
    }

    /**
     * 1.2.77 (lag fix 1): the topic screen renders from the
     * lightweight subject index, so the warm calls from
     * MainActivity / the topic host must NOT pay a full parse when
     * the index already serves the screen — they get null fast and
     * the screen reads the index. The full envelope still parses
     * (through the repository, with in-flight dedup) when no index
     * exists, and on every quiz open through the repository calls
     * below — the only places that need the questions themselves.
     */
    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? {
        if (repository.subjectIndexEntry(path) != null) return null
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
