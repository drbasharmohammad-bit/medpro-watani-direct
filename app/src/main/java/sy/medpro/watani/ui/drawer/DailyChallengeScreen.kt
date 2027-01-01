package sy.medpro.watani.ui.drawer

import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DailyChallengeSource
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionAttempt
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.explanation.GatedExplanationSection
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: DailyChallengeScreen split out of
// AllDrawerScreens.kt (same package); the answer recording is a
// plain helper and the header/question/option/result blocks are
// child composables in this file — verbatim moves; behaviour
// unchanged.


private const val DAILY_CHALLENGE_LOAD_TIMEOUT_MS = 60_000L

@Composable
internal fun DailyChallengeContent(
    state: DailyChallengeState,
    subj: String,
    q: QuestionDto,
    explanationState: ExplanationUiState,
    onSubmit: () -> Unit
) {
    // Crash fix 1.2.75 (Bug 1): null option elements injected
    // by Moshi crash the option card's Text() — null -> "".
    val options = safeOptionTexts(q.options)
    val correctIndices = getCorrectIndices(q, options)
    val correctIdx = correctIndices.firstOrNull() ?: 0
    // 1.2.92: same defect class as the exam setup — a tall
    // non-scrolling column pushed the submit button (and the
    // result card after it) below the fold on short screens /
    // large fonts. The whole challenge scrolls now.
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DailyChallengeHeaderCard(subj = subj)
        DailyChallengeQuestionCard(q = q)
        options.forEachIndexed { idx, opt ->
            DailyChallengeOptionCard(
                option = opt,
                isSelected = state.selectedOptionIndex == idx,
                submitted = state.submitted,
                isCorrect = idx == correctIdx
            ) { state.selectedOptionIndex = idx }
        }
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = onSubmit,
            enabled = state.selectedOptionIndex != null && !state.submitted,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(sy.medpro.watani.data.tr("تأكيد الإجابة"), fontWeight = FontWeight.Bold)
        }
        if (state.submitted) {
            DailyChallengeResultCard(
                q = q,
                state = state,
                correctIdx = correctIdx,
                explanationState = explanationState
            ) { state.dailyShowExplanation = true }
        }
    }
}

@Composable
fun DailyChallengeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember { DailyChallengeState() }
    var reloadTick by remember { mutableStateOf(0) }

    LaunchedEffect(reloadTick) {
        state.loading = true
        // 1.2.30: التحميل واختيار سؤال اليوم صارا بالمصدر الموحّد
        // DailyChallengeSource — فيطابق سؤال الشاشة سؤالَ إشعار
        // «سؤال اليوم صباحًا» في اليوم نفسه دائمًا.
        // 1.2.31: the sweep (decrypt + parse of every downloaded
        // bank) ran on the main thread here — opening this screen
        // froze the UI for seconds on a big install. IO now.
        // 1.2.116: مهلة حاسمة وتصفية دائمة — فشل/بطء الجلب
        // ينتهي بحالة فارغة مع إعادة محاولة، لا دوّار أبدي.
        val list = try {
            kotlinx.coroutines.withTimeoutOrNull(DAILY_CHALLENGE_LOAD_TIMEOUT_MS) {
                loadDailyPool(context, forceReload = reloadTick > 0)
            }.orEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        state.allQuestions = list
        state.selectedQuestion = DailyChallengeSource.pickForDay(list, System.currentTimeMillis())
        state.loading = false
    }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("التحدي اليومي"), onBack = onBack) { padding ->
        val selected = state.selectedQuestion
        if (state.loading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
        } else if (selected == null) {
            DailyChallengeEmpty(
                modifier = Modifier.padding(padding),
                onRetry = { reloadTick++ }
            )
        } else {
            val (subj, q) = selected
            // Unified explanation rule (Nov 2026): an embedded explanation
            // (displayed below on submit) disables the layer lookup.
            val dailyExplanationState = rememberExplanationState(
                explanationKeyOf(q.id, q.qid),
                enabled = q.explanation.isNullOrBlank()
            )
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                DailyChallengeContent(
                    state = state,
                    subj = subj,
                    q = q,
                    explanationState = dailyExplanationState,
                    onSubmit = {
                        if (state.selectedOptionIndex != null) {
                            state.submitted = true
                            recordDailyAnswer(
                                context, subj, q, state.selectedOptionIndex,
                                getCorrectIndices(q, q.options ?: emptyList())
                            )
                        }
                    }
                )
            }
        }
    }
}


// 1.2.110/1.2.113: pool from downloaded banks; if empty, fetch one
// free national subject through the normal download system and
// reload. forceReload (retry button) bypasses the pool cache.
internal suspend fun loadDailyPool(
    context: Context,
    forceReload: Boolean
): List<Pair<String, QuestionDto>> {
    var list = withContext(Dispatchers.IO) {
        DailyChallengeSource.loadPool(context, forceReload = forceReload)
    }
    if (list.isEmpty()) {
        list = withContext(Dispatchers.IO) {
            try {
                val repo = sy.medpro.watani.data.WataniRepository(context)
                val path = "questions/القلبية.json"
                val entry = repo.fetchManifest().getOrNull()?.files?.get(path)
                if (entry != null) repo.downloadSection(path, entry)
                DailyChallengeSource.loadPool(context, forceReload = true)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    return list
}

// Records a submitted daily answer in the study vault and, on a
// miss, in the mistakes bank — the body of the screen's submit
// button, verbatim.
internal fun recordDailyAnswer(
    context: Context,
    subj: String,
    q: QuestionDto,
    selectedOptionIndex: Int?,
    correctIndices: List<Int>
) {
    val options = q.options ?: emptyList()
    val correctIdx = correctIndices.firstOrNull() ?: 0
    val selected = selectedOptionIndex ?: return
    val isCorrect = selected == correctIdx
    OfflineStudyVault.recordQuestionAttempt(context, QuestionAttempt(
        subjectTitle = subj,
        questionId = q.id ?: "daily_${System.currentTimeMillis()}",
        questionText = q.text ?: "",
        selectedOptionText = options[selected],
        correctOptionText = options[correctIdx],
        explanation = q.explanation ?: "لا توجد تفاصيل إضافية.",
        isCorrect = isCorrect
    ))
    // بنك أخطائي (1.2.5): a missed daily question joins the mistakes
    // bank too. The daily pool loses each question's source file, so
    // the bank is "daily" and id-less questions fall back to the
    // stem-hash key. Invalid keys (F-08: empty correctIndices) are
    // not filed.
    if (!isCorrect && correctIndices.isNotEmpty()) {
        MistakesBank.recordWrong(
            context = context,
            record = sy.medpro.watani.data.MistakeRecord(
                bank = "daily",
                file = "",
                questionId = q.id,
                indexInFile = -1,
                subject = subj,
                stem = q.text ?: "",
                options = options,
                correctIndex = correctIdx,
                explanation = q.explanation ?: "",
                whyCorrect = q.whyCorrect,
                whyWrong = q.whyWrong,
                summary = q.summary,
                ltr = false
            )
        )
    }
}

@Composable
internal fun DailyChallengeEmpty(
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(sy.medpro.watani.data.tr("لا توجد بنوك أسئلة محملة حالياً."), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("يرجى تحميل بعض الأقسام من الشاشة الرئيسية لتوليد التحدي اليومي من البنوك الحقيقية."),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                ) {
                    Text(
                        sy.medpro.watani.data.tr("إعادة المحاولة"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun DailyChallengeHeaderCard(subj: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Whatshot, contentDescription = null, tint = brandInk(), modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(sy.medpro.watani.data.tr("سؤال التحدي اليومي • مادة: $subj"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("مستخرج من بنوك الأسئلة المعتمدة"), fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun DailyChallengeQuestionCard(q: QuestionDto) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(q.text ?: "", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
internal fun DailyChallengeOptionCard(
    option: String,
    isSelected: Boolean,
    submitted: Boolean,
    isCorrect: Boolean,
    onSelect: () -> Unit
) {
    val bg = when {
        submitted && isCorrect -> MaterialTheme.colorScheme.primaryContainer
        submitted && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !submitted) { onSelect() },
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = isSelected, onClick = { if (!submitted) onSelect() })
            Spacer(modifier = Modifier.width(8.dp))
            Text(option, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun DailyChallengeResultCard(
    q: QuestionDto,
    state: DailyChallengeState,
    correctIdx: Int,
    explanationState: ExplanationUiState,
    onShowExplanation: () -> Unit
) {
    val selectedOptionIndex = state.selectedOptionIndex
    val dailyShowExplanation = state.dailyShowExplanation
    val options = q.options ?: emptyList()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(sy.medpro.watani.data.tr(if (selectedOptionIndex == correctIdx) "إجابة صحيحة!"
                    else "إجابة غير صحيحة. الجواب الصحيح: ${options.getOrNull(correctIdx)}"),
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
            if (!q.explanation.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                if (!dailyShowExplanation) {
                    OutlinedButton(
                        onClick = onShowExplanation,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, brandInk()),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
                    ) {
                        Text(sy.medpro.watani.data.tr("إظهار الشرح"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(sy.medpro.watani.data.tr("الشرح: ${q.explanation}"), fontSize = 13.sp)
                }
            }
            DailyChallengeExplanation(state = explanationState)
        }
    }
}

@Composable
internal fun DailyChallengeExplanation(state: ExplanationUiState) {
    when (state) {
        is ExplanationUiState.Present -> GatedExplanationSection(content = state.content)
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
            Text(sy.medpro.watani.data.tr("تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                border = BorderStroke(1.dp, brandInk()),
                shape = MaterialTheme.shapes.medium,
                onClick = state.retry
            ) {
                Text(sy.medpro.watani.data.tr("إعادة تحميل الشرح"), fontSize = 13.sp)
            }
        }
        ExplanationUiState.Idle, ExplanationUiState.Absent -> Unit
    }
}
