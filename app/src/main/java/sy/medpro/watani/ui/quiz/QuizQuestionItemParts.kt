package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import sy.medpro.watani.data.MistakeKeys
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QUESTION_REPORT_SNIPPET_MAX_CHARS
import sy.medpro.watani.data.QuestionAttempt
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.data.findConceptUnit
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.notify.SensorQuizSignal

/**
 * Batch 5.4: the per-question lazy item of QuizScreen, its tap
 * handler and the dawra results rows — extracted verbatim from
 * the host; all sitting state flows through [QuizSessionState].
 */
internal class QuizItemArgs(
    val question: QuestionDto,
    val displayPosition: Int,
    val index: Int,
    val sections: List<QuizSectionSpan>,
    val enrichmentOne: UworldEnrichDto?
)

internal class QuizItemMeta(
    val sourcePath: String?,
    val subjectName: String?,
    val title: String,
    val ltr: Boolean
)

internal class QuizTapArgs(
    val question: QuestionDto,
    val index: Int,
    val options: List<String>,
    val correctIndices: List<Int>
)

@Composable
internal fun QuizQuestionItem(
    session: QuizSessionState,
    args: QuizItemArgs,
    meta: QuizItemMeta,
    onOpenConceptUnit: (String) -> Unit
) {
    val question = args.question
    val index = args.index
    // Crash fix 1.2.75 (Bug 1): null elements injected by Moshi
    // into the options list crash the option row's Text() — a
    // null becomes "" here (indices preserved for grading).
    val options = safeOptionTexts(question.options)
    val selectedOption = session.selectedAnswers[index]
    val isAnswered = selectedOption != null
    val correctIndices = getCorrectIndices(question, options)
    val ruledOutSet = session.ruledOutMap[index] ?: emptySet()
    // 1.2.117: زمن السؤال ظاهر وهو يُحلّ لا بعد الإجابة فقط:
    // المجاب زمنه المسجل، والفعّال عدّاده الجاري لحظة بلحظة،
    // وغير الفعّال جزئيه المحفوظ إن وجد.
    val timeTaken = session.questionTimes[index]
        ?: if (index == session.activeQuestionIndex) {
            session.activeQuestionTimerSeconds
        } else {
            session.questionPartialTimes[index]?.takeIf { it > 0 }
        }
    // «دورة كاملة» (1.2.26): in an assembled
    // full-dawra quiz each question keeps its
    // OWN subject — for the share-card label,
    // the vault record and the mistakes bank —
    // instead of the sitting's title. Ordinary
    // quizzes carry no sections and keep the
    // legacy values unchanged.
    val spanStart = args.sections.firstOrNull { it.startIndex == index }
    val sectionSubject = if (args.sections.isNotEmpty()) {
        args.sections.firstOrNull { index in it }?.subjectName
    } else null
    val cardSubjectLabel = sectionSubject
        ?: sy.medpro.watani.data.ShareLinks.subjectLabel(
            meta.subjectName, meta.sourcePath, meta.title
        )
    val conceptUnit = rememberQuizConceptUnit(session.core.conceptState, meta, question)

    QuizQuestionItemBody(
        session = session,
        args = args,
        meta = meta,
        locals = QuizItemLocals(
            options = options,
            selectedOption = selectedOption,
            correctIndices = correctIndices,
            ruledOutSet = ruledOutSet,
            timeTaken = timeTaken,
            spanStart = spanStart,
            sectionSubject = sectionSubject,
            cardSubjectLabel = cardSubjectLabel,
            conceptUnitId = conceptUnit?.id
        ),
        onOpenConceptUnit = onOpenConceptUnit
    )
}

internal fun toggleQuizRuleOut(
    session: QuizSessionState,
    index: Int,
    isAnswered: Boolean,
    optIdx: Int
) {
    if (!isAnswered) {
        // الشطب تفاعل مع السؤال: يصير الفعّال ويجري مؤقته.
        session.lastAnsweredIndex = null
        activateQuizQuestion(session, index)
        val currentSet = session.ruledOutMap[index] ?: emptySet()
        val updatedSet = if (currentSet.contains(optIdx)) currentSet - optIdx else currentSet + optIdx
        session.ruledOutMap = session.ruledOutMap.toMutableMap().apply { put(index, updatedSet) }
    }
}

internal fun handleQuizOptionTap(
    session: QuizSessionState,
    tap: QuizTapArgs,
    optionIndex: Int,
    sectionSubject: String?,
    meta: QuizItemMeta
) {
    // تغيير إجابة مجاب لا يحدث أصلاً (اللمس يُرفض)، فلا مضاعفة
    // زمن ولا فساد متوسط.
    if (tapIsAnswered(session, tap.index)) return
    val index = tap.index
    val activeBefore = session.activeQuestionIndex
    val hadPartial = (session.questionPartialTimes[index] ?: 0) > 0
    val newAnswers = session.selectedAnswers.toMutableMap()
    newAnswers[index] = optionIndex
    session.selectedAnswers = newAnswers
    session.questionTimes = session.questionTimes.toMutableMap().apply {
        // زمن حل حقيقي لحظة اللمس (جزئي محفوظ + جارٍ إن كان
        // فعّالاً): إجابة قبل إتمام ثانية تسجل 0، لا 1 وهمية.
        put(index, quizAnswerSeconds(session, index))
    }
    session.questionPartialTimes = session.questionPartialTimes - index
    // 1.2.114: بعد الإجابة لا سؤال فعّالاً — زمن قراءة الشرح
    // لا يُنسب للتالي؛ يبدأ مؤقته عند صعوده أو الشطب عليه
    // (1.2.117: أو عند صيرورته الأكثر ظهوراً).
    session.lastAnsweredIndex = index
    activateQuizQuestion(session, null)
    // 1.2.117: إن نُسب الزمن الجاري للملموس (غير الفعّال بلا
    // جزئي) فلا يبقى جزئياً للفعّال السابق وإلا حُسب مرتين.
    if (activeBefore != null && activeBefore != index && !hadPartial) {
        session.questionPartialTimes =
            session.questionPartialTimes - activeBefore
    }
    // F-08: an empty correctIndices means the
    // question's key is invalid — the tap is
    // shown as selected above, but the question
    // is never graded, scored, or recorded.
    if (tap.correctIndices.isNotEmpty()) {
        recordQuizAttempt(session, tap, optionIndex, sectionSubject, meta)
    } else {
        sy.medpro.watani.ui.widget.Widgets.updateAll(session.core.context)
    }
}

internal fun tapIsAnswered(session: QuizSessionState, index: Int): Boolean =
    session.selectedAnswers[index] != null

// 1.2.74: the tap-handling branches (answered / correct / wrong /
// rule-out / persist / sync) ARE the attempt handler; splitting
// them would scatter one tap across several functions.
@Suppress("CyclomaticComplexMethod")
internal fun recordQuizAttempt(
    session: QuizSessionState,
    tap: QuizTapArgs,
    optionIndex: Int,
    sectionSubject: String?,
    meta: QuizItemMeta
) {
    val context = session.core.context
    val scope = session.core.scope
    val question = tap.question
    val options = tap.options
    val correctIndices = tap.correctIndices
    val index = tap.index
    val isCor = correctIndices.contains(optionIndex)
    // 1.2.71: no score++ here anymore —
    // the score is derived from
    // selectedAnswers above, so a
    // restored sitting recomputes it.
    val correctText = options.getOrNull(correctIndices.firstOrNull() ?: 0) ?: ""
    val selectedText = options.getOrNull(optionIndex) ?: ""
    // Optimistic persistence (1.2.48,
    // item 10b): the selection, the
    // grading and the score are
    // already on screen above; the
    // two local records below used
    // to do their disk work INSIDE
    // this tap handler. They now
    // write on IO under a mutex —
    // serial because
    // recordQuestionAttempt is a
    // read-modify-write on shared
    // stats, exactly as the old
    // main-thread order guaranteed.
    scope.launch(Dispatchers.IO) {
        session.core.recordMutex.withLock {
            OfflineStudyVault.recordQuestionAttempt(context, QuestionAttempt(
                subjectTitle = sectionSubject ?: meta.title,
                questionId = question.id ?: "${meta.title}_${index + 1}",
                questionText = question.text ?: "",
                selectedOptionText = selectedText,
                correctOptionText = correctText,
                explanation = question.explanation ?: "",
                isCorrect = isCor
            ))
            // Solve-rate collection (DESIGN.md §3.2 A1): first attempt
            // only. No-op when this device already answered the question,
            // and when the user is not signed in (uid blank) — the
            // attempt is then counted in the local aggregates only, as
            // today. The queue is flushed by WataniGatewaySync with the
            // existing sync triggers.
            OfflineStudyVault.recordFirstAttempt(
                context = context,
                uid = FirebaseAuth.getInstance().currentUser?.uid ?: "",
                questionId = question.id ?: "${meta.title}_${index + 1}",
                selectedIndex = optionIndex,
                isCorrect = isCor,
            )
            // بنك أخطائي (1.2.5): the SAME central
            // grading point also files a wrong
            // answer — with its full re-askable
            // payload — into the personal
            // mistakes bank for spaced review.
            // This one hook covers every bank
            // that renders through QuizScreen
            // (questions/, questions_en/,
            // dawrat_jami3at/, uworld/). The
            // bank is local-only; grading and
            // scoring above are untouched.
            if (!isCor) {
                val (mbBank, mbFile) = MistakeKeys.bankOf(meta.sourcePath, meta.title)
                MistakesBank.recordWrong(
                    context = context,
                    record = sy.medpro.watani.data.MistakeRecord(
                        bank = mbBank,
                        file = mbFile,
                        questionId = question.id,
                        indexInFile = index,
                        subject = sectionSubject ?: meta.subjectName ?: meta.title,
                        stem = question.text ?: "",
                        options = options,
                        correctIndex = correctIndices.first(),
                        explanation = question.explanation ?: "",
                        whyCorrect = question.whyCorrect,
                        whyWrong = question.whyWrong,
                        summary = question.summary,
                        ltr = meta.ltr
                    )
                )
            }
            // 1.2.114: الويدجت يتحدث بعد كل إجابة (هدف اليوم
            // والأخطاء المستحقة والسلسلة) بعد اكتمال التسجيل.
            sy.medpro.watani.ui.widget.Widgets.updateAll(context)
        }
    }
}

@Composable
internal fun DawraResultRows(rows: List<Triple<String, Int, Int>>) {
    rows.forEach { (subjectName, answered, correct) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr(subjectName), fontSize = 13.sp, modifier = Modifier.weight(1f))
            val pct = if (answered > 0) (correct * PERCENT_FACTOR) / answered else 0
            Text(sy.medpro.watani.data.tr("$correct صحيحة من $answered مُجابة ($pct%)"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
internal fun rememberQuizConceptUnit(
    conceptState: sy.medpro.watani.ui.concepts.ConceptUnitsState,
    meta: QuizItemMeta,
    question: QuestionDto
): sy.medpro.watani.data.ConceptUnitDto? {
    // «شرح فكرة هالسؤال» (1.2.13): match this
    // question's topic — the quiz title (the
    // topic it was opened from) plus any topic
    // strings the question itself carries —
    // against the downloaded concept units by
    // normalized exact text match. No match ->
    // null -> no link is rendered at all.
    return remember(
        conceptState.units, meta.subjectName, meta.title,
        question.id, question.topics
    ) {
        if (conceptState.units.isEmpty()) {
            null
        } else {
            val candidates = listOf(meta.title) +
                question.topics.orEmpty()
                    .mapNotNull { it as? String }
            findConceptUnit(
                conceptState.units, meta.subjectName, candidates
            )
        }
    }
}

internal data class QuizItemLocals(
    val options: List<String>,
    val selectedOption: Int?,
    val correctIndices: List<Int>,
    val ruledOutSet: Set<Int>,
    val timeTaken: Int?,
    val spanStart: QuizSectionSpan?,
    val sectionSubject: String?,
    val cardSubjectLabel: String,
    val conceptUnitId: String?
)

@Composable
internal fun QuizQuestionItemBody(
    session: QuizSessionState,
    args: QuizItemArgs,
    meta: QuizItemMeta,
    locals: QuizItemLocals,
    onOpenConceptUnit: (String) -> Unit
) {
    val question = args.question
    val index = args.index
    Column {
        if (locals.spanStart != null) {
            DawraSectionHeader(
                subjectName = locals.spanStart.subjectName,
                count = locals.spanStart.count
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        // 1.2.74: the feedback context for the report + voice-note
        // buttons. The key is the app's canonical question key
        // (explanationKeyOf); a question with neither id nor qid
        // falls back to the sitting-stable key the vault uses, so
        // a report is never dropped for a missing id.
        val feedbackContext = questionFeedbackContextOf(
            question, index, meta, locals.cardSubjectLabel
        )
        QuestionCard(
            questionNumber = args.displayPosition + 1,
            question = question,
            options = locals.options,
            ltr = meta.ltr,
            selectedOption = locals.selectedOption,
            correctIndices = locals.correctIndices,
            isAnswered = locals.selectedOption != null,
            ruledOutIndices = locals.ruledOutSet,
            timeSpentSeconds = locals.timeTaken,
            subjectLabel = locals.cardSubjectLabel,
            enrichment = args.enrichmentOne,
            conceptUnitId = locals.conceptUnitId,
            solutionHidden = session.selfTestMode &&
                index !in session.revealedSolutions,
            solutionRevealed = index in session.revealedSolutions,
            onRevealSolution = if (session.selfTestMode) {
                { session.revealedSolutions =
                    session.revealedSolutions + index }
            } else null,
            feedback = feedbackContext,
            onOpenConceptUnit = onOpenConceptUnit,
            onToggleRuleOut = { optIdx ->
                toggleQuizRuleOut(session, index, locals.selectedOption != null, optIdx)
            },
            onOptionSelected = { optionIndex ->
                // نظام الحساسات (2026-12-14): إشارة إجابة لتحرير
                // التنبيهات المؤجلة، واهتزاز خفيف عند الخطأ
                // بمفتاحه المستقل — لمس الجهاز نفسه، بلا إذن.
                SensorQuizSignal.noteAnswer()
                // 1.2.100: wrong-answer vibration + correct-answer
                // celebration live in the shared QuestionCard.
                handleQuizOptionTap(
                    session,
                    QuizTapArgs(question, index, locals.options, locals.correctIndices),
                    optionIndex,
                    locals.sectionSubject,
                    meta
                )
            }
        )
    }
}


/**
 * سياق إبلاغ السؤال — واحد لزر الإبلاغ ولهزّ الهاتف
 * (نظام الحساسات 2026-12-14) حتى لا يفترق المساران.
 */
internal fun questionFeedbackContextOf(
    question: QuestionDto,
    index: Int,
    meta: QuizItemMeta,
    cardSubjectLabel: String
): QuestionFeedbackContext = QuestionFeedbackContext(
    questionKey = explanationKeyOf(question.id, question.qid)
        ?: "${meta.title}_${index + 1}",
    questionId = question.id ?: question.qid?.toString() ?: "",
    sourcePath = meta.sourcePath ?: "",
    subject = cardSubjectLabel,
    title = meta.title,
    questionTextSnippet = question.text?.take(QUESTION_REPORT_SNIPPET_MAX_CHARS) ?: "",
    ltr = meta.ltr
)
