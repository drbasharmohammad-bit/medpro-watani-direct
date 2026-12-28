package sy.medpro.watani.ui.ddx

// Case-play pieces, split out of DdxCasePlay.kt (1.2.75): the
// session restore + the debounced save effect live here so the
// play file stays under detekt's TooManyFunctions cap. Same
// package, same behaviour - only the file changed.

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.debounce
import sy.medpro.watani.data.DdxStageDto

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.ui.theme.brandInk

/** The play session, restored from the saved play when there is
 * one (1.2.75 universal resume): an unfinished play restores its
 * phase, reveal count and lists; a shorter re-downloaded pack
 * clamps the reveal count to its own stages. A committed play
 * never restores (its first attempt is saved separately). */
@Composable
internal fun rememberDdxPlaySession(
    context: Context,
    caseId: String,
    stages: List<DdxStageDto>
): DdxPlaySessionState {
    return remember(caseId) {
        DdxPlaySessionState().apply {
            val saved = DdxPlayProgressStore.load(context, caseId)
            if (saved != null) {
                phase = saved.phase
                revealedCount = saved.revealedCount.coerceIn(0, stages.size)
                working = saved.working
                mnmSelected = saved.mnmSelected
                dangerExtras = saved.dangerExtras
                draftSnapshot = saved.draftSnapshot
            }
        }
    }
}

/** Every edit is saved (debounced); the commit (phase 2) clears
 * the saved play instead, so re-opening starts fresh. */
@Composable
internal fun DdxPlaySaveEffect(session: DdxPlaySessionState, context: Context, caseId: String) {
    LaunchedEffect(session) {
        snapshotFlow {
            DdxPlaySnapshot(
                phase = session.phase,
                revealedCount = session.revealedCount,
                working = session.working,
                mnmSelected = session.mnmSelected,
                dangerExtras = session.dangerExtras,
                draftSnapshot = session.draftSnapshot
            )
        }
            .debounce(DDX_PLAY_PROGRESS_DEBOUNCE_MS)
            .collect { snapshot ->
                // Phase 2 = reveal, phase 3 = post-commit
                // decisive-test step: both are committed plays
                // and clear the saved progress instead of saving.
                if (snapshot.phase >= 2) {
                    DdxPlayProgressStore.clear(context, caseId)
                } else {
                    DdxPlayProgressStore.save(
                        context, caseId,
                        DdxPlayProgress(
                            phase = snapshot.phase,
                            revealedCount = snapshot.revealedCount,
                            working = snapshot.working,
                            mnmSelected = snapshot.mnmSelected,
                            dangerExtras = snapshot.dangerExtras,
                            draftSnapshot = snapshot.draftSnapshot
                        )
                    )
                }
            }
    }
}

/**
 * Reveal cards of the DDx trainer
 * (Wave 5 cluster 5 batch 5.3: extracted from
 * DdxTrainerScreen.kt / DdxCasePlay.kt for their
 * Cyclomatic/LongMethod cures). Bodies verbatim; the
 * diagnosis picker lives in DdxDiagnosisPickerParts.kt.
 */

/** The final-diagnosis card of the reveal, verbatim. */
@Composable
internal fun DdxFinalDiagnosisCard(case: DdxCaseDto) {
    val fin = case.finalDiagnosis
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("التشخيص النهائي"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            Text(fin?.diagnosisAr ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (!fin?.diagnosisEn.isNullOrBlank()) {
                Text(fin.diagnosisEn, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("الدليل الحاسم:"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(fin?.decisiveEvidenceAr ?: "", fontSize = 14.sp)
        }
    }
}

/** The reference ranking of the reveal: one [DdxReferenceCard]
 * per reference diagnosis, in rank order, verbatim. */
@Composable
internal fun DdxReferenceRankingList(
    case: DdxCaseDto,
    score: DdxScoreBreakdown?,
    dangerRanks: Set<Int>
) {
    Text(sy.medpro.watani.data.tr("الترتيب المرجعي الكامل"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
    case.differentialReference.orEmpty()
        .sortedBy { it.rank ?: Int.MAX_VALUE }
        .forEach { ref ->
            val placement = score?.referencePlacements
                ?.firstOrNull { ddxMatchKey(it.diagnosisEn) == ddxMatchKey(ref.diagnosisEn) }
            val isDanger = ref.rank != null && ref.rank in dangerRanks
            DdxReferenceCard(ref = ref, placement = placement, isDanger = isDanger)
        }
}

/** One reference-diagnosis card of the reveal, verbatim. */
@Composable
internal fun DdxReferenceCard(
    ref: sy.medpro.watani.data.DdxReferenceDto,
    placement: DdxReferencePlacement?,
    isDanger: Boolean
) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sy.medpro.watani.data.tr("${ref.rank ?: "—"}."),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = brandInk()
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ref.diagnosisAr ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            if (!ref.diagnosisEn.isNullOrBlank()) {
                                Text(ref.diagnosisEn, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        }
                        if (isDanger) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = brandInk(), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(sy.medpro.watani.data.tr("لا يُفوَّت"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = brandInk())
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(sy.medpro.watani.data.tr(if (placement?.studentPosition != null) "موضعك لهذا التشخيص: ${placement.studentPosition}"
                        else "موضعك لهذا التشخيص: غائب عن قائمتك"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(sy.medpro.watani.data.tr("سبب الموضع:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                    Text(ref.placementReasonAr ?: "", fontSize = 13.sp)
                    if (!ref.supportingAr.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(sy.medpro.watani.data.tr("مؤيّد:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                        ref.supportingAr.forEach { item ->
                            Text(sy.medpro.watani.data.tr("• $item"), fontSize = 13.sp)
                        }
                    }
                    if (!ref.refutingAr.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(sy.medpro.watani.data.tr("مفنّد / مضعّف:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                        ref.refutingAr.forEach { item ->
                            Text(sy.medpro.watani.data.tr("• $item"), fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(sy.medpro.watani.data.tr("الفحص الحاسم:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                    Text(ref.decisiveTestAr ?: "", fontSize = 13.sp)
                }
            }
}

/** The must-not-miss status card of the reveal, verbatim. */
@Composable
internal fun DdxDangerStatusCard(score: DdxScoreBreakdown?) {
    if (score != null && score.mustNotMissStatus.isNotEmpty()) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(sy.medpro.watani.data.tr("مجموعة «لا يُفوَّت» المرجعية"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(8.dp))
                score.mustNotMissStatus.forEach { status ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (status.markedByStudent) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (status.markedByStudent) brandInk() else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(sy.medpro.watani.data.tr("${status.diagnosisAr ?: status.diagnosisEn ?: ""} — " +
                        "${if (status.markedByStudent) "مُعلَّم في مجموعتك" else "غير مُعلَّم في مجموعتك"}"),
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                // Audit 2026-12-13: name the false danger flags.
                // They dilute component B's precision, and the
                // student previously saw the reduced points with
                // no named cause.
                if (score.falseDangerLabels.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(sy.medpro.watani.data.tr("علّمتَ أيضًا: ${score.falseDangerLabels.joinToString("، ")} — " +
                            "ليست من مجموعة «لا يُفوَّت» المرجعية، فخفّضت دقة مكوّن الخطر. " +
                            "الخطر يُعلَّم لما يقتل إن فُوّت، لا لكل ما هو محتمل."),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/** The red-flags card of the reveal, verbatim. */
@Composable
internal fun DdxRedFlagsCard(case: DdxCaseDto) {
    if (!case.redFlagsAr.isNullOrEmpty()) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(sy.medpro.watani.data.tr("الأعلام الحمراء"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(6.dp))
                case.redFlagsAr.forEach { flag ->
                    Text(sy.medpro.watani.data.tr("• $flag"), fontSize = 13.sp)
                }
            }
        }
    }
}

/** The teaching-summary card of the reveal, verbatim. */
@Composable
internal fun DdxTeachingSummaryCard(case: DdxCaseDto) {
    if (!case.teachingSummaryAr.isNullOrBlank()) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(sy.medpro.watani.data.tr("الخلاصة التعليمية"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(6.dp))
                Text(case.teachingSummaryAr, fontSize = 14.sp)
            }
        }
    }
}

/** The score card of the reveal (last in the sequence),
 * verbatim. */
@Composable
internal fun DdxScoreCard(score: DdxScoreBreakdown?, practiceRun: Boolean) {
    // Scoring comes last in the reveal sequence (design section
    // 2, step 4): final diagnosis, reference ranking, danger
    // set, red flags, teaching summary, then the score.
    if (score != null) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                DdxScoreHeadTexts(score, practiceRun)
                DdxScoreDetailTexts(score)
                DdxScorePenaltyTexts(score)
            }
        }
    }
}
