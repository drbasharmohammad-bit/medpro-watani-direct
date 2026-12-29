package sy.medpro.watani.ui.quiz

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuestionTimerClock
import sy.medpro.watani.data.WataniGatewaySync
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.WarningAmber
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.concepts.rememberConceptUnits

/**
 * Batch 5.4 (detekt LongMethod/Cyclomatic on QuizScreen): the
 * sitting's state holder. Every state, remember key and derived
 * value is created in [rememberQuizSessionState] exactly as the
 * host created them inline before; the host and its children now
 * read/write them through this holder (F-14 semantics unchanged:
 * answers and ruled-out sets are rememberSaveable, keyed by the
 * question set as before).
 */
internal class QuizSessionCore(
    val context: Context,
    val scope: CoroutineScope,
    val recordMutex: Mutex,
    val conceptState: ConceptUnitsState,
    val listState: LazyListState
)

internal class QuizAnswerStates(
    val answers: MutableState<Map<Int, Int>>,
    val ruledOut: MutableState<Map<Int, Set<Int>>>,
    val times: MutableState<Map<Int, Int>>,
    val order: MutableState<List<Int>?>
)

@Suppress("LongParameterList") // the session's UI state bundle
internal class QuizUiStates(
    val timer: MutableState<Int>,
    // ساعة السؤال الحقيقية (ساعة رتيبة، تتوقف بالخلفية):
    // العرض فوقها، وزمن الحل المسجل يقرأ منها مباشرة.
    val timerClock: QuestionTimerClock,
    val reference: MutableState<Boolean>,
    val restored: MutableState<Boolean>,
    val reset: MutableState<Boolean>,
    // 1.2.75 universal resume: the key of the last question the
    // student was looking at (never an index — see
    // QuizProgress.lastQuestionKey). The scroll effect below
    // keeps it current; the persist effect saves it with the
    // answers, so one record carries the whole sitting.
    val position: MutableState<String?>,
    // 1.2.93 «اختبر نفسك»: full-dawra self-test mode — while ON
    // the solution/explanation stay hidden after answering.
    val selfTest: MutableState<Boolean>,
    // 1.2.113: questions whose solution the student revealed one
    // by one inside «اختبر نفسك» (owner's order) — per question,
    // the rest stay hidden; reset clears it with the answers.
    val revealed: MutableState<Set<Int>>
)

internal class QuizDerivedKeys(
    val quizKey: String,
    val questionKeys: List<String>,
    val score: Int,
    val displayOrder: List<Int>
)

internal class QuizDerivedStats(
    val averageSeconds: Int,
    val accuracyPercent: Int,
    val pacerColor: Color
)

internal class QuizSessionState(
    val core: QuizSessionCore,
    answers: QuizAnswerStates,
    ui: QuizUiStates,
    val keys: QuizDerivedKeys,
    val stats: QuizDerivedStats
) {
    var selectedAnswers by answers.answers
    var ruledOutMap by answers.ruledOut
    var questionTimes by answers.times
    var questionOrder by answers.order
    var activeQuestionTimerSeconds by ui.timer
    val timerClock: QuestionTimerClock = ui.timerClock
    var showReferenceSheet by ui.reference
    var progressRestored by ui.restored
    var showResetConfirm by ui.reset
    var lastVisibleQuestionKey by ui.position
    var selfTestMode by ui.selfTest
    var revealedSolutions by ui.revealed
}

@Composable
internal fun rememberQuizSessionState(
    questions: List<QuestionDto>,
    sourcePath: String?,
    subjectName: String?,
    title: String,
    // 1.2.93: «اختبر نفسك» is offered on every question screen.
    selfTestAvailable: Boolean = false
): QuizSessionState {
    val context = androidx.compose.ui.platform.LocalContext.current
    // «ادرس مع ميد برو» (1.2.13): the downloaded concepts pack, if
    // any. Empty (no pack on device) -> no question gets a concept
    // link and this screen behaves exactly as in 1.2.12.
    val conceptState = rememberConceptUnits()
    val scope = rememberCoroutineScope()
    // Serializes the background tap-time records (1.2.48, item 10b).
    val recordMutex = remember { Mutex() }
    // F-14: in-progress answers survive process death / activity
    // recreation via rememberSaveable (the quiz is keyed by its
    // question set: a different quiz instance starts clean because
    // the caller composes a fresh screen state per quiz). Previously
    // plain remember{} lost every answer when Android killed the
    // process mid-quiz.
    val answersState = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(mapOf<Int, Int>()) }
    val ruledOutState = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(mapOf<Int, Set<Int>>()) }
    val timesState = remember { mutableStateOf(mapOf<Int, Int>()) }
    val timerState = remember { mutableStateOf(0) }
    val timerClock = remember { QuestionTimerClock() }
    val referenceState = remember { mutableStateOf(false) }
    val restoredState = remember { mutableStateOf(false) }
    // 1.2.71: presented order for the randomise button — a list of
    // ORIGINAL question indices (null = the bank's own order).
    // «دورة كاملة» sittings (sections non-empty) never shuffle:
    // their order is structural, and the button is not rendered.
    val orderState = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<List<Int>?>(null) }
    val resetState = remember { mutableStateOf(false) }
    val revealedState = androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf<Set<Int>>(emptySet())
    }
    val positionState = remember { mutableStateOf<String?>(null) }
    // 1.2.93: the saved student choice (default ON the first
    // time) decides the full-dawra sitting's opening state.
    val selfTestState = remember {
        mutableStateOf(selfTestAvailable && SelfTestModePrefs.isEnabled(context))
    }
    val derived = rememberQuizDerived(
        questions,
        QuizAnswerStates(answersState, ruledOutState, timesState, orderState),
        QuizUiStates(
            timerState, timerClock, referenceState, restoredState,
            resetState, positionState, selfTestState, revealedState
        ),
        QuizSourceMeta(sourcePath, subjectName, title)
    )
    val listState = rememberLazyListState()
    return QuizSessionState(
        core = QuizSessionCore(context, scope, recordMutex, conceptState, listState),
        answers = QuizAnswerStates(answersState, ruledOutState, timesState, orderState),
        ui = QuizUiStates(
            timerState, timerClock, referenceState, restoredState,
            resetState, positionState, selfTestState, revealedState
        ),
        keys = derived.first,
        stats = derived.second
    )
}

@Composable
internal fun QuizInitEffect(session: QuizSessionState) {
    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(session.core.context)
    }
}

@Composable
internal fun QuizRestoreEffect(session: QuizSessionState) {
    val context = session.core.context
    LaunchedEffect(session.keys.quizKey) {
        val saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
            sy.medpro.watani.data.QuizProgressStore.load(context, session.keys.quizKey)
        }
        if (saved != null) {
            // Fill-only merge: an answer given in the moments
            // before the restore landed is never overwritten.
            val mergedAnswers = session.selectedAnswers.toMutableMap()
            saved.answers.forEach { (qKey, option) ->
                val index = session.keys.questionKeys.indexOf(qKey)
                if (index >= 0 && index !in mergedAnswers) mergedAnswers[index] = option
            }
            session.selectedAnswers = mergedAnswers
            val mergedRuledOut = session.ruledOutMap.toMutableMap()
            saved.ruledOut.forEach { (qKey, indices) ->
                val index = session.keys.questionKeys.indexOf(qKey)
                if (index >= 0 && index !in mergedRuledOut) mergedRuledOut[index] = indices
            }
            session.ruledOutMap = mergedRuledOut
            // 1.2.75 universal resume: land exactly where the
            // student stopped. The key maps through the PRESENTED
            // order, so a shuffled sitting still lands on the
            // same question; an unknown key (a question removed
            // by a bank update) stays at the top.
            val savedKey = saved.lastQuestionKey
            if (!savedKey.isNullOrBlank()) {
                session.lastVisibleQuestionKey = savedKey
                val listIndex = sy.medpro.watani.data.QuizPositionKeys
                    .listIndexForQuestionKey(
                        session.keys.displayOrder,
                        session.keys.questionKeys,
                        savedKey
                    )
                if (listIndex >= 0) {
                    session.core.listState.scrollToItem(listIndex)
                }
            }
        }
        session.progressRestored = true
    }
}

/**
 * 1.2.75 universal resume: the scroll tracker. The first
 * visible list item maps back to its question key (the stats
 * header is item 0 and maps to nothing) and, debounced so a
 * fling writes once instead of per frame, becomes the
 * sitting's saved position — the persist effect below writes
 * it to disk together with the answers.
 */
@Composable
internal fun QuizScrollPositionEffect(session: QuizSessionState) {
    val listState = session.core.listState
    // Keyed on the presented order as well as the list state:
    // «خلط الأسئلة» rebuilds displayOrder, and the mapping
    // from a visible item back to its question must follow the
    // NEW order, not the one captured when the effect launched.
    val displayOrder = session.keys.displayOrder
    val questionKeys = session.keys.questionKeys
    LaunchedEffect(listState, displayOrder, questionKeys) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex }
            .debounce(SCROLL_POSITION_DEBOUNCE_MS)
            .collect { listIndex ->
                val key = sy.medpro.watani.data.QuizPositionKeys
                    .questionKeyForListIndex(displayOrder, questionKeys, listIndex)
                if (key != null && key != session.lastVisibleQuestionKey) {
                    session.lastVisibleQuestionKey = key
                }
            }
    }
}

@Composable
internal fun QuizPersistEffect(session: QuizSessionState) {
    val context = session.core.context
    // Persist on every change once the restore has run (saves are
    // gated so the pre-restore empty state can never clobber the
    // stored sitting, and an all-empty state writes nothing — the
    // reset button's clear() is therefore final). The scroll
    // position rides in the SAME record as the answers (1.2.75):
    // a student who only scrolled — no answer yet — still
    // resumes where they stopped, and the two can never disagree.
    LaunchedEffect(
        session.selectedAnswers,
        session.ruledOutMap,
        session.lastVisibleQuestionKey,
        session.progressRestored
    ) {
        if (!session.progressRestored) return@LaunchedEffect
        if (session.selectedAnswers.isEmpty() && session.ruledOutMap.isEmpty() &&
            session.lastVisibleQuestionKey == null
        ) return@LaunchedEffect
        val answersSnapshot = session.selectedAnswers
        val ruledOutSnapshot = session.ruledOutMap
        val positionSnapshot = session.lastVisibleQuestionKey
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            sy.medpro.watani.data.QuizProgressStore.save(
                context,
                session.keys.quizKey,
                sy.medpro.watani.data.QuizProgress(
                    answers = answersSnapshot.entries.associate { (index, option) ->
                        session.keys.questionKeys[index] to option
                    },
                    ruledOut = ruledOutSnapshot.entries.associate { (index, indices) ->
                        session.keys.questionKeys[index] to indices
                    },
                    lastQuestionKey = positionSnapshot
                ),
                // تحديث ملف الدورة لا يمسح إجابات أسئلة حذفها:
                // الحفظ يدمج الغائب ويبقيه (انظر mergePreservingAbsent).
                presentQuestionKeys = session.keys.questionKeys.toSet()
            )
        }
    }
}

/**
 * مؤقت السؤال الحقيقي (أمر المالك 2026-12-23): الثواني من
 * ساعة رتيبة ([QuestionTimerClock] على elapsedRealtime)، لا
 * بعدّ نبضات delay التي تنحرف متراكمة. يبدأ من الصفر عند كل
 * إجابة جديدة، ويتوقف عند خروج التطبيق للخلفية فلا يُحتسب
 * زمنها زمنَ حل، ويقف نهائياً عند إتمام كل الأسئلة فلا عدّ
 * وهمي بعدها. النبضة هنا للعرض فقط (ربع ثانية) — الرقم
 * نفسه محسوب من الساعة لحظة عرضه وتسجيله.
 */
@Composable
internal fun QuizTimerEffect(session: QuizSessionState, questions: List<QuestionDto>) {
    val context = session.core.context
    val scope = session.core.scope
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumed by remember {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> resumed = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val answeredCount = session.selectedAnswers.size
    val hasActiveQuestion = questions.isNotEmpty() && answeredCount < questions.size
    // الخلفية تجمّد الساعة والعودة تستأنفها — ما دام سؤال
    // فعّال قائماً؛ بعد الإتمام لا استئناف أبداً.
    LaunchedEffect(resumed, hasActiveQuestion) {
        val now = SystemClock.elapsedRealtime()
        if (resumed && hasActiveQuestion) {
            session.timerClock.resume(now)
        } else {
            session.timerClock.pause(now)
        }
        session.activeQuestionTimerSeconds = session.timerClock.elapsedSeconds(now)
    }
    LaunchedEffect(answeredCount, questions.size) {
        session.timerClock.reset(
            SystemClock.elapsedRealtime(),
            running = hasActiveQuestion && resumed
        )
        session.activeQuestionTimerSeconds = 0
        if (questions.isNotEmpty() && answeredCount == questions.size) {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            if (user != null) {
                scope.launch(Dispatchers.IO) {
                    try {
                        WataniGatewaySync.ensureAndSyncUser(context, user)
                    } catch (_: Exception) {}
                }
            }
        }
        if (!hasActiveQuestion) return@LaunchedEffect
        while (true) {
            delay(TIMER_DISPLAY_TICK_MILLIS)
            session.activeQuestionTimerSeconds =
                session.timerClock.elapsedSeconds(SystemClock.elapsedRealtime())
        }
    }
}

private const val TIMER_DISPLAY_TICK_MILLIS = 250L

@Composable
internal fun QuizExitSyncEffect(session: QuizSessionState) {
    val context = session.core.context
    // Points sync on quiz exit (Nov 2026 leaderboard fix): the old code
    // synced only when every question was answered, so a partial quiz
    // never moved the leaderboard until the next cold start or full
    // quiz. Leaving a quiz with answers now attempts a push of the
    // current totals too (same idempotent absolute set, same swallowed
    // errors) — since 1.2.15 the attempt passes through the batching
    // gate in WataniGatewaySync, so it reaches the network only when
    // progress changed and the minimum sync interval has passed.
    val latestAnswers by rememberUpdatedState(session.selectedAnswers)
    DisposableEffect(Unit) {
        onDispose {
            if (latestAnswers.isNotEmpty()) {
                val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                if (user != null) {
                    val appContext = context.applicationContext
                                        // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
                            // deliberately ownerless — a short, self-contained, fully
                            // try/caught side effect whose result nobody awaits and whose
                            // loss on process death is acceptable (the durable state lives
                            // on disk / is re-driven by the next trigger). Do NOT convert
                            // it into a stored Job unless a caller needs its result or its
                            // cancellation; if it ever grows a result, it moves to a
                            // lifecycle-owned scope instead.
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            WataniGatewaySync.ensureAndSyncUser(appContext, user)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
    }
}

internal class QuizSourceMeta(
    val sourcePath: String?,
    val subjectName: String?,
    val title: String
)

@Composable
internal fun rememberQuizDerived(
    questions: List<QuestionDto>,
    answers: QuizAnswerStates,
    ui: QuizUiStates,
    meta: QuizSourceMeta
): Pair<QuizDerivedKeys, QuizDerivedStats> {
    val keys = rememberQuizKeys(questions, answers, meta)
    val stats = rememberQuizStats(answers, ui, keys.score)
    return keys to stats
}

@Composable
internal fun rememberQuizKeys(
    questions: List<QuestionDto>,
    answers: QuizAnswerStates,
    meta: QuizSourceMeta
): QuizDerivedKeys {
    var selectedAnswers by answers.answers
    var questionOrder by answers.order
    // 1.2.71 (Dr. Morhaf): the score is DERIVED from the answers,
    // never accumulated — a sitting restored from the progress
    // store (below) recomputes its exact score, where the old
    // accumulated counter restarted at zero after any restore
    // (the latent half of F-14). F-08 semantics are preserved: a
    // question whose key is invalid (empty correctIndices) never
    // counts, exactly as the old guarded increment behaved.
    val score = remember(selectedAnswers, questions) {
        questions.indices.count { index ->
            val selected = selectedAnswers[index]
            selected != null && getCorrectIndices(
                questions[index],
                questions[index].options ?: emptyList()
            ).contains(selected)
        }
    }
    // 1.2.71 (Dr. Morhaf): durable per-quiz progress. The store is
    // keyed by the quiz's identity and, inside it, by each
    // QUESTION's own key (id / qid / stem hash) — never by the
    // presented index — so leaving and returning restores the
    // sitting exactly, a shuffled order cannot rebind an answer
    // to the wrong question, and the UWorld language copies (same
    // question ids, different source paths) stay separate
    // sittings. The restore is SILENT by construction: it only
    // fills state — every vault/mistakes record still happens
    // exclusively inside the tap handler below.
    val quizKey = remember(meta.sourcePath, meta.subjectName, meta.title) {
        sy.medpro.watani.data.QuizProgressKeys.quizKey(meta.sourcePath, meta.subjectName, meta.title)
    }
    val questionKeys = remember(questions) {
        questions.map { question ->
            sy.medpro.watani.data.QuizProgressKeys.questionKey(
                question.id, question.qid, question.text
            )
        }
    }
    val displayOrder = remember(questions, questionOrder) {
        val order = questionOrder
        if (order == null || order.size != questions.size ||
            order.toSet() != questions.indices.toSet()
        ) {
            questions.indices.toList()
        } else {
            order
        }
    }
    return QuizDerivedKeys(quizKey, questionKeys, score, displayOrder)
}

@Composable
internal fun rememberQuizStats(
    answers: QuizAnswerStates,
    ui: QuizUiStates,
    score: Int
): QuizDerivedStats {
    var selectedAnswers by answers.answers
    var questionTimes by answers.times
    var activeQuestionTimerSeconds by ui.timer
    // السرعة مجملاً لا لكل سؤال (أمر المالك 2026-12-28):
    // مجموع زمن حل كل الأسئلة المنجزة + زمن السؤال الحالي
    // الجاري، مقسوماً على عدد المنجز. البسط متصل لحظة
    // الكبس (المؤقت الجاري ينتقل للمجموع) فلا يقفز الرقم
    // عشوائياً مع كل إجابة، ويتحدث حياً وهو ظاهر فوق.
    val answeredCount = selectedAnswers.size
    val totalSeconds = questionTimes.entries
        .filter { it.key in selectedAnswers }
        .sumOf { it.value } + activeQuestionTimerSeconds
    // تقريب لأقرب عدد صحيح — لا اقتطاع يصغّر الرقم الحقيقي.
    val averageSeconds = if (answeredCount == 0) {
        0
    } else {
        (totalSeconds + answeredCount / 2) / answeredCount
    }
    val accuracyPercent = remember(selectedAnswers, score) {
        if (selectedAnswers.isEmpty()) {
            0
        } else {
            (score * PERCENT_FACTOR + selectedAnswers.size / 2) / selectedAnswers.size
        }
    }
    val pacerColor by animateColorAsState(
        targetValue = when {
            activeQuestionTimerSeconds < 50 -> SuccessGreen
            activeQuestionTimerSeconds <= 75 -> WarningAmber
            else -> ErrorRed
        },
        label = sy.medpro.watani.data.tr("pacerColor")
    )
    return QuizDerivedStats(averageSeconds, accuracyPercent, pacerColor)
}
