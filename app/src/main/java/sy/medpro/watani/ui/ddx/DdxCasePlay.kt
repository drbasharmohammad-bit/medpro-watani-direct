package sy.medpro.watani.ui.ddx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.debounce
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.data.DdxStageDto
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * One DDx case in play (Wave 5 cluster 5 batch 5.3: extracted
 * from DdxTrainerScreen.kt for the DdxCasePlay and
 * DdxTrainerScreen Cyclomatic/LongMethod cures). Presentation,
 * staged reveal, working list, commit, reveal. Phases: 0 =
 * staged play, 1 = commit decision, 2 = reveal (locked). The
 * state lives in [DdxCasePlay]; the sections below are its
 * children, bodies verbatim. The reveal cards and the diagnosis
 * picker live in DdxCasePlayParts.kt.
 */

/** Play-phase snapshot handed to the play-section children. */
data class DdxPlayState(
    val stages: List<DdxStageDto>,
    val revealedCount: Int,
    val phase: Int,
    val working: List<DdxListEntry>
)

/** Commit-phase snapshot (danger extras + must-not-miss flags). */
data class DdxCommitState(
    val dangerExtras: List<DdxListEntry>,
    val mnmSelected: Set<DdxListEntry>
)

/** Reveal-phase snapshot handed to [DdxRevealSection]. */
data class DdxRevealState(
    val case: DdxCaseDto,
    val score: DdxScoreBreakdown?,
    val dangerRanks: Set<Int>,
    val practiceRun: Boolean
)

/** List-edit callbacks shared by the working list and the
 * danger list. */
data class DdxListEditCallbacks(
    val onMove: (Int, Int) -> Unit,
    val onRemove: (Int, DdxListEntry) -> Unit,
    val onToggleMnm: (DdxListEntry, Boolean) -> Unit,
    val onPick: (DdxListEntry) -> Unit
)

/** The two lists' edit bundles of the play section. */
data class DdxPlayEdits(
    val working: DdxListEditCallbacks,
    val danger: DdxListEditCallbacks
)

/** Phase-advance callbacks of the play section. */
data class DdxPlayCallbacks(
    val onRevealNext: () -> Unit,
    val onAdvanceToCommit: () -> Unit,
    val onCommit: () -> Unit
)

@Composable
internal fun DdxCasePlay(
    case: DdxCaseDto,
    dictionary: List<DdxDictionaryEntry>,
    hasFirstAttempt: Boolean,
    onFirstAttemptSaved: () -> Unit,
    onExitToList: () -> Unit
) {
    val context = LocalContext.current
    val caseId = case.id ?: ""
    val stages = remember(caseId) { case.stagedData.orEmpty().sortedBy { it.stage ?: Int.MAX_VALUE } }
    // 1.2.75 universal resume: an unfinished play restores its
    // phase, reveal count and lists; a shorter re-downloaded
    // pack clamps the reveal count to its own stages. A committed
    // play never restores (its first attempt is saved separately).
    val session = remember(caseId) {
        DdxPlaySessionState().apply {
            val saved = DdxPlayProgressStore.load(context, caseId)
            if (saved != null) {
                phase = saved.phase
                revealedCount = saved.revealedCount.coerceIn(0, stages.size)
                working = saved.working
                mnmSelected = saved.mnmSelected
                dangerExtras = saved.dangerExtras
            }
        }
    }

    // Every edit is saved (debounced); the commit (phase 2)
    // clears the saved play instead, so re-opening starts fresh.
    LaunchedEffect(session) {
        snapshotFlow {
            DdxPlaySnapshot(
                phase = session.phase,
                revealedCount = session.revealedCount,
                working = session.working,
                mnmSelected = session.mnmSelected,
                dangerExtras = session.dangerExtras
            )
        }
            .debounce(DDX_PLAY_PROGRESS_DEBOUNCE_MS)
            .collect { snapshot ->
                if (snapshot.phase == 2) {
                    DdxPlayProgressStore.clear(context, caseId)
                } else {
                    DdxPlayProgressStore.save(
                        context, caseId,
                        DdxPlayProgress(
                            phase = snapshot.phase,
                            revealedCount = snapshot.revealedCount,
                            working = snapshot.working,
                            mnmSelected = snapshot.mnmSelected,
                            dangerExtras = snapshot.dangerExtras
                        )
                    )
                }
            }
    }
    val dangerRanks = remember(caseId) { ddxReferenceMustNotMiss(case).mapNotNull { it.rank }.toSet() }
    val wiring = ddxPlayWiring(
        input = DdxPlayWiringInput(
            session = session,
            stages = stages,
            case = case,
            hasFirstAttempt = hasFirstAttempt
        ),
        sink = DdxCommitSink(
            context = context,
            caseId = caseId,
            onFirstAttemptSaved = onFirstAttemptSaved,
            onOutcome = { result, wasPractice ->
                session.breakdown = result
                session.practiceRun = wasPractice
                session.phase = 2
            }
        )
    )

    DdxCasePlayColumn(
        state = DdxPlayColumnState(
            case = case,
            phase = session.phase,
            hasFirstAttempt = hasFirstAttempt,
            reveal = DdxRevealState(
                case = case,
                score = session.breakdown,
                dangerRanks = dangerRanks,
                practiceRun = session.practiceRun
            )
        ),
        args = DdxPlaySectionArgs(
            play = wiring.playState,
            dictionary = dictionary,
            edits = wiring.edits,
            commit = wiring.commitState,
            callbacks = wiring.callbacks
        ),
        onReplay = {
            // Replay: fresh run, marked practice when a first
            // attempt already exists for this case.
            session.phase = 0
            session.revealedCount = 0
            session.working = emptyList()
            session.mnmSelected = emptySet()
            session.dangerExtras = emptyList()
            session.breakdown = null
            session.practiceRun = false
        },
        onExitToList = onExitToList
    )
}

/** The presentation card: the only data visible before any
 * stage, verbatim. */
@Composable
internal fun DdxPresentationCard(case: DdxCaseDto, hasFirstAttempt: Boolean, phase: Int) {
Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth()
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text("بطاقة التقديم", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        Spacer(modifier = Modifier.height(8.dp))
        val pres = case.presentation
        Text(
            listOfNotNull(
                pres?.age?.let { "العمر: $it سنة" },
                ddxSexLabel(pres?.sex).takeIf { it.isNotBlank() }?.let { "الجنس: $it" },
                pres?.settingAr?.let { "السياق: $it" }
            ).joinToString(" • "),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(pres?.chiefComplaintTextAr ?: case.chiefComplaintAr ?: "", fontSize = 15.sp)
        if (hasFirstAttempt && phase != 2) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "هذه إعادة لعب — تُوسم «تدريب» ولا تستبدل محاولتك الأولى المحفوظة.",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
        }
    }
}
}

/** The reveal section: final diagnosis, reference ranking,
 * danger set, red flags, teaching summary, score, then the
 * replay / exit actions — the cards live in
 * DdxCasePlayParts.kt. */
@Composable
internal fun DdxRevealSection(
    state: DdxRevealState,
    onReplay: () -> Unit,
    onExitToList: () -> Unit
) {
    val case = state.case
    val score = state.score
    DdxFinalDiagnosisCard(case)
    DdxReferenceRankingList(case, score, state.dangerRanks)
    DdxDangerStatusCard(score)
    DdxRedFlagsCard(case)
    DdxTeachingSummaryCard(case)
    DdxScoreCard(score, state.practiceRun)
    Button(
        shape = MaterialTheme.shapes.medium,
        onClick = onReplay,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
    ) {
        Text("إعادة اللعب (تدريب)", fontWeight = FontWeight.Bold)
    }
    OutlinedButton(
        onClick = onExitToList,
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Text("عودة إلى قائمة الحالات", fontWeight = FontWeight.Bold)
    }
}

/** The staged-play / commit section, verbatim structure: the
 * revealed stages, the working-list editor, and (in the commit
 * phase) the danger additions and the commit action. */
@Composable
internal fun DdxPlaySection(
    play: DdxPlayState,
    dictionary: List<DdxDictionaryEntry>,
    edits: DdxPlayEdits,
    commit: DdxCommitState,
    callbacks: DdxPlayCallbacks
) {
    val allRevealed = play.revealedCount >= play.stages.size
    val workingKeys = play.working.mapNotNull { it.keyEn?.let { en -> ddxMatchKey(en) } }.toSet()
    // Revealed stages stay visible; reveal is strictly in order.
    play.stages.take(play.revealedCount).forEach { stage ->        DdxStageCard(stage)
    }
    DdxRevealNextButton(play, allRevealed, callbacks)
    DdxWorkingListCard(
        play = play, dictionary = dictionary, workingKeys = workingKeys,
        commit = commit, edit = edits.working
    )
    DdxCommitPhaseSection(play, commit, dictionary, edits, callbacks)

}

/** One revealed stage card, verbatim. */
@Composable
internal fun DdxStageCard(stage: DdxStageDto) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "المرحلة ${stage.stage ?: ""}: ${stage.titleAr ?: ""}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(8.dp))
                stage.itemsAr.orEmpty().forEach { item ->
                    Text("• $item", fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
}

/** The working-list editor card, verbatim. */
@Composable
internal fun DdxWorkingListCard(
    play: DdxPlayState,
    dictionary: List<DdxDictionaryEntry>,
    workingKeys: Set<String>,
    commit: DdxCommitState,
    edit: DdxListEditCallbacks
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                when {
                    play.phase == 1 -> "الالتزام النهائي — (أ) قائمة الأرجح احتماليةً"
                    play.revealedCount == 0 -> "المسودة الأولى (اختيارية — بلا تنقيط، يمكن تخطّيها بفتح المرحلة الأولى)"
                    else -> "القائمة العاملة — حدّثها بعد كل مرحلة"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            if (play.phase == 1) {
                Text(
                    "رتّب القائمة من الأرجح إلى الأقل ترجيحًا، وعلّم بمربع «لا يُفوَّت» كل تشخيص مهدِّد إن فُوّت.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            if (play.phase == 0 && play.revealedCount == 0) {
                Text(
                    "أضف 2–4 تشخيصات تخطر لك من الشكاية وحدها قبل رؤية أي معطيات — هذه المسودة للتدريب الذهني ولا تُنقَّط.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (play.working.isEmpty()) {
                Text(
                    "القائمة فارغة — أضف تشخيصات من المنتقي بالأسفل.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            } else {
            DdxWorkingRows(play.working, play.phase, commit.mnmSelected, edit)
            if (play.phase == 0) {
                DdxDiagnosisPicker(
                    dictionary = dictionary,
                    excludedKeys = workingKeys,
                    allowFreeText = true,
                    fieldLabel = "إضافة تشخيص",
                    onPick = { entry -> edit.onPick(entry) }
                )
            }
            }
        }
    }
}

/** The rows of the working list, verbatim. */
@Composable
internal fun DdxWorkingRows(
    working: List<DdxListEntry>,
    phase: Int,
    mnmSelected: Set<DdxListEntry>,
    edit: DdxListEditCallbacks
) {
    working.forEachIndexed { index, entry ->
        DdxWorkingRow(
            state = DdxRankRowState(
                index = index,
                entry = entry,
                isFirst = index == 0,
                isLast = index == working.lastIndex,
                mnmChecked = if (phase == 1) entry in mnmSelected else null
            ),
            onMoveUp = { edit.onMove(index, -1) },
            onMoveDown = { edit.onMove(index, +1) },
            onRemove = if (phase == 0) {
                { edit.onRemove(index, entry) }
            } else null,
            onMnmToggle = if (phase == 1) {
                { checked -> edit.onToggleMnm(entry, checked) }
            } else null
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** The danger-set direct-additions card of the commit phase,
 * verbatim. */
@Composable
internal fun DdxDangerCard(
    commit: DdxCommitState,
    dictionary: List<DdxDictionaryEntry>,
    workingKeys: Set<String>,
    edit: DdxListEditCallbacks
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "(ب) مجموعة «لا يُفوَّت» — إضافات مباشرة",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Text(
                "تشخيص مهدِّد ليس في قائمتك الاحتمالية؟ أضفه هنا إلى مجموعة الخطر مباشرة.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            commit.dangerExtras.forEachIndexed { extraIndex, extra ->
                DdxWorkingRow(
                    state = DdxRankRowState(
                        index = extraIndex,
                        entry = extra,
                        isFirst = true,
                        isLast = true,
                        mnmChecked = null
                    ),
                    onMoveUp = {},
                    onMoveDown = {},
                    onRemove = { edit.onRemove(extraIndex, extra) },
                    onMnmToggle = null
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            val extrasKeys = commit.dangerExtras.mapNotNull {
                it.keyEn?.let { en -> ddxMatchKey(en) }
            }.toSet()
            val mnmKeys = commit.mnmSelected.mapNotNull {
                it.keyEn?.let { en -> ddxMatchKey(en) }
            }.toSet()
            DdxDiagnosisPicker(
                dictionary = dictionary,
                excludedKeys = workingKeys + extrasKeys + mnmKeys,
                allowFreeText = false,
                fieldLabel = "إضافة إلى مجموعة الخطر",
                onPick = { entry -> edit.onPick(entry) }
            )
        }
    }
}

/** The reveal-next button of [DdxPlaySection], verbatim. */
@Composable
internal fun DdxRevealNextButton(
    play: DdxPlayState,
    allRevealed: Boolean,
    callbacks: DdxPlayCallbacks
) {
    if (!allRevealed && play.phase == 0) {
        val nextStage = play.stages.getOrNull(play.revealedCount)
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = { callbacks.onRevealNext() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(
                "فتح المرحلة التالية: ${nextStage?.titleAr ?: ""}",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

/** The advance-to-commit and commit-phase blocks of
 * [DdxPlaySection], verbatim. */
@Composable
internal fun DdxCommitPhaseSection(
    play: DdxPlayState,
    commit: DdxCommitState,
    dictionary: List<DdxDictionaryEntry>,
    edits: DdxPlayEdits,
    callbacks: DdxPlayCallbacks
) {
    val allRevealed = play.revealedCount >= play.stages.size
    val workingKeys = play.working.mapNotNull { it.keyEn?.let { en -> ddxMatchKey(en) } }.toSet()
    if (play.phase == 0 && play.stages.isNotEmpty() && allRevealed) {
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = callbacks.onAdvanceToCommit,
            enabled = play.working.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("الالتزام النهائي", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        if (play.working.isEmpty()) {
            Text(
                "أضف تشخيصًا واحدًا على الأقل إلى القائمة قبل الالتزام.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
    if (play.phase == 1) {
        DdxDangerCard(
            commit = commit,
            dictionary = dictionary,
            workingKeys = workingKeys,
            edit = edits.danger
        )
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = callbacks.onCommit,
            enabled = play.working.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("تأكيد الالتزام وعرض الكشف", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Text(
            "بعد التأكيد يُقفل كل شيء ولا يمكن تعديل القائمتين.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}
