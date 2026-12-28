@file:Suppress("MaxLineLength", "MagicNumber", "LongParameterList") // dp/sp literals of the layout

package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
@Composable
fun PtbxlTrainerScreen(store: EcgProgressStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    var envelope by remember { mutableStateOf<PtbxlEnvelope?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val cached = repo.getPtbxlEnvelope()
        if (cached != null) {
            envelope = cached
            loading = false
            if (repo.refreshSectionIfStale("ecg_ptbxl.json")) {
                envelope = ptbxlPreferLarger(cached, repo.getPtbxlEnvelope())
            }
        } else {
            // 1.2.89: المدمجة (312) مؤقتة فقط — الحزمة الخادمية
            // الكاملة (1000) تُنزَّل الآن وتحل محلها فور وصولها،
            // مع شريط تقدم وزر إعادة عند الفشل (لا صمت بعد اليوم:
            // غياب مدخل المانيفست قبل 2026-12-19 أبقى 312 صامتاً).
            envelope = repo.getBundledPtbxlEnvelope()
            loading = false
            PackDownloadManager.startDownload(context, "ecg_ptbxl.json")
        }
    }
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["ecg_ptbxl.json"]) {
        if ((packState.completedRuns["ecg_ptbxl.json"] ?: 0) > 0) {
            envelope = ptbxlPreferLarger(envelope, repo.getPtbxlEnvelope())
        }
    }

    EcgSubScaffold(title = sy.medpro.watani.data.tr("بنك الشرائط الحقيقية"), onBack = onBack) {
        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            PtbxlPackBanner(packState) {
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
                else -> PtbxlSession(envelope!!, store)
            }
        }
    }
}

/** Session state of the trainer (holder seam, like
 * FlashDrillState): level choice, questions, score, misses. */
internal class PtbxlSessionState(
    private val envelope: PtbxlEnvelope,
    private val store: EcgProgressStore
) {
    var level by mutableStateOf<Int?>(null)
    var started by mutableStateOf(false)
    var round by mutableIntStateOf(0)
    var score by mutableIntStateOf(0)
    var pickedCode by mutableStateOf<String?>(null)
    var missed by mutableStateOf<List<String>>(emptyList())
    var questions by mutableStateOf<List<PtbxlQuestion>>(emptyList())

    val finished: Boolean get() = started && round >= questions.size
    val current: PtbxlQuestion? get() = questions.getOrNull(round)

    fun start() {
        questions = ptbxlSessionStrips(envelope, level)
            .mapNotNull { ptbxlQuestion(envelope, it) }
        round = 0
        score = 0
        pickedCode = null
        missed = emptyList()
        started = questions.isNotEmpty()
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
    }

    fun next() {
        pickedCode = null
        round++
        if (round >= questions.size) store.recordPtbxlSession(score)
    }
}

/** One trainer session: start pane (level choice) → questions →
 * result. Panes are in PtbxlTrainerParts. */
@Composable
private fun PtbxlSession(envelope: PtbxlEnvelope, store: EcgProgressStore) {
    val state = remember(envelope.version, envelope.count) {
        PtbxlSessionState(envelope, store)
    }
    val scrollState = rememberScrollState()
    // New strip starts at the top; answering glides down to the
    // verdict + marked rhythm strip below the options.
    LaunchedEffect(state.round) { scrollState.scrollTo(0) }
    LaunchedEffect(state.pickedCode) {
        if (state.pickedCode != null) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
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
            !state.started -> PtbxlStartPane(
                envelope = envelope,
                store = store,
                level = state.level,
                onLevel = { state.level = it },
                onStart = { state.start() }
            )
            state.finished || question == null -> PtbxlFinishedPane(
                envelope = envelope,
                store = store,
                score = state.score,
                total = state.questions.size,
                missedCodes = state.missed,
                onRestart = { state.started = false }
            )
            else -> PtbxlQuestionPane(
                envelope = envelope,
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
