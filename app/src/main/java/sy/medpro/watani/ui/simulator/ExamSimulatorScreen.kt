package sy.medpro.watani.ui.simulator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionAttempt
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme
import sy.medpro.watani.ui.reference.QuickMedicalReferenceModal
import sy.medpro.watani.ui.explanation.ExplanationSection
import sy.medpro.watani.ui.explanation.GatedExplanationSection
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.explanation.normalizeExplanationKey
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.WarningAmber
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk
import java.io.File

// Wave5-C4 named constants (values unchanged).
private const val DEFAULT_TIMER_MINUTES = 15
private const val TIMER_OPTION_MINUTES_SHORT = 10
private const val TIMER_OPTION_MINUTES_LONG = 30
private const val SECONDS_PER_MINUTE = 60
private const val TICK_MILLIS = 1000L
private const val PERCENT_FACTOR = 100
private const val RULED_OUT_ALPHA = 0.45f

/**
 * Builds one sitting (1.2.71, diagnosis items B-1/B-2/B-3/B-6):
 * reads the downloaded section cache, maps every envelope
 * question to an [ExamPoolQuestion] candidate, then lets
 * [ExamPoolBuilder] apply the chip's EXPLICIT scope, dedupe and
 * the exam-size sample — or the option-shuffled built-in
 * fallback when nothing relevant is downloaded. Runs on IO
 * (called inside withContext): the old code did this whole read
 * + Moshi parse synchronously inside the Start button's onClick
 * on the main thread — with the full banks downloaded that froze
 * the tap for seconds.
 */
// 1.2.71 detekt pass: the pool walk is one cohesive IO pass
// over every downloaded envelope (per-family parse branches in
// a single loop by design — splitting it would scatter the
// B-1/B-2 fix across files); complexity + nesting are accepted
// here and recorded as debt in RELEASE_1_2_71.md.
// C3: a question-bank file is a JSON envelope that belongs to none of
// the excluded families (cases / guide / osce ride their own sections).
private fun isQuestionBankFile(name: String): Boolean =
    name.endsWith(".json") && !name.contains("cases") &&
        !name.contains("guide") && !name.contains("osce")

@Suppress("CyclomaticComplexMethod", "NestedBlockDepth")
private fun buildExamQuestions(
    context: android.content.Context,
    scope: ExamScope
): List<ExamPoolQuestion> {
    val candidates = mutableListOf<ExamPoolQuestion>()
    val dir = File(context.filesDir, "sections_cache")
    if (dir.exists() && dir.isDirectory) {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(SubjectEnvelope::class.java)
        dir.listFiles()?.forEach { file ->
            if (!isQuestionBankFile(file.name)) return@forEach
            try {
                val text = sy.medpro.watani.data.SectionCacheCrypto.readText(context, file)
                    ?: return@forEach
                val env = adapter.fromJson(text) ?: return@forEach
                val subjName = env.subjectName ?: file.name.substringBefore(".json")
                env.topics?.forEach { topic ->
                    topic.questions?.forEach { q ->
                        val opts = q.options ?: emptyList()
                        // F-08: an invalid key excludes the question
                        // from the simulation entirely (unchanged).
                        val correctIdx = getCorrectIndices(q, opts).firstOrNull()
                        if (correctIdx != null) {
                            candidates += ExamPoolQuestion(
                                id = q.id,
                                specialty = subjName,
                                stem = q.text ?: "",
                                options = opts,
                                correctIndex = correctIdx,
                                explanation = q.explanation ?: ""
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // A file that is not a subject envelope (e.g. the
                // «دورة كاملة» arrays) contributes nothing — the
                // same skip the old inline parser applied.
            }
        }
    }
    val pool = ExamPoolBuilder.buildPool(candidates, scope)
    return if (pool.isEmpty()) {
        ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
    } else {
        ExamPoolBuilder.takeExam(pool, kotlin.random.Random.Default)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSimulatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("SETUP") } // SETUP, RUNNING, REPORT
    var selectedSpecialty by remember { mutableStateOf("شامل - جميع الاختصاصات") }
    var timerMinutes by remember { mutableStateOf(DEFAULT_TIMER_MINUTES) }
    var remainingSeconds by remember { mutableStateOf(DEFAULT_TIMER_MINUTES * SECONDS_PER_MINUTE) }
    var currentIndex by remember { mutableStateOf(0) }
    var answers by remember { mutableStateOf(mapOf<Int, Int>()) }
    var ruledOut by remember { mutableStateOf(mapOf<Int, Set<Int>>()) }
    var flaggedQuestions by remember { mutableStateOf(setOf<Int>()) }
    var showLabModal by remember { mutableStateOf(false) }
    var activeQuestions by remember { mutableStateOf(ExamPoolBuilder.sampleQuestions()) }
    // 1.2.71 B-1: the pool build moved off the main thread; while
    // it runs the Start button shows its loading state instead of
    // freezing on the tap.
    var buildingExam by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Back-navigation fix (1.2.22): the system back button steps
    // exactly like the top-bar back — from RUNNING/REPORT it returns
    // to SETUP, and only from SETUP does it leave the section. The
    // old handler exited immediately, even mid-exam.
    BackHandler { if (mode == "SETUP") onBack() else mode = "SETUP" }

    LaunchedEffect(mode) {
        if (mode == "RUNNING") {
            remainingSeconds = timerMinutes * SECONDS_PER_MINUTE
            while (remainingSeconds > 0 && mode == "RUNNING") {
                delay(TICK_MILLIS)
                remainingSeconds--
            }
            if (remainingSeconds == 0 && mode == "RUNNING") {
                mode = "REPORT"
            }
        } else if (mode == "REPORT") {
            OfflineStudyVault.ensureInitialized(context)
            activeQuestions.forEachIndexed { idx, q ->
                val userAns = answers[idx]
                val isSample = q.id?.startsWith("SAMPLE") == true
                // 1.2.71 B-4: an UNANSWERED question used to be
                // recorded in the study vault as a WRONG attempt
                // (userAns null graded false with an empty
                // selection), polluting the student's statistics.
                // Only real attempts are recorded now — the same
                // guard the mistakes-bank call below always had.
                if (userAns != null) {
                    OfflineStudyVault.recordQuestionAttempt(context, QuestionAttempt(
                        subjectTitle = q.specialty,
                        questionId = "sim_${q.id ?: "sample"}_$idx",
                        questionText = q.stem,
                        selectedOptionText = q.options.getOrNull(userAns) ?: "",
                        correctOptionText = q.options.getOrNull(q.correctIndex) ?: "",
                        explanation = q.explanation,
                        isCorrect = userAns == q.correctIndex
                    ))
                }
                // بنك أخطائي (1.2.5): questions the student actually
                // answered wrong join the mistakes bank (unanswered
                // ones stay out — never attempted, nothing to review).
                // Real bank questions key on their bank id; the built-in
                // sample questions fall back to the stem-hash key.
                if (userAns != null && userAns != q.correctIndex) {
                    MistakesBank.recordWrong(
                        context = context,
                        bank = "simulator",
                        file = "",
                        questionId = if (isSample) null else q.id,
                        indexInFile = if (isSample) -1 else idx,
                        subject = q.specialty,
                        stem = q.stem,
                        options = q.options,
                        correctIndex = q.correctIndex,
                        explanation = q.explanation,
                        ltr = false
                    )
                }
            }
        }
    }

    if (showLabModal) {
        QuickMedicalReferenceModal(onDismiss = { showLabModal = false })
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar; same title/timer lines
            // and the same conditional lab-values action, tighter type.
            SlimSubBar(
                onBack = { if (mode == "SETUP") onBack() else mode = "SETUP" },
                actions = {
                    if (mode == "RUNNING") {
                        IconButton(onClick = { showLabModal = true }) {
                            Icon(Icons.Default.Science, contentDescription = "القيم المخبرية", tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            ) {
                Column {
                    SlimBarTitle("محاكاة الامتحان الوطني الموحد", maxFontSize = 15.sp, minFontSize = 11.sp)
                    if (mode == "RUNNING") {
                        val mm = remainingSeconds / SECONDS_PER_MINUTE
                        val ss = remainingSeconds % SECONDS_PER_MINUTE
                        Text(
                            text = String.format("الزمن المتبقي: %02d:%02d • سؤال %d من %d", mm, ss, currentIndex + 1, activeQuestions.size),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = GoldAccent,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) { padding ->
        when (mode) {
            "SETUP" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("بيئة محاكاة الامتحان الطبي الموحد", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    Text(
                                        "توقيت معياري • شطب الخيارات • القيم المخبرية • تقرير تحليلي",
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("تخصيص جلسة المحاكاة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())

                            Text("نطاق الاختصاصات:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            val specs = listOf("شامل - جميع الاختصاصات", "الباطنة والجراحة", "الأطفال والنسائية")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                specs.forEach { sp ->
                                    FilterChip(
                                        selected = selectedSpecialty == sp,
                                        onClick = { selectedSpecialty = sp },
                                        label = { Text(sp, fontSize = 11.sp) }
                                    )
                                }
                            }

                            Text("الزمن المخصص للجلسة:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf(TIMER_OPTION_MINUTES_SHORT, DEFAULT_TIMER_MINUTES, TIMER_OPTION_MINUTES_LONG).forEach { mins ->
                                    FilterChip(
                                        selected = timerMinutes == mins,
                                        onClick = { timerMinutes = mins },
                                        label = { Text("$mins دقيقة", fontSize = 12.sp) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (buildingExam) return@Button
                                    buildingExam = true
                                    val requestedScope = when (selectedSpecialty) {
                                        "الباطنة والجراحة" -> ExamScope.INTERNAL_AND_SURGERY
                                        "الأطفال والنسائية" -> ExamScope.PEDS_AND_OBGYN
                                        else -> ExamScope.ALL
                                    }
                                    // 1.2.71 B-1: the pool is built on
                                    // IO; the exam starts when it is
                                    // ready (the button shows the
                                    // loading state meanwhile).
                                    scope.launch {
                                        val built = kotlinx.coroutines.withContext(
                                            kotlinx.coroutines.Dispatchers.IO
                                        ) {
                                            buildExamQuestions(context, requestedScope)
                                        }
                                        activeQuestions = built
                                        answers = emptyMap()
                                        ruledOut = emptyMap()
                                        flaggedQuestions = emptySet()
                                        currentIndex = 0
                                        buildingExam = false
                                        mode = "RUNNING"
                                        // بوابة الأدوات (1.2.54): بدء امتحان
                                        // محاكاة مولّد = استخدام واحد للأداة.
                                        sy.medpro.watani.data.ToolUsageStore.recordUse(context, "exam_simulator")
                                    }
                                },
                                enabled = !buildingExam,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                shape = MaterialTheme.shapes.medium) {
                                if (buildingExam) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("جارٍ تجهيز الأسئلة…", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("بدء الامتحان التجريبي الآن", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            "RUNNING" -> {
                val q = activeQuestions[currentIndex]
                val selectedOpt = answers[currentIndex]
                val ruledOutSet = ruledOut[currentIndex] ?: emptySet()
                val isFlagged = flaggedQuestions.contains(currentIndex)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(activeQuestions) { idx, _ ->
                            val isCurrent = idx == currentIndex
                            val isAns = answers.containsKey(idx)
                            val isFlag = flaggedQuestions.contains(idx)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isCurrent -> MaroonPrimary
                                    isFlag -> WarningAmber
                                    isAns -> successInk().copy(alpha = 0.2f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(1.dp, lineColor()),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable { currentIndex = idx }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent || isFlag) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = brandInk().copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            q.specialty,
                                            color = brandInk(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    AssistChip(
                                        onClick = {
                                            flaggedQuestions = if (isFlagged) flaggedQuestions - currentIndex else flaggedQuestions + currentIndex
                                        },
                                        label = { Text(if (isFlagged) "مُعلّم للمراجعة ★" else "تعليم السؤال", fontSize = 11.sp) }
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(q.stem, fontSize = 16.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            itemsIndexed(q.options) { optIdx, optText ->
                                val isSel = selectedOpt == optIdx
                                val isRule = ruledOutSet.contains(optIdx)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSel) brandInk().copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.5.dp, if (isSel) brandInk() else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(if (isRule) RULED_OUT_ALPHA else 1f)
                                        .clickable {
                                            answers = answers.toMutableMap().apply { put(currentIndex, optIdx) }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = isSel, onClick = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = optText,
                                            modifier = Modifier.weight(1f),
                                            fontSize = 14.sp,
                                            style = LocalTextStyle.current.copy(
                                                textDecoration = if (isRule) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                        )
                                        IconButton(
                                            onClick = {
                                                val nextSet = if (isRule) ruledOutSet - optIdx else ruledOutSet + optIdx
                                                ruledOut = ruledOut.toMutableMap().apply { put(currentIndex, nextSet) }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isRule) Icons.Default.Undo else Icons.Default.StrikethroughS,
                                                contentDescription = "شطب",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(border = BorderStroke(1.dp, brandInk()), shape = MaterialTheme.shapes.medium,
                            onClick = { if (currentIndex > 0) currentIndex-- },
                            enabled = currentIndex > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("السؤال السابق")
                        }
                        if (currentIndex < activeQuestions.lastIndex) {
                            Button(shape = MaterialTheme.shapes.medium,
                                onClick = { currentIndex++ },
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("السؤال التالي")
                            }
                        } else {
                            Button(shape = MaterialTheme.shapes.medium,
                                onClick = { mode = "REPORT" },
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("إنهاء والتصحيح")
                            }
                        }
                    }
                }
            }

            "REPORT" -> {
                val correctCount = activeQuestions.indices.count { idx ->
                    answers[idx] == activeQuestions[idx].correctIndex
                }
                val percent = if (activeQuestions.isEmpty()) 0 else (correctCount * PERCENT_FACTOR) / activeQuestions.size

                // 1.2.67 Girl celebration: the report is a RESULT
                // surface (the session is finished) — in Girl mode
                // one bounded burst of petals marks the completion.
                // It never appears during solving (RUNNING branch).
                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("تقرير نتيجة المحاكاة", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("$percent%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 38.sp)
                                Text(
                                    "الإجابات الصحيحة: $correctCount من ${activeQuestions.size}",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    // 1.2.71 B-5: keyed items + saveable open state —
                    // the report's explanation used to collapse when
                    // its card scrolled off and back (the same
                    // keyless-remember defect as the quiz cards).
                    itemsIndexed(
                        activeQuestions,
                        key = { idx, q -> q.id ?: "exam-$idx" }
                    ) { idx, q ->
                        val userAns = answers[idx]
                        val isCorrect = userAns == q.correctIndex
                        // Unified explanation rule (Nov 2026): the embedded
                        // explanation is already rendered above — the layer
                        // lookup runs only when it is blank.
                        val simExplanationState = rememberExplanationState(
                            normalizeExplanationKey(q.id),
                            enabled = q.explanation.isBlank()
                        )
                        // «إظهار الشرح» (build 1.2.3): the embedded
                        // explanation in the review list is gated by
                        // the same button as everywhere else.
                        var simShowExplanation by androidx.compose.runtime.saveable.rememberSaveable(
                            q.id ?: idx.toString()
                        ) { mutableStateOf(false) }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (isCorrect) successInk() else errorInk()),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "سؤال ${idx + 1} (${q.specialty}) — ${if (isCorrect) "إجابة صحيحة ✓" else "إجابة خاطئة ✗"}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCorrect) successInk() else errorInk(),
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("الجواب المعتمد: ${q.options[q.correctIndex]}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                if (q.explanation.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (!simShowExplanation) {
                                        OutlinedButton(
                                            onClick = { simShowExplanation = true },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, brandInk()),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
                                        ) {
                                            Text("إظهار الشرح", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Text(q.explanation, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                                    }
                                }
                            }
                            when (val ex = simExplanationState) {
                                is ExplanationUiState.Present -> GatedExplanationSection(content = ex.content, modifier = Modifier.padding(horizontal = 14.dp))
                                ExplanationUiState.Loading -> Box(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = brandInk()
                                    )
                                }
                                is ExplanationUiState.Failed -> Column(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(border = BorderStroke(1.dp, brandInk()), shape = MaterialTheme.shapes.medium, onClick = ex.retry) {
                                        Text("إعادة تحميل الشرح", fontSize = 13.sp)
                                    }
                                }
                                ExplanationUiState.Absent, ExplanationUiState.Idle -> Unit
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { mode = "SETUP" },
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = MaterialTheme.shapes.medium) {
                            Text("بدء جلسة محاكاة جديدة")
                        }
                    }
                }
                if (wataniGirlTheme()) {
                    GirlCelebrationPetals(
                        trigger = !systemReduceMotion(LocalContext.current),
                        modifier = Modifier.matchParentSize()
                    )
                }
                }
            }
        }
    }
}
