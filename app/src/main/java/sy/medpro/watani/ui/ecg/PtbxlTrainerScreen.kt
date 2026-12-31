@file:Suppress("MaxLineLength", "MagicNumber", "LongParameterList") // dp/sp literals of the layout

package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.theme.brandInk

/**
 * «بنك الشرائط الحقيقية» — the PTB-XL trainer inside the ECG
 * course (not a separate section): the student reads a real
 * 12-lead strip, answers from four diagnoses, then sees the
 * documented diagnosis with the focus leads marked gold on the
 * printout, R-peak markers on the rhythm lead, and a short Arabic
 * explanation. Untimed on purpose — the flash drill already owns
 * speed; this unit owns careful reading, graded by level.
 *
 * Pack loading mirrors the course pack: downloaded
 * ecg_ptbxl.json first (silently refreshed when republished),
 * the bundled first batch meanwhile/offline, and the first server
 * download handed to PackDownloadManager so later batches land
 * without blocking the student.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod") // 1.2.114 pack banner + session dispatch; 1.2.115 back steps
@Composable
fun PtbxlTrainerScreen(store: EcgProgressStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    var envelope by remember { mutableStateOf<PtbxlEnvelope?>(null) }
    var loading by remember { mutableStateOf(true) }
    var downloadedComplete by remember { mutableStateOf(false) }
    var manifestSize by remember { mutableStateOf<Long?>(null) }
    var manifestCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val cached = repo.getPtbxlEnvelope()
        if (cached != null) {
            envelope = cached
            downloadedComplete = true
            loading = false
            if (repo.refreshSectionIfStale("ecg_ptbxl.json")) {
                envelope = ptbxlPreferLarger(cached, repo.getPtbxlEnvelope())
            }
        } else {
            // 1.2.114: المدمجة فوراً، والحزمة الكاملة بزر صريح
            // يبين حجمها الحقيقي من المانيفست — لا تنزيل صامت.
            envelope = repo.getBundledPtbxlEnvelope()
            loading = false
            val entry = repo.fetchManifest().getOrNull()?.files?.get("ecg_ptbxl.json")
            manifestSize = entry?.size
            manifestCount = entry?.count
        }
    }
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["ecg_ptbxl.json"]) {
        if ((packState.completedRuns["ecg_ptbxl.json"] ?: 0) > 0) {
            val fresh = repo.getPtbxlEnvelope()
            if (fresh != null) downloadedComplete = true
            envelope = ptbxlPreferLarger(envelope, fresh)
        }
    }

    // 1.2.115: حالة الجلسة مرفوعة هنا ليخطو الرجوع (واجهة
    // ونظام) داخل البنك خطوة خطوة: جلسة جارية ← مركز
    // الجلسات، قائمة موسّعة ← المركز، والمركز ← كورس القلب.
    var sessionState by remember { mutableStateOf<PtbxlSessionState?>(null) }
    LaunchedEffect(envelope) {
        val loaded = envelope
        if (loaded != null && loaded.usableStrips().isNotEmpty() && sessionState == null) {
            sessionState = PtbxlSessionState(loaded, store)
        }
    }
    val stepBack: () -> Unit = {
        val state = sessionState
        when {
            state != null && state.started -> state.backToCenter()
            state != null && state.showAllStrips -> state.showAllStrips = false
            state != null && state.showReadySessions -> state.showReadySessions = false
            else -> onBack()
        }
    }
    androidx.activity.compose.BackHandler(
        enabled = sessionState?.let {
            it.started || it.showAllStrips || it.showReadySessions
        } == true
    ) { stepBack() }

    EcgSubScaffold(title = sy.medpro.watani.data.tr("بنك الشرائط الحقيقية"), onBack = stepBack) {
        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
          Column {
            PtbxlPackBanner(
                packState = packState,
                downloadedComplete = downloadedComplete,
                stripCount = envelope?.usableStrips()?.size ?: 0,
                manifestSize = manifestSize,
                manifestCount = manifestCount
            ) {
                PackDownloadManager.startDownload(context, "ecg_ptbxl.json")
            }
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.padding(32.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                envelope == null || envelope!!.usableStrips().isEmpty() -> Text(sy.medpro.watani.data.tr("تعذّر تحميل بنك الشرائط — تحقق من الاتصال وحاول مجددًا."),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(24.dp)
                )
                else -> sessionState?.let { PtbxlSession(it, envelope!!, store) }
                    ?: CircularProgressIndicator(
                        modifier = Modifier.padding(32.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
            }
          }
        }
    }
}

/** Session state of the trainer (holder seam, like
 * FlashDrillState): level choice, questions, score, misses. */
internal class PtbxlSessionState(
    initialEnvelope: PtbxlEnvelope,
    private val store: EcgProgressStore
) {
    var envelope by mutableStateOf(initialEnvelope)
        private set
    var level by mutableStateOf<Int?>(null)
    var count by mutableIntStateOf(PTBXL_ROUNDS)
    var started by mutableStateOf(false)
    var round by mutableIntStateOf(0)
    var score by mutableIntStateOf(0)
    var pickedCode by mutableStateOf<String?>(null)
    var missed by mutableStateOf<List<String>>(emptyList())
    var questions by mutableStateOf<List<PtbxlQuestion>>(emptyList())
    var saved by mutableStateOf<PtbxlSavedSession?>(store.loadPtbxlSession())
        private set
    var showReadySessions by mutableStateOf(false)
    var showAllStrips by mutableStateOf(false)

    val finished: Boolean get() = started && round >= questions.size
    val current: PtbxlQuestion? get() = questions.getOrNull(round)

    /** وصول حزمة أكبر لا يصفّر جلسة جارية: يبدّل مركز الجلسات
     * فقط، والجلسة الجارية تبقى بأسئلتها حتى تنتهي. */
    fun updateEnvelope(candidate: PtbxlEnvelope) {
        if (!started || finished) {
            envelope = ptbxlPreferLarger(envelope, candidate) ?: envelope
        }
    }

    private fun persist() {
        if (!started || finished || questions.isEmpty()) return
        val session = PtbxlSavedSession(
            level = level,
            stripIds = questions.mapNotNull { it.strip.id },
            optionCodes = questions.map { q -> q.options.mapNotNull { it.code } },
            round = round,
            score = score,
            pickedCode = pickedCode,
            missedCodes = missed
        )
        if (session.stripIds.size == questions.size) {
            store.savePtbxlSession(session)
            saved = session
        }
    }

    private fun begin(newQuestions: List<PtbxlQuestion>) {
        questions = newQuestions
        round = 0
        score = 0
        pickedCode = null
        missed = emptyList()
        started = questions.isNotEmpty()
        persist()
    }

    fun start() {
        val available = ptbxlAvailableCount(envelope, level)
        val rounds = if (count <= 0) available else minOf(count, available)
        begin(
            ptbxlSessionStrips(envelope, level, rounds)
                .mapNotNull { ptbxlQuestion(envelope, it) }
        )
    }

    fun startStrips(strips: List<sy.medpro.watani.data.PtbxlStripDto>) {
        begin(strips.mapNotNull { ptbxlQuestion(envelope, it) })
    }

    @Suppress("ReturnCount") // 1.2.114 missing strip/question exits
    fun resumeSaved(): Boolean {
        val session = saved ?: return false
        val byId = envelope.usableStrips().associateBy { it.id }
        val rebuilt = session.stripIds.mapIndexed { index, id ->
            val strip = byId[id] ?: return false
            ptbxlQuestionFromCodes(envelope, strip, session.optionCodes[index])
                ?: return false
        }
        level = session.level
        questions = rebuilt
        round = session.round
        score = session.score
        pickedCode = session.pickedCode
        missed = session.missedCodes
        started = true
        return true
    }

    fun discardSaved() {
        store.clearPtbxlSession()
        saved = null
    }

    fun pick(code: String) {
        val question = current ?: return
        if (pickedCode != null) return
        pickedCode = code
        val correct = code == question.correct.code
        if (correct) {
            score++
        } else {
            question.correct.code?.let { missed = missed + it }
        }
        store.recordPtbxlAnswer(question.strip.id, correct)
        persist()
    }

    fun next() {
        pickedCode = null
        round++
        if (round >= questions.size) {
            store.recordPtbxlSession(score)
            store.clearPtbxlSession()
            saved = null
        } else {
            persist()
        }
    }

    fun backToCenter() {
        started = false
        saved = store.loadPtbxlSession()
    }
}

/** One trainer session: start pane (level choice) → questions →
 * result. Panes are in PtbxlTrainerParts. */
@Composable
private fun PtbxlSession(
    state: PtbxlSessionState,
    envelope: PtbxlEnvelope,
    store: EcgProgressStore
) {
    LaunchedEffect(envelope.version, envelope.count) {
        state.updateEnvelope(envelope)
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(state.round, state.started) { scrollState.scrollTo(0) }
    LaunchedEffect(state.pickedCode) {
        if (state.pickedCode != null) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    if (!state.started) {
        PtbxlSessionCenter(state, store)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val question = state.current
        when {
            state.finished || question == null -> PtbxlFinishedPane(
                envelope = state.envelope,
                store = store,
                score = state.score,
                total = state.questions.size,
                missedCodes = state.missed,
                onRestart = { state.backToCenter() }
            )
            else -> PtbxlQuestionPane(
                envelope = state.envelope,
                question = question,
                round = state.round,
                total = state.questions.size,
                score = state.score,
                pickedCode = state.pickedCode,
                onPick = { state.pick(it) },
                onNext = { state.next() }
            )
        }
    }
}

/** مركز جلسات بنك الشرائط (1.2.114): استئناف، بدء بمستوى وعدد،
 * جلسات جاهزة، وقائمة كل الشرائط — بلا تسريب التشخيص. */
@Suppress("LongMethod") // 1.2.114 session center: resume/start/ready/all-strips one surface
@Composable
private fun PtbxlSessionCenter(state: PtbxlSessionState, store: EcgProgressStore) {
    val envelope = state.envelope
    val strips = remember(envelope.version, envelope.count) { envelope.usableStrips() }
    val readySessions = remember(envelope.version, envelope.count) {
        ptbxlReadySessions(envelope)
    }
    val seenIds = remember(store) { store.ptbxlSeenIds() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.saved?.let { saved ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            sy.medpro.watani.data.tr(
                                "جلسة جارية: الشريط ${saved.round + 1} من " +
                                    "${saved.stripIds.size} • النقاط ${saved.score}"
                            ),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { state.resumeSaved() },
                                modifier = Modifier.weight(1f)
                            ) { Text(sy.medpro.watani.data.tr("استئناف الجلسة")) }
                            OutlinedButton(
                                onClick = { state.discardSaved() },
                                modifier = Modifier.weight(1f)
                            ) { Text(sy.medpro.watani.data.tr("إلغاء الجلسة")) }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PtbxlStartPane(
                    envelope = envelope,
                    store = store,
                    level = state.level,
                    onLevel = { state.level = it },
                    count = state.count,
                    onCount = { state.count = it },
                    onStart = { state.start() }
                )
            }
        }
        item {
            OutlinedButton(
                onClick = { state.showReadySessions = !state.showReadySessions },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    sy.medpro.watani.data.tr(
                        "الجلسات الجاهزة (${readySessions.size} جلسة)"
                    )
                )
            }
        }
        if (state.showReadySessions) {
            itemsIndexed(readySessions) { index, sessionStrips ->
                val levels = sessionStrips.mapNotNull { it.level }.distinct().sorted()
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        state.startStrips(sessionStrips)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            sy.medpro.watani.data.tr("جلسة جاهزة رقم ${index + 1}"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            sy.medpro.watani.data.tr(
                                "${sessionStrips.size} شرائط • مستويات " +
                                    levels.joinToString("، ") { ptbxlLevelName(it) }
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { state.showAllStrips = !state.showAllStrips },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(sy.medpro.watani.data.tr("كل الشرائط (${strips.size} شريطاً)"))
            }
        }
        if (state.showAllStrips) {
            itemsIndexed(strips) { index, strip ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        state.startStrips(listOf(strip))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                sy.medpro.watani.data.tr("شريط رقم ${index + 1}"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                listOfNotNull(
                                    strip.level?.let { ptbxlLevelName(it) },
                                    strip.age?.let { "العمر $it" },
                                    when (strip.sex) {
                                        "F" -> "أنثى"
                                        "M" -> "ذكر"
                                        else -> null
                                    }
                                ).joinToString(" • "),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (strip.id != null && strip.id in seenIds) {
                            Text(
                                sy.medpro.watani.data.tr("مقروء ✓"),
                                fontSize = 12.sp,
                                color = brandInk()
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** The question body: patient line, 12-lead printout (focus leads
 * marked gold only after answering), options, then the verdict
 * card with the marked rhythm strip and explanation. */
@Composable
internal fun PtbxlQuestionPane(
    envelope: PtbxlEnvelope,
    question: PtbxlQuestion,
    round: Int,
    total: Int,
    score: Int,
    pickedCode: String?,
    onPick: (String) -> Unit,
    onNext: () -> Unit
) {
    val answered = pickedCode != null
    val strip: EcgStripDto? = remember(question.strip.id) {
        question.strip.toEcgStrip(envelope.sampleRate())
    }
    PtbxlQuestionHeader(round = round, total = total, score = score)
    Text(
        ptbxlPatientLine(question),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (strip != null) {
        EcgTwelveLeadView(
            strip = strip,
            modifier = Modifier.fillMaxWidth(),
            highlightedLeads = if (answered) {
                (question.correct.focusLeads ?: emptyList()).toSet()
            } else {
                emptySet()
            }
        )
    }
    Text(sy.medpro.watani.data.tr("ما التشخيص الأقرب لهذا الشريط؟"),
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = brandInk()
    )
    question.options.forEach { option ->
        PtbxlOptionCard(
            option = option,
            answered = answered,
            isCorrect = option.code == question.correct.code,
            isPicked = pickedCode == option.code,
            onClick = { option.code?.let(onPick) }
        )
    }
    if (answered && strip != null) {
        PtbxlAnswerPane(
            question = question,
            strip = strip,
            fs = envelope.sampleRate(),
            pickedCode = pickedCode,
            isLast = round + 1 >= total,
            onNext = onNext
        )
    }
}

@Composable
private fun PtbxlQuestionHeader(round: Int, total: Int, score: Int) {
    androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("الشريط ${round + 1}/$total"),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Text(sy.medpro.watani.data.tr("النقاط: $score"),
            fontSize = 14.sp,
            color = brandInk(),
            fontWeight = FontWeight.Bold
        )
    }
}

/** Age/sex/level line — never the diagnosis, never the source. */
internal fun ptbxlPatientLine(question: PtbxlQuestion): String {
    val strip = question.strip
    val sexAr = when (strip.sex) {
        "F" -> "أنثى"
        "M" -> "ذكر"
        else -> null
    }
    return listOfNotNull(
        strip.age?.let { "العمر $it سنة" },
        sexAr,
        strip.level?.let { "مستوى $it" }
    ).joinToString(" • ")
}
