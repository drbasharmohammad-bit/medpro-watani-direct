package sy.medpro.watani.ui.firstaid

import sy.medpro.watani.ui.PremiumListSkeleton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.FirstAidBanksDto
import sy.medpro.watani.data.FirstAidBookletDto
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.Step1BankIndexDto
import sy.medpro.watani.data.Step1BankLinksDto
import sy.medpro.watani.data.Step1BankQuestionDto
import sy.medpro.watani.data.Step2BankLinksDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

/** Section destinations (internal navigation of the First Aid tab). */
private sealed interface FaDest {
    data object Home : FaDest
    data class Path(val step: Int) : FaDest
    data class Unit(val step: Int, val unitId: String, val isSession: Boolean) : FaDest
    data object Integration : FaDest
    data object Banks : FaDest
    data class BankTest(val testIndex: Int) : FaDest
    /** Step 1 practice bank home (1.2.63): subject blocks + language. */
    data object BankS1 : FaDest
    /** A bank quiz played with the existing UWorld question UI
     * (1.2.63): payload assembled by the host from the bank links. */
    data class BankQuiz(
        val title: String,
        val questions: List<QuestionDto>,
        val enrichment: Map<String, UworldEnrichDto>,
        val ltr: Boolean
    ) : FaDest
    data object DueReview : FaDest
    data class Pdf(val file: File, val title: String) : FaDest
    /** «شرح فكرة هالسؤال» from a bank quiz: the concepts unit page
     * pushed on this section's own stack, so back returns to the
     * same quiz (the DetailHost quiz precedent). */
    data class Concept(val unitId: String) : FaDest
}

/**
 * «First Aid - Med Pro» section (build 1.2.36, merge phases 5+6):
 * the approved design applied verbatim — 01-home (maroon hero with
 * the section progress, the two book paths, the gold integration
 * strip), 02-path per book, the unit player, the integration layer
 * (157 documented topic links + the INT/RAPI/FA2-INT sessions,
 * playable unlocked), the five printed banks (499 questions as
 * printed; the 13 unkeyed shown without auto-grading), the booklet
 * catalog (always available, download-on-first-open, read in the
 * existing PdfViewerScreen), and the flashcards due-today review.
 * All data flows through the phase-4 repository getters (cache-first
 * + silent refresh); progress from FirstAidProgress, card scheduling
 * from FirstAidSrs, wrong answers to MistakesBank.
 *
 * Build 1.2.38 (doctor's decisions): (أ) the home resume card and the
 * due counter derive from the student's OWN FirstAidProgress /
 * FirstAidSrs state — no fixed card for a student who never started;
 * (ب) the section is gated by the app's own activation
 * ([WorkerActivationApi.isActivated] + [ActivationPromptDialog]):
 * the first 3 path units of each step are free, everything else
 * (remaining units, integration sessions, printed banks, and the
 * booklets that follow gated units) needs an activated account;
 * (ج) no hard locks anywhere — order is advisory only.
 */
@Composable
fun FirstAidSectionScreen(onReaderFullscreenChange: ((Boolean) -> Unit)? = null) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val scope = rememberCoroutineScope()

    // 1.2.93 flicker fix: seed both indexes from the process
    // parse cache — a repeat entry renders structure on the
    // first frame instead of blinking the skeleton.
    var index1 by remember {
        mutableStateOf(sy.medpro.watani.data.FirstAidRepository.peekFirstAidIndex(1))
    }
    var index2 by remember {
        mutableStateOf(sy.medpro.watani.data.FirstAidRepository.peekFirstAidIndex(2))
    }
    var integration by remember { mutableStateOf<FirstAidIntegrationDto?>(null) }
    var banks by remember { mutableStateOf<FirstAidBanksDto?>(null) }
    // Step 1 practice bank (1.2.63): index + links land in the
    // background like the printed banks; the per-subject question
    // files load lazily on first bank entry and stay cached.
    var step1BankIndex by remember { mutableStateOf<Step1BankIndexDto?>(null) }
    var step1Links by remember { mutableStateOf<Step1BankLinksDto?>(null) }
    var step2Links by remember { mutableStateOf<Step2BankLinksDto?>(null) }
    var step1BySubject by remember { mutableStateOf<Map<String, List<Step1BankQuestionDto>>>(emptyMap()) }
    var step1Loaded by remember { mutableStateOf(false) }
    var bankLangAr by remember { mutableStateOf(false) }
    var bankBusy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(index1 == null && index2 == null) }
    var failed by remember { mutableStateOf(false) }
    // 1.2.45: bumping the tick re-runs the section load — the failed
    // state below carries a real retry button (no dead-end states).
    var loadTick by remember { mutableIntStateOf(0) }

    var stack by remember { mutableStateOf<List<FaDest>>(listOf(FaDest.Home)) }
    val dest = stack.last()
    fun push(d: FaDest) { stack = stack + d }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }

    val bookletOpener = rememberBookletOpener(repo) { file, title -> push(FaDest.Pdf(file, title)) }
    // 1.2.47: booklet titles derive from the systems of both
    // indexes (re-assigned on every recomposition, so the opener
    // picks them up as soon as the indexes land).
    bookletOpener.systems = index1?.systems.orEmpty() + index2?.systems.orEmpty()

    val srsChanges by FirstAidSrs.changes.collectAsStateWithLifecycle()
    // 1.2.43: the due count parses every stored card state — it used
    // to run synchronously inside composition on the main thread.
    // Now computed on IO into state (0 until the first count lands).
    var dueToday by remember { mutableStateOf(0) }
    LaunchedEffect(srsChanges) {
        dueToday = withContext(Dispatchers.IO) { FirstAidSrs.dueCountAll(context) }
    }

    // 1.2.43 load shape (doctor's order — structure first, instantly):
    // the four loads run in PARALLEL (they used to be sequential),
    // and the spinner gate releases as soon as the two step INDEXES
    // resolve — the section's structure — while the integration
    // layer and the printed banks land in the background and fill
    // their cards in (both are null-guarded at every read site).
    LaunchedEffect(loadTick) {
        if (index1 == null && index2 == null) loading = true
        failed = false
        kotlinx.coroutines.coroutineScope {
            val dIntegration = async { repo.getFirstAidIntegration() }
            val dBanks = async { repo.getFirstAidBanks() }
            val dS1Index = async { repo.getStep1BankIndex() }
            val dS1Links = async { repo.getStep1BankLinks() }
            val dS2Links = async { repo.getStep2BankLinks() }
            val d1 = async { repo.getFirstAidIndex(1) }
            val d2 = async { repo.getFirstAidIndex(2) }
            index1 = d1.await()
            index2 = d2.await()
            failed = index1 == null && index2 == null
            loading = false
            integration = dIntegration.await()
            banks = dBanks.await()
            step1BankIndex = dS1Index.await()
            step1Links = dS1Links.await()
            step2Links = dS2Links.await()
        }
    }

    // 1.2.45 background warm-up (the doctor's professional-cache
    // standard): once both step indexes resolve, every unit package
    // that is not yet cached is pulled silently in course order, so a
    // unit's first open is a cache hit — never a network fetch behind
    // a spinner. Silent and best-effort; a miss is retried on the
    // next section entry and the open path stays the fallback.
    LaunchedEffect(index1, index2) {
        val ids1 = index1?.units.orEmpty().mapNotNull { it.id }
        if (ids1.isNotEmpty()) repo.prefetchFirstAidUnits(1, ids1)
        val ids2 = index2?.units.orEmpty().mapNotNull { it.id }
        if (ids2.isNotEmpty()) repo.prefetchFirstAidUnits(2, ids2)
    }

    // The unit player registers its own BackHandler for its inner
    // stages (composed later, so it wins while a stage is open); this
    // host handler covers every other destination, including the unit
    // home itself.
    BackHandler(enabled = stack.size > 1) { pop() }

    fun indexOf(step: Int) = if (step == 1) index1 else index2
    fun unitTitleOf(step: Int, unitId: String): String? =
        indexOf(step)?.units.orEmpty().firstOrNull { it.id == unitId }?.titleAr
    fun isSessionId(step: Int, unitId: String): Boolean =
        indexOf(step)?.units.orEmpty().firstOrNull { it.id == unitId }?.kind == "integration"

    // ---- Activation gate (1.2.38, item ب) -------------------------------
    // The entitlement check is the app's own WorkerActivationApi —
    // the same one guarding the library and the other paid sections;
    // it reads the stored token + expiry, so an activated account
    // stays activated offline. The gate lives HERE, at the host's
    // navigation choke points, so every entry path (home cards, path
    // levels, integration screen, unit cross-links, banks, booklet
    // rows) passes through it exactly once.
    var activated by remember { mutableStateOf(WorkerActivationApi.isActivated(context)) }
    var showActivation by remember { mutableStateOf(false) }
    LaunchedEffect(dest) {
        // Re-read on every return Home (the student may have
        // activated from another section meanwhile).
        if (dest == FaDest.Home) {
            activated = WorkerActivationApi.isActivated(context)
        }
    }
    if (showActivation) {
        ActivationPromptDialog(
            onDismiss = { showActivation = false },
            onActivated = {
                activated = true
                showActivation = false
            }
        )
    }
    /** Path unit ids of [step] in course order (sessions excluded). */
    fun pathIdsOf(step: Int): List<String> =
        indexOf(step)?.units.orEmpty()
            .sortedBy { it.order ?: Int.MAX_VALUE }
            .filter { it.kind != "integration" }
            .mapNotNull { it.id }

    fun openUnit(step: Int, id: String, sess: Boolean) {
        val isInt = isSessionId(step, id)
        if (FirstAidAccessRules.canOpenUnit(pathIdsOf(step), id, isInt, activated)) {
            // Record the opening for path units (incl. RAPI): this is
            // the trail the home resume card derives from (item أ).
            if (!isInt) FirstAidProgress.recordUnitOpened(context, step, id)
            push(FaDest.Unit(step, id, sess || isInt))
        } else {
            showActivation = true
        }
    }

    fun openBooklet(step: Int, booklet: FirstAidBookletDto) {
        val idx = indexOf(step)
        val systems = idx?.systems.orEmpty().map {
            FirstAidAccessRules.SystemInfo(it.code, it.sectionEn, it.units.orEmpty())
        }
        val gateUnit = FirstAidAccessRules.bookletGateUnitId(
            booklet.file, systems, pathIdsOf(step)
        )
        if (FirstAidAccessRules.canOpenBooklet(gateUnit, pathIdsOf(step), activated)) {
            bookletOpener.openIn(scope, booklet)
        } else {
            showActivation = true
        }
    }

    fun openBanks() {
        if (FirstAidAccessRules.canOpenBanks(activated)) push(FaDest.Banks)
        else showActivation = true
    }

    fun openBankTest(testIndex: Int) {
        if (FirstAidAccessRules.canOpenBanks(activated)) push(FaDest.BankTest(testIndex))
        else showActivation = true
    }

    // ---- Step 1 practice bank (1.2.63) --------------------------------
    // The bank layer follows the printed-banks precedent: never free,
    // opened only for code-activated accounts, same prompt otherwise.

    /** Loads every Step 1 bank subject file once (cached afterwards in
     * the repository's section cache + this state). */
    suspend fun ensureStep1Loaded() {
        if (step1Loaded) return
        val idx = step1BankIndex ?: repo.getStep1BankIndex()?.also { step1BankIndex = it }
        val map = mutableMapOf<String, List<Step1BankQuestionDto>>()
        for (meta in idx?.subjects.orEmpty()) {
            val code = meta.code ?: continue
            val subj = repo.getStep1BankSubject(code)
            if (subj?.questions != null) map[code] = subj.questions
        }
        step1BySubject = map
        step1Loaded = true
    }

    fun openStep1Bank() {
        if (!FirstAidAccessRules.canOpenBanks(activated)) { showActivation = true; return }
        scope.launch {
            bankBusy = true
            ensureStep1Loaded()
            bankBusy = false
            if (step1BySubject.isNotEmpty()) push(FaDest.BankS1)
        }
    }

    fun openStep1SubjectQuiz(code: String, nameEn: String) {
        val records = step1BySubject[code].orEmpty()
        if (records.isEmpty()) return
        push(
            FaDest.BankQuiz(
                title = sy.medpro.watani.data.tr("بنك Step 1 — $nameEn"),
                questions = records.map { it.toBankQuestionDto(bankLangAr) },
                enrichment = records.associate { (it.id ?: "") to it.toEnrichDto() },
                ltr = !bankLangAr
            )
        )
    }

    /** Bank practice tied to one course unit: the Step 1 bank for
     * step-1 units, the published UWorld bank for step-2 units. */
    fun openUnitBank(step: Int, unitId: String) {
        if (!FirstAidAccessRules.canOpenBanks(activated)) { showActivation = true; return }
        scope.launch {
            bankBusy = true
            if (step == 1) {
                ensureStep1Loaded()
                val byId = step1BySubject.values.flatten().associateBy { it.id }
                val records = step1Links?.units?.get(unitId).orEmpty().mapNotNull { byId[it] }
                bankBusy = false
                if (records.isNotEmpty()) {
                    push(
                        FaDest.BankQuiz(
                            title = sy.medpro.watani.data.tr("تدريب الوحدة — بنك Step 1"),
                            questions = records.map { it.toBankQuestionDto(bankLangAr) },
                            enrichment = records.associate { (it.id ?: "") to it.toEnrichDto() },
                            ltr = !bankLangAr
                        )
                    )
                }
            } else {
                val refs = step2Links?.units?.get(unitId).orEmpty()
                val questions = mutableListOf<QuestionDto>()
                val enrich = mutableMapOf<String, UworldEnrichDto>()
                for ((subject, srefs) in refs.groupBy { it.subject }) {
                    if (subject.isNullOrBlank()) continue
                    val envelope = repo.getSubjectEnvelope("uworld/$subject.json")
                    val byId = envelope?.topics.orEmpty()
                        .flatMap { it.questions.orEmpty() }.associateBy { it.id }
                    val fileRecords = repo.getUworldEnrichment(subject)?.records.orEmpty()
                    for (ref in srefs) {
                        val q = ref.id?.let { byId[it] } ?: continue
                        questions += q
                        ref.id?.let { id -> fileRecords[id]?.let { e -> enrich[id] = e } }
                    }
                }
                bankBusy = false
                if (questions.isNotEmpty()) {
                    push(
                        FaDest.BankQuiz(
                            title = sy.medpro.watani.data.tr("أسئلة UWorld المرتبطة بالوحدة"),
                            questions = questions,
                            enrichment = enrich,
                            ltr = false
                        )
                    )
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(faScreenBackground())) {
        when {
            loading -> PremiumListSkeleton(caption = "جارٍ تحميل القسم…")

            failed -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(sy.medpro.watani.data.tr("تعذّر تحميل قسم First Aid — تحقق من الاتصال وحاول مجددًا."),
                        fontFamily = NotoSansArabicFontFamily
                    )
                    Spacer(modifier = Modifier.height(13.dp))
                    FaPrimaryButton(text = "إعادة المحاولة") { loadTick++ }
                }
            }

            else -> {
                val current = dest
                if (current is FaDest.BankQuiz) {
                    // Bank quizzes own the whole window with the
                    // existing UWorld question UI (1.2.63), exactly
                    // like the booklet reader owns it for Pdf.
                    QuizScreen(
                        title = current.title,
                        questions = current.questions,
                        onBack = { pop() },
                        ltr = current.ltr,
                        enrichment = current.enrichment,
                        // «شرح فكرة هالسؤال» (was a dead tap here:
                        // the callback defaulted to {}): push the
                        // concepts unit on this stack; back returns
                        // to this same quiz.
                        onOpenConceptUnit = { unitId -> push(FaDest.Concept(unitId)) }
                    )
                } else if (current is FaDest.Concept) {
                    // The unit page owns the whole window (its own
                    // scaffold + BackHandler), like BankQuiz/Pdf.
                    sy.medpro.watani.ui.concepts.ConceptUnitScreen(
                        unitId = current.unitId,
                        onBack = { pop() },
                        // Self-test «افتح السؤال في البنك»: resolve
                        // on-device exactly like the host does and
                        // push it as a one-question bank quiz, so
                        // this button is never a dead tap either.
                        onOpenQuestionById = { qid ->
                            scope.launch {
                                val found = repo.findQuestionById(qid) ?: return@launch
                                val (question, title) = found
                                push(
                                    FaDest.BankQuiz(
                                        title = title.ifBlank { "سؤال من البنك" },
                                        questions = listOf(question),
                                        enrichment = emptyMap(),
                                        ltr = false
                                    )
                                )
                            }
                        }
                    )
                } else if (current is FaDest.Pdf) {
                    FaPdfDestination(
                        state = FaPdfState(
                            file = current.file,
                            title = current.title,
                            booklets = index1?.booklets.orEmpty() + index2?.booklets.orEmpty()
                        ),
                        repo = repo,
                        onReaderFullscreenChange = onReaderFullscreenChange,
                        callbacks = FaPdfCallbacks(
                            onBack = { pop() },
                            onOpenRecent = { f, t -> push(FaDest.Pdf(f, t)) }
                        )
                    )
                } else {
                // Tablet 1.2.75: the Path destination gets the wider
                // CONTENT_MAX cap (its system grid wants three
                // columns); every other destination keeps READING_MAX.
                FaReadingColumn(
                    maxWidth = if (current is FaDest.Path) sy.medpro.watani.ui.WidthBreakpoints.CONTENT_MAX
                        else sy.medpro.watani.ui.WidthBreakpoints.READING_MAX,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                ) {
                    when (current) {
                        FaDest.Home -> FaHome(
                            data = FaHomeData(index1, index2, integration, banks, step1BankIndex),
                            flags = FaHomeFlags(dueToday, activated),
                            nav = FaHomeNavCallbacks(
                                onOpenPath = { push(FaDest.Path(it)) },
                                onOpenUnit = { s, id, sess -> openUnit(s, id, sess) },
                                onOpenIntegration = { push(FaDest.Integration) },
                                onOpenBooklet = { s, booklet -> openBooklet(s, booklet) }
                            ),
                            bank = FaHomeBankCallbacks(
                                onOpenBanks = { openBanks() },
                                onOpenDueReview = { push(FaDest.DueReview) },
                                onOpenStep1Bank = { openStep1Bank() }
                            )
                        )

                        is FaDest.Path -> indexOf(current.step)?.let { idx ->
                            FirstAidPathScreen(
                                state = FaPathScreenState(
                                    step = current.step, index = idx,
                                    activated = activated,
                                    freeUnitIds = FirstAidAccessRules.freePathUnitIds(pathIdsOf(current.step))
                                ),
                                onBack = { pop() },
                                onOpenUnit = { id -> openUnit(current.step, id, false) },
                                onOpenBooklet = { booklet -> openBooklet(current.step, booklet) }
                            )
                        }

                        is FaDest.Unit -> indexOf(current.step)?.let { idx ->
                            FirstAidUnitPlayer(
                                state = FaUnitPlayerState(
                                    step = current.step,
                                    unitId = current.unitId,
                                    isSession = current.isSession,
                                    index = idx,
                                    integration = integration
                                ),
                                callbacks = FaUnitPlayerCallbacks(
                                    unitTitleOf = { s, id -> unitTitleOf(s, id) },
                                    onBack = { pop() },
                                    onOpenUnit = { s, id, _ -> openUnit(s, id, false) },
                                    onOpenBookletPdf = { file, title -> push(FaDest.Pdf(file, title)) },
                                    onBankAction = { openUnitBank(current.step, current.unitId) }
                                ),
                                bankActionLabel = when (current.step) {
                                    1 -> step1Links?.units?.get(current.unitId)
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { "تدريب: أسئلة Step 1 المرتبطة بهذه الوحدة (${it.size})" }
                                    else -> step2Links?.units?.get(current.unitId)
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { "أسئلة UWorld المرتبطة بهذه الوحدة (${it.size})" }
                                },
                            )
                        }

                        FaDest.Integration -> FaIntegrationScreen(
                            integration = integration,
                            unitTitleOf = { s, id -> unitTitleOf(s, id) },
                            onBack = { pop() },
                            onOpenUnit = { s, id -> openUnit(s, id, true) },
                            onOpenLinkedUnit = { s, id -> openUnit(s, id, false) }
                        )

                        FaDest.Banks -> FaBanksList(
                            banks = banks,
                            onBack = { pop() },
                            onOpenTest = { openBankTest(it) }
                        )

                        is FaDest.BankTest -> {
                            val test = banks?.tests.orEmpty().getOrNull(current.testIndex)
                            if (test == null) {
                                FaScreenHeader(title = sy.medpro.watani.data.tr("بنوك الكتاب المطبوعة"), onBack = { pop() })
                            } else {
                                FirstAidQuizPlayer(
                                    title = test.test ?: "اختبار مطبوع",
                                    subtitle = sy.medpro.watani.data.tr("بنوك Step 2 المطبوعة — صفحات ${isolateLtrRun(test.sourcePages ?: ")—")}",
                                    items = test.questions.orEmpty()
                                        .mapIndexed { i, q -> q.toFaQuizItem(i) },
                                    // 1.2.75: a printed-bank test resumes
                                    // at its question, keyed by the test
                                    // name + its source pages (two books
                                    // can carry a test of the same name).
                                    resumeKey = "bank:${test.test ?: "test"}:${test.sourcePages ?: ""}",
                                    onWrong = { item ->
                                        FirstAidMistakeWiring.recordWrong(
                                            context = context,
                                            file = "banks_step2/${test.test ?: "test"}",
                                            subject = "بنوك Step 2 المطبوعة — ${test.test ?: ""}",
                                            item = item
                                        )
                                    },
                                    onClose = { pop() }
                                )
                            }
                        }

                        FaDest.DueReview -> FaDueReview(
                            repo = repo,
                            onBack = { pop() }
                        )

                        FaDest.BankS1 -> FaStep1BankHome(
                            index = step1BankIndex,
                            langAr = bankLangAr,
                            onToggleLang = { bankLangAr = it },
                            onBack = { pop() },
                            onOpenSubject = { code, nameEn -> openStep1SubjectQuiz(code, nameEn) }
                        )

                        is FaDest.BankQuiz -> Unit // handled full-screen above
                        is FaDest.Pdf -> Unit // handled full-screen above
                        is FaDest.Concept -> Unit // handled full-screen above
                    }
                }
                }
            }
        }
    }
    if (bankBusy) {
        // Bank payload assembly (1.2.63): subject files parse on IO in
        // the repository; this overlay is the visible busy state until
        // the quiz destination is pushed (never an unresolved wait —
        // the launch always ends by pushing or by clearing the flag).
        Box(
            modifier = Modifier.fillMaxSize().background(faScreenBackground()),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = faAccentText())
                Spacer(modifier = Modifier.height(12.dp))
                Text(sy.medpro.watani.data.tr("جارٍ تجهيز أسئلة البنك…"),
                    fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
                )
            }
        }
    }
}

// ---------------------------------------------------------------------
// 01-home
// ---------------------------------------------------------------------

@Composable
private fun FaHome(
    data: FaHomeData,
    flags: FaHomeFlags,
    nav: FaHomeNavCallbacks,
    bank: FaHomeBankCallbacks
) {
    val context = LocalContext.current
    // faHomeStats re-reads the progress prefs for every unit; cache
    // it on the inputs it actually derives from (both indexes for
    // done/total/resume, integration for the link count). Progress
    // only changes inside a unit, and leaving Home disposes this
    // remember, so the return Home recomputes from fresh prefs.
    val stats = remember(data.index1, data.index2, data.integration) {
        faHomeStats(context, data)
    }
    val index1 = data.index1
    val index2 = data.index2
    val integration = data.integration
    val banks = data.banks
    val step1BankIndex = data.step1BankIndex
    val dueToday = flags.dueToday
    val activated = flags.activated
    val totalDone = stats.done1 + stats.done2
    val totalUnits = stats.total1 + stats.total2

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

        // Hero (.hero): maroon gradient, section progress + stats.
        item { FaHomeHero(totalDone, totalUnits, dueToday, stats.linkCount) }

        faHomeStartItems(stats, index1, index2, nav)

        faHomePathAndEntryItems(
            items = FaHomeItemsData(
                index1 = index1,
                index2 = index2,
                integration = integration,
                banks = banks,
                step1BankIndex = step1BankIndex,
                dueToday = dueToday,
                activated = activated,
                stats = stats
            ),
            nav = nav,
            bank = bank
        )

        // Booklet catalog: opening follows each booklet's unit gate.
        faBookletCatalogItems(index1, index2, nav.onOpenBooklet)

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
internal fun FaHeroStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            value, fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp, color = Color.White
        )
        Text(sy.medpro.watani.data.tr(label), fontFamily = NotoSansArabicFontFamily,
            fontSize = 10.5.sp, color = sy.medpro.watani.ui.theme.FaCaptionOnHero
        )
    }
}

/** The bundled state of [FaPathCard] (batch 5.4 §3.1(P)). */
internal data class FaPathCardState(
    val badge: String,
    val step: Int,
    val done: Int,
    val total: Int
)

/** The bundled detail of [FaPathCard] (batch 5.4 §3.1(P)). */
internal data class FaPathCardDetail(
    val index: FirstAidIndexDto,
    val sub: String,
    val gateNote: String? = null
)

@Composable
internal fun FaPathCard(
    state: FaPathCardState,
    detail: FaPathCardDetail,
    onClick: () -> Unit
) {
    val badge = state.badge
    val step = state.step
    val done = state.done
    val total = state.total
    val index = detail.index
    val sub = detail.sub
    val gateNote = detail.gateNote
    FaCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaPathCardBadge(badge, step)
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr(if (step == 1) "Step 1 — الأساسيات" else "Step 2 — التطبيق السريري"),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, color = faHeading()
                )
                Text(
                    sub, fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.8.sp, color = faMuted()
                )
                FaProgressBar(
                    fraction = if (total == 0) 0f else done.toFloat() / total,
                    modifier = Modifier.padding(top = 8.dp)
                )
                FaPathCardStats(total, index, done)
                if (gateNote != null) {
                    Text(
                        gateNote,
                        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp, color = faGoldText(),
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }
            }
        }
    }
}
