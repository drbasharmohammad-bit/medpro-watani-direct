package sy.medpro.watani.ui.anki

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.OfflineStudyStats
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk

/**
 * The review-session state of [AnkiFlashcardScreen], held in one
 * remembered object (the DosingLoadState pattern): queue building,
 * session start/reset and grading live here so the screen body
 * stays a flat dispatch. [allCards] is fed by the host's deck
 * loading on every composition, exactly like the captured local
 * it replaces.
 */
internal class AnkiSessionState(
    private val context: Context,
    wrongOnlyInitial: Boolean = false
) {
    var allCards: List<AnkiCard> = emptyList()

    var selectedSubject by mutableStateOf(ANKI_ALL)
    var selectedTopic by mutableStateOf(ANKI_ALL)
    var wrongOnlyMode by mutableStateOf(wrongOnlyInitial)
    var dueOnlyMode by mutableStateOf(false)
    var sessionStarted by mutableStateOf(false)

    // بطاقات الطالب (1.2.54): وضع «بطاقاتي» يعرض شاشة بطاقات الطالب
    // الخاصة (إنشاء/تعديل/حذف/دراسة بنفس FSRS) بدل منتقي المجموعة.
    var myCardsMode by mutableStateOf(false)

    // بوابة الأدوات (1.2.54): إنهاء جلسة مراجعة (بطاقة واحدة على
    // الأقل) = استخدام واحد لأداة البطاقات — مرة واحدة لكل جلسة.
    var sessionUseCounted by mutableStateOf(false)

    var queue by mutableStateOf<List<AnkiCard>>(emptyList())
    var currentIndex by mutableStateOf(0)
    var showAnswer by mutableStateOf(false)
    var reviewedThisSession by mutableStateOf(0)
    var newlyMasteredThisSession by mutableStateOf(0)
    var finished by mutableStateOf(false)

    fun buildQueueFor(subject: String, topic: String, wrong: Boolean, due: Boolean = false): List<AnkiCard> =
        when {
            due -> dueQueueFor(subject, topic)
            wrong -> wrongQueue()
            else -> generalQueueFor(subject, topic)
        }

    /** The due-only queue of [buildQueueFor]: the FSRS-due cards
     * in scope, earliest due first. */
    private fun dueQueueFor(subject: String, topic: String): List<AnkiCard> {
        val dueNow = FsrsStore.dueKeys(context, allCards.map { it.id.toString() }).toSet()
        return allCards.filter { card ->
            card.id.toString() in dueNow &&
                (subject == ANKI_ALL || card.subject == subject) &&
                (topic == ANKI_ALL || card.topic == topic)
        }.sortedBy { FsrsStore.state(context, it.id.toString())?.dueAtMillis ?: Long.MAX_VALUE }
    }

    /** The wrong-only queue of [buildQueueFor]: the wrong cards
     * that are not mastered yet. */
    private fun wrongQueue(): List<AnkiCard> {
        val masteredIds = OfflineStudyVault.statsFlow.value.masteredFlashcardIds
        val wrongIds = OfflineStudyVault.statsFlow.value.wrongFlashcardIds
        return allCards.filter { it.id in wrongIds && it.id !in masteredIds }
    }

    /** The general queue of [buildQueueFor]: the in-scope,
     * unmastered cards whose FSRS due date has arrived. */
    private fun generalQueueFor(subject: String, topic: String): List<AnkiCard> {
        val masteredIds = OfflineStudyVault.statsFlow.value.masteredFlashcardIds
        // FSRS scheduling: a reviewed card leaves the general queue
        // until its due date arrives (vault mastery still removes
        // it outright, exactly as before).
        val srsStates = FsrsStore.states(context, allCards.map { it.id.toString() })
        val now = System.currentTimeMillis()
        return allCards.filter { card ->
            (subject == ANKI_ALL || card.subject == subject) &&
                (topic == ANKI_ALL || card.topic == topic) &&
                card.id !in masteredIds &&
                (srsStates[card.id.toString()] == null || srsStates[card.id.toString()]!!.dueAtMillis <= now)
        }
    }

    fun startSession(subject: String, topic: String, wrong: Boolean, due: Boolean = false) {
        selectedSubject = subject
        selectedTopic = topic
        wrongOnlyMode = wrong
        dueOnlyMode = due
        queue = buildQueueFor(subject, topic, wrong, due)
        currentIndex = 0
        showAnswer = false
        reviewedThisSession = 0
        newlyMasteredThisSession = 0
        finished = false
        sessionUseCounted = false
        sessionStarted = true
    }

    fun backToPicker() {
        sessionStarted = false
        wrongOnlyMode = false
        dueOnlyMode = false
        queue = emptyList()
        currentIndex = 0
        showAnswer = false
        reviewedThisSession = 0
        newlyMasteredThisSession = 0
        finished = false
    }

    fun rebuildSession() {
        queue = buildQueueFor(selectedSubject, selectedTopic, wrongOnlyMode, dueOnlyMode)
        currentIndex = 0
        showAnswer = false
        reviewedThisSession = 0
        newlyMasteredThisSession = 0
        finished = false
    }

    // SRS grading (Anki-style, Nov 2026): every grade
    // schedules this card's next due date in the local
    // SRS store. The vault lists keep their old meaning
    // for the other screens: إعادة = wrong (+unmaster),
    // صعب/جيد = clear wrong, سهل = mastered.
    fun gradeCurrent(card: AnkiCard, grade: AnkiGrade) {
        FsrsStore.grade(context, card.id.toString(), grade)
        when (grade) {
            AnkiGrade.AGAIN -> {
                OfflineStudyVault.addFlashcardWrong(context, card.id)
                if (OfflineStudyVault.statsFlow.value.masteredFlashcardIds.contains(card.id)) {
                    OfflineStudyVault.toggleFlashcardMastered(context, card.id)
                }
                queue = queue + card
            }
            AnkiGrade.HARD, AnkiGrade.GOOD ->
                OfflineStudyVault.removeFlashcardWrong(context, card.id)
            AnkiGrade.EASY -> {
                OfflineStudyVault.addFlashcardMastered(context, card.id)
                newlyMasteredThisSession++
            }
        }
        showAnswer = false
        currentIndex++
        reviewedThisSession++
    }
}

/** The filter projections of [AnkiDeckFacts]: the selected
 * subject's topics and the cards passing the subject/topic
 * filter. */
internal class AnkiFilterFacts(
    val topicsForSubject: List<AnkiTopic>,
    val filteredCards: List<AnkiCard>
)

/** The mastery split of [AnkiDeckFacts]: the mastered card ids
 * and the filtered cards not yet mastered. */
internal class AnkiMasteryFacts(
    val mastered: Set<Int>,
    val unmastered: List<AnkiCard>
)

/** The deck facts [AnkiFlashcardScreen] renders from, computed by
 * [rememberAnkiDeckFacts] in one pass. */
internal class AnkiDeckFacts(
    val loadedSet: AnkiSet?,
    val subjects: List<AnkiSubject>,
    val allCards: List<AnkiCard>,
    val due: AnkiDueFacts,
    val filter: AnkiFilterFacts,
    val mastery: AnkiMasteryFacts
)

/** Holds the loaded deck so the refresh adoption survives
 * recomposition (the screen's old `set` remember). */
internal class AnkiDeckHolder {
    var set by mutableStateOf<AnkiSet?>(null)
}

/**
 * Loads the deck and derives every fact the screen renders:
 * the on-device set (with the background-refresh adoption),
 * the FSRS due ids/counts, the filter projections and the
 * mastery split — the screen's old inline remember chain.
 */
/** Loads the deck into a remembered holder: the on-device set
 * first, then the background-refresh adoption swaps it live. */
@Composable
internal fun rememberAnkiDeckHolder(context: Context): AnkiDeckHolder {
    val holder = remember { AnkiDeckHolder() }

    LaunchedEffect(Unit) {
        holder.set = AnkiRepository(context.applicationContext).load()
    }

    // 1.2.70 O2: load() now returns the on-device set immediately
    // and refreshes in the background; when the refresh adopts a
    // newer set it lands here and swaps the working set live.
    val refreshedSet by AnkiRepository.refreshedSet.collectAsStateWithLifecycle()
    LaunchedEffect(refreshedSet) {
        refreshedSet?.let { holder.set = it }
    }
    return holder
}

/** The FSRS due facts of the deck: due ids + per-subject counts. */
internal class AnkiDueFacts(
    val dueIds: List<String>,
    val dueCountBySubject: Map<String, Int>
)

@Composable
internal fun rememberAnkiDueFacts(
    context: Context,
    subjects: List<AnkiSubject>,
    allCards: List<AnkiCard>
): AnkiDueFacts {
    // FSRS layer (local-only scheduling, build 1.2.54 — FSRS replaced
    // the SM-2-lite scheduler; legacy states migrate on first read):
    // due ids/counts recompute whenever a grade lands
    // (FsrsStore.changes) or the set reloads. Deck card keys are the
    // content-hash Int ids, stringified.
    val srsChanges by FsrsStore.changes.collectAsStateWithLifecycle()
    val dueIds = remember(allCards, srsChanges) {
        if (allCards.isEmpty()) emptyList()
        else FsrsStore.dueKeys(context, allCards.map { it.id.toString() })
    }
    val dueCountBySubject = remember(subjects, srsChanges) {
        subjects.associate { s ->
            s.name to FsrsStore.dueCount(context, s.topics.flatMap { it.cards }.map { it.id.toString() })
        }
    }
    return AnkiDueFacts(dueIds = dueIds, dueCountBySubject = dueCountBySubject)
}

@Composable
internal fun rememberAnkiDeckFacts(
    context: Context,
    session: AnkiSessionState,
    stats: OfflineStudyStats
): AnkiDeckFacts {
    val holder = rememberAnkiDeckHolder(context)

    val loadedSet = holder.set
    val subjects = loadedSet?.subjects.orEmpty()
    val allCards = remember(loadedSet) { loadedSet?.cards.orEmpty() }
    session.allCards = allCards

    val due = rememberAnkiDueFacts(context, subjects, allCards)

    val topicsForSubject = remember(subjects, session.selectedSubject) {
        subjects.firstOrNull { it.name == session.selectedSubject }?.topics.orEmpty()
    }

    val filteredCards = remember(allCards, session.selectedSubject, session.selectedTopic) {
        allCards.filter { card ->
            (session.selectedSubject == ANKI_ALL || card.subject == session.selectedSubject) &&
                (session.selectedTopic == ANKI_ALL || card.topic == session.selectedTopic)
        }
    }

    val mastered = stats.masteredFlashcardIds
    val unmastered = remember(filteredCards, mastered) { filteredCards.filter { it.id !in mastered } }

    return AnkiDeckFacts(
        loadedSet = loadedSet,
        subjects = subjects,
        allCards = allCards,
        due = due,
        filter = AnkiFilterFacts(
            topicsForSubject = topicsForSubject,
            filteredCards = filteredCards
        ),
        mastery = AnkiMasteryFacts(
            mastered = mastered,
            unmastered = unmastered
        )
    )
}

/** The session side-effects of [AnkiFlashcardScreen]: the
 * tool-use counting, the wrong-only direct entry and the
 * in-session filter-change restart. */
@Composable
internal fun AnkiSessionEffects(
    session: AnkiSessionState,
    loadedSet: AnkiSet?,
    wrongOnly: Boolean,
    context: Context
) {
    LaunchedEffect(session.sessionStarted, session.currentIndex, session.queue, session.reviewedThisSession) {
        val sessionComplete = session.sessionStarted && session.queue.isNotEmpty() &&
            session.currentIndex >= session.queue.size
        val shouldCountUse = sessionComplete && session.reviewedThisSession > 0 && !session.sessionUseCounted
        if (shouldCountUse) {
            session.sessionUseCounted = true
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "flashcards")
        }
    }

    // Wrong-only entry (e.g. from the mistakes screen) starts directly; otherwise
    // the subject picker is the default state — never a mixed all-subjects session.
    LaunchedEffect(loadedSet) {
        if (loadedSet != null && wrongOnly && !session.sessionStarted) {
            session.startSession(ANKI_ALL, ANKI_ALL, true)
        }
    }

    // Changing the subject/topic filter inside a session starts a fresh session.
    var lastSelection by remember { mutableStateOf(session.selectedSubject to session.selectedTopic) }
    LaunchedEffect(session.selectedSubject, session.selectedTopic) {
        if (lastSelection == session.selectedSubject to session.selectedTopic) return@LaunchedEffect
        lastSelection = session.selectedSubject to session.selectedTopic
        if (session.sessionStarted && !session.wrongOnlyMode && !session.dueOnlyMode) {
            session.queue = session.buildQueueFor(session.selectedSubject, session.selectedTopic, false)
            session.currentIndex = 0
            session.showAnswer = false
            session.reviewedThisSession = 0
            session.newlyMasteredThisSession = 0
            session.finished = false
        }
    }
}

/** The scaffold content of [AnkiFlashcardScreen]: loading /
 * picker / live-session dispatch inside the padded column. */
@Composable
internal fun ColumnScope.AnkiScreenContent(
    session: AnkiSessionState,
    deck: AnkiDeckFacts,
    stats: OfflineStudyStats,
    onBack: () -> Unit
) {
    if (deck.loadedSet == null) {
        AnkiLoadingBox()
    } else if (!session.sessionStarted) {
        AnkiPickerBody(
            session = session,
            pickerState = AnkiPickerState(
                subjects = deck.subjects,
                allCards = deck.allCards,
                mastered = deck.mastery.mastered,
                wrongCount = stats.wrongFlashcardIds.size,
                dueCount = deck.due.dueIds.size,
                dueCountBySubject = deck.due.dueCountBySubject
            ),
            callbacks = AnkiPickerCallbacks(
                onSubjectSelected = { name -> session.startSession(name, ANKI_ALL, false) },
                onMixedSelected = { session.startSession(ANKI_ALL, ANKI_ALL, false) },
                onWrongSelected = { session.startSession(ANKI_ALL, ANKI_ALL, true) },
                onDueSelected = { session.startSession(ANKI_ALL, ANKI_ALL, false, due = true) }
            )
        )
    } else {
        AnkiSessionBody(session = session, deck = deck, onBack = onBack)
    }
}

@Composable
internal fun AnkiLoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = brandInk())
    }
}

/** The selection callbacks of [AnkiPickerBody], bundled so the
 * picker keeps its session and deck state separate. */
internal class AnkiPickerCallbacks(
    val onSubjectSelected: (String) -> Unit,
    val onMixedSelected: () -> Unit,
    val onWrongSelected: () -> Unit,
    val onDueSelected: () -> Unit
)

/** The picker branch of the screen body: deck switcher + the
 * ready deck's subject picker (or the student's own cards). */
@Composable
internal fun ColumnScope.AnkiPickerBody(
    session: AnkiSessionState,
    pickerState: AnkiPickerState,
    callbacks: AnkiPickerCallbacks
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DeckSwitcherRow(session.myCardsMode) { session.myCardsMode = it }
        Spacer(modifier = Modifier.height(12.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (session.myCardsMode) {
                UserCardsHome()
            } else {
                AnkiSubjectPicker(
                    state = pickerState,
                    onSubjectSelected = callbacks.onSubjectSelected,
                    onMixedSelected = callbacks.onMixedSelected,
                    onWrongSelected = callbacks.onWrongSelected,
                    onDueSelected = callbacks.onDueSelected
                )
            }
        }
    }
}

/** The session branch of the screen body: mode header (or the
 * filter bar), then the empty / mastered / due / finished states
 * or the live card + grading area. */
/** The session body's header: the wrong-only / due-only title,
 * or the subject+topic filter bar in a normal session. */
@Composable
internal fun AnkiModeHeader(session: AnkiSessionState, deck: AnkiDeckFacts) {
    if (session.wrongOnlyMode) {
        Text(
            text = "مراجعة البطاقات الخاطئة",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = errorInk(),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    } else if (session.dueOnlyMode) {
        Text(
            text = "مراجعة مستحقات اليوم",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = brandInk(),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    } else {
        AnkiFilterBar(
            state = AnkiFilterState(
                subjects = deck.subjects.map { it.name },
                topics = deck.filter.topicsForSubject.map { it.name },
                selectedSubject = session.selectedSubject,
                selectedTopic = session.selectedTopic
            ),
            onSubjectSelected = { name ->
                session.selectedSubject = name
                session.selectedTopic = ANKI_ALL
            },
            onTopicSelected = { session.selectedTopic = it }
        )
    }
}

@Composable
internal fun ColumnScope.AnkiSessionBody(
    session: AnkiSessionState,
    deck: AnkiDeckFacts,
    onBack: () -> Unit
) {
    AnkiModeHeader(session = session, deck = deck)
    Spacer(modifier = Modifier.height(12.dp))

    if (deck.allCards.isEmpty()) {
        AnkiEmptyState(
            title = "لا توجد بطاقات متاحة.",
            message = "لم يتم تحميل مجموعة البطاقات بعد. تحقق من الاتصال بالإنترنت، أو ستظهر البطاقات المحفوظة عند توفرها."
        )
    } else if (deck.mastery.unmastered.isEmpty() && !session.finished) {
        AnkiAllMasteredBox(onBack = onBack)
    } else if (session.queue.isEmpty()) {
        // SRS: everything in scope is scheduled for later —
        // that is not "all mastered", so say so plainly.
        AnkiNothingDueBox(onBackToPicker = { session.backToPicker() })
    } else if (session.finished || session.currentIndex >= session.queue.size) {
        AnkiFinishedBox(session = session)
    } else {
        val card = session.queue[session.currentIndex.coerceAtMost(session.queue.lastIndex)]
        AnkiCardArea(session = session, card = card)
        AnkiGradeArea(session = session, card = card)
    }
}

/** The deck facts [AnkiSubjectPicker] renders from, bundled so
 * the picker keeps its four selection callbacks separate. */
internal class AnkiPickerState(
    val subjects: List<AnkiSubject>,
    val allCards: List<AnkiCard>,
    val mastered: Set<Int>,
    val wrongCount: Int,
    val dueCount: Int,
    val dueCountBySubject: Map<String, Int>
)

/** The filter facts [AnkiFilterBar] renders from, bundled so the
 * bar keeps its two selection callbacks separate. */
internal class AnkiFilterState(
    val subjects: List<String>,
    val topics: List<String>,
    val selectedSubject: String,
    val selectedTopic: String
)
