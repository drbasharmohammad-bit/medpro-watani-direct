@file:Suppress("LongParameterList", "MagicNumber")

package sy.medpro.watani.ui.ddx

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.data.DdxStageDto

/** Wiring bundles and builders of [DdxCasePlay] (detekt cure,
 * batch 5.3 follow-up): the edit callbacks, the commit action and
 * the phase dispatch are built here so the host keeps only the
 * play state. Bodies verbatim from the host. */

/** The mutable play session (holder pattern of [DdxPackState]):
 * the seven remembered states of [DdxCasePlay] live here so the
 * host itself stays a flat wiring host. The host remembers one
 * holder per case id, exactly like the seven `remember(caseId)`
 * states it replaces. */
internal class DdxPlaySessionState {
    var phase by mutableIntStateOf(0)
    var revealedCount by mutableIntStateOf(0)
    var working by mutableStateOf<List<DdxListEntry>>(emptyList())
    var mnmSelected by mutableStateOf<Set<DdxListEntry>>(emptySet())
    var dangerExtras by mutableStateOf<List<DdxListEntry>>(emptyList())
    var breakdown by mutableStateOf<DdxScoreBreakdown?>(null)
    var practiceRun by mutableStateOf(false)
    // Audit 2026-12-13: the pre-stage draft snapshot (captured
    // when the first stage opens) and the post-commit
    // decisive-test pick, both shown in the reveal.
    var draftSnapshot by mutableStateOf<List<DdxListEntry>>(emptyList())
    var decisivePick by mutableStateOf<String?>(null)
}

/** The three editable lists of the play, as one value bundle. */
internal data class DdxPlayEditState(
    val working: List<DdxListEntry>,
    val mnmSelected: Set<DdxListEntry>,
    val dangerExtras: List<DdxListEntry>
)

/** The three list setters of the play. */
internal data class DdxPlayEditSetters(
    val onWorkingChange: (List<DdxListEntry>) -> Unit,
    val onMnmChange: (Set<DdxListEntry>) -> Unit,
    val onDangerChange: (List<DdxListEntry>) -> Unit,
    val onRevealNext: () -> Unit,
    val onAdvanceToCommit: () -> Unit
)

/** The built play/commit states and edit + play callbacks. */
internal data class DdxPlayWiring(
    val playState: DdxPlayState,
    val commitState: DdxCommitState,
    val edits: DdxPlayEdits,
    val callbacks: DdxPlayCallbacks
)

/** The value inputs of [ddxPlayWiring]: the session, the sorted
 * stages, the case and the first-attempt flag. */
internal data class DdxPlayWiringInput(
    val session: DdxPlaySessionState,
    val stages: List<DdxStageDto>,
    val case: DdxCaseDto,
    val hasFirstAttempt: Boolean
)

/** The column inputs of the play: case, phase, first-attempt
 * flag and the reveal state. */
internal data class DdxPlayColumnState(
    val case: DdxCaseDto,
    val phase: Int,
    val hasFirstAttempt: Boolean,
    val reveal: DdxRevealState,
    // Audit 2026-12-13: post-commit decisive-test step inputs.
    val decisiveOptions: List<String> = emptyList(),
    val onDecisivePick: (String?) -> Unit = {}
)

/** The value inputs of the commit action. */
internal data class DdxCommitInput(
    val case: DdxCaseDto,
    val working: List<DdxListEntry>,
    val mnmSelected: Set<DdxListEntry>,
    val dangerExtras: List<DdxListEntry>,
    val hasFirstAttempt: Boolean
)

/** The effect sink of the commit action: where the record is
 * saved and where the outcome lands. */
internal data class DdxCommitSink(
    val context: Context,
    val caseId: String,
    val onFirstAttemptSaved: () -> Unit,
    val onOutcome: (DdxScoreBreakdown, Boolean) -> Unit
)

/** The argument bundle of [DdxPlaySection], reused by the phase
 * dispatch below. */
internal data class DdxPlaySectionArgs(
    val play: DdxPlayState,
    val dictionary: List<DdxDictionaryEntry>,
    val edits: DdxPlayEdits,
    val commit: DdxCommitState,
    val callbacks: DdxPlayCallbacks
)

/** One reorder step of the working list, verbatim from the
 * host's local `move`: out-of-range steps change nothing. */
internal fun ddxMovedList(
    list: List<DdxListEntry>,
    index: Int,
    delta: Int
): List<DdxListEntry> {
    val target = index + delta
    if (index !in list.indices || target !in list.indices) return list
    val mutable = list.toMutableList()
    val item = mutable.removeAt(index)
    mutable.add(target, item)
    return mutable
}

/** The working/danger edit callbacks of the play, verbatim. */
internal fun ddxPlayEdits(
    state: DdxPlayEditState,
    setters: DdxPlayEditSetters
): DdxPlayEdits {
    val working = state.working
    val mnmSelected = state.mnmSelected
    val dangerExtras = state.dangerExtras
    return DdxPlayEdits(
        working = DdxListEditCallbacks(
            onMove = { index, delta ->
                setters.onWorkingChange(ddxMovedList(working, index, delta))
            },
            onRemove = { index, entry ->
                setters.onWorkingChange(working.filterIndexed { i, _ -> i != index })
                setters.onMnmChange(mnmSelected - entry)
            },
            onToggleMnm = { entry, checked ->
                setters.onMnmChange(if (checked) mnmSelected + entry else mnmSelected - entry)
            },
            // ddxTypingPicksInstantly: a double-tap on a suggestion
            // (or re-typing a free-text entry) must not add the
            // same diagnosis twice.
            onPick = { entry ->
                // Audit 2026-12-13: cap the probability list.
                // The discipline factor floors at 0.5, so an
                // unbounded list appended after a good ranking
                // cost at most 10 points (a 30-extra shotgun
                // still scored 90) — the cap restores list
                // discipline without touching the approved
                // scoring formula.
                if (working.size < DDX_MAX_WORKING_LIST &&
                    !ddxIsDuplicateEntry(entry, working)
                ) {
                    setters.onWorkingChange(working + entry)
                }
            }
        ),
        danger = DdxListEditCallbacks(
            onMove = { _, _ -> },
            onRemove = { _, extra -> setters.onDangerChange(dangerExtras - extra) },
            onToggleMnm = { _, _ -> },
            onPick = { entry ->
                if (!ddxIsDuplicateEntry(entry, dangerExtras)) {
                    setters.onDangerChange(dangerExtras + entry)
                }
            }
        )
    )
}

/** The commit action of the play, verbatim: scoring, the
 * first-attempt record (skipped on practice runs) and the
 * outcome hand-off. */
internal fun ddxOnCommit(
    input: DdxCommitInput,
    sink: DdxCommitSink
): () -> Unit = {
    // The ranking mirrors the student's list slot for
    // slot: a null entry is a free-text item, which
    // still occupies its position for A1 (design 4.2).
    val rankingEn: List<String?> = input.working.map { it.keyEn }
    // The danger commitment mirrors the student's
    // flags entry for entry: a null entry is a
    // free-text flag, which still counts toward
    // |D| in scoring (design section 14.2).
    val mnmEn: List<String?> = input.mnmSelected.map { it.keyEn } +
        input.dangerExtras.map { it.keyEn }
    val flagged = input.mnmSelected.toList() + input.dangerExtras
    val result = scoreDdxCommit(input.case, rankingEn, mnmEn).copy(
        extraLabels = ddxExtraLabels(input.case, input.working),
        falseDangerLabels = ddxFalseDangerLabels(input.case, flagged)
    )
    val wasPractice = input.hasFirstAttempt
    if (!wasPractice) {
        saveDdxFirstAttempt(
            sink.context,
            DdxAttemptRecord(
                caseId = sink.caseId,
                rankingLabels = input.working.map { it.labelAr },
                rankingEn = rankingEn.map { it ?: "" },
                mnmLabels = (input.mnmSelected.map { it.labelAr } +
                    input.dangerExtras.map { it.labelAr }).distinct(),
                mnmEn = mnmEn.map { it ?: "" },
                a1Points = result.a1Points,
                total = result.total,
                timestamp = System.currentTimeMillis()
            )
        )
        sink.onFirstAttemptSaved()
    }
    sink.onOutcome(result, wasPractice)
}

/** Builds the play's states, edits and callbacks from the
 * session and the commit sink, verbatim: the setters write back
 * into the session, the commit outcome lands in it too. */
internal fun ddxPlayWiring(
    input: DdxPlayWiringInput,
    sink: DdxCommitSink
): DdxPlayWiring {
    val session = input.session
    val editState = DdxPlayEditState(
        working = session.working,
        mnmSelected = session.mnmSelected,
        dangerExtras = session.dangerExtras
    )
    val setters = DdxPlayEditSetters(
        onWorkingChange = { session.working = it },
        onMnmChange = { session.mnmSelected = it },
        onDangerChange = { session.dangerExtras = it },
        onRevealNext = {
            // Audit 2026-12-13: freeze the pre-stage draft the
            // moment the first stage opens, so the reveal can
            // compare first impression against final ranking
            // (anchoring feedback). An empty draft stays empty.
            if (session.revealedCount == 0 && session.draftSnapshot.isEmpty()) {
                session.draftSnapshot = session.working
            }
            session.revealedCount += 1
        },
        onAdvanceToCommit = { session.phase = 1 }
    )
    val commitInput = DdxCommitInput(
        case = input.case,
        working = session.working,
        mnmSelected = session.mnmSelected,
        dangerExtras = session.dangerExtras,
        hasFirstAttempt = input.hasFirstAttempt
    )
    return DdxPlayWiring(
        playState = DdxPlayState(
            stages = input.stages,
            revealedCount = session.revealedCount,
            phase = session.phase,
            working = session.working
        ),
        commitState = DdxCommitState(
            dangerExtras = session.dangerExtras,
            mnmSelected = session.mnmSelected
        ),
        edits = ddxPlayEdits(editState, setters),
        callbacks = DdxPlayCallbacks(
            onRevealNext = setters.onRevealNext,
            onAdvanceToCommit = setters.onAdvanceToCommit,
            onCommit = ddxOnCommit(commitInput, sink)
        )
    )
}

/** The phase dispatch of the play column, verbatim: the reveal
 * section at phase 2, the play section otherwise. */
@Composable
internal fun DdxPlayPhaseContent(
    phase: Int,
    reveal: DdxRevealState,
    args: DdxPlaySectionArgs,
    onReplay: () -> Unit,
    onExitToList: () -> Unit,
    decisiveOptions: List<String> = emptyList(),
    onDecisivePick: (String?) -> Unit = {}
) {
    if (phase == 3) {
        // Post-commit decisive-test step (audit 2026-12-13):
        // the ranking is locked; picking (or skipping) opens
        // the reveal.
        DdxDecisiveTestStep(
            options = decisiveOptions,
            onPick = onDecisivePick
        )
    } else if (phase == 2) {
        DdxRevealSection(
            state = reveal,
            onReplay = onReplay,
            onExitToList = onExitToList
        )
    } else {
        DdxPlaySection(
            play = args.play,
            dictionary = args.dictionary,
            edits = args.edits,
            commit = args.commit,
            callbacks = args.callbacks
        )
    }
}

/** The play column itself, verbatim: presentation card, the
 * phase dispatch and the bottom spacer. */
@Composable
internal fun DdxCasePlayColumn(
    state: DdxPlayColumnState,
    args: DdxPlaySectionArgs,
    onReplay: () -> Unit,
    onExitToList: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Presentation card: the only data visible before any stage.
        DdxPresentationCard(case = state.case, hasFirstAttempt = state.hasFirstAttempt, phase = state.phase)

        DdxPlayPhaseContent(
            phase = state.phase,
            reveal = state.reveal,
            args = args,
            onReplay = onReplay,
            onExitToList = onExitToList,
            decisiveOptions = state.decisiveOptions,
            onDecisivePick = state.onDecisivePick
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}
