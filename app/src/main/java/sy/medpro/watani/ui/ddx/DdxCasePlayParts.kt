package sy.medpro.watani.ui.ddx

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry

/**
 * Reveal cards and the diagnosis picker of the DDx trainer
 * (Wave 5 cluster 5 batch 5.3: extracted from
 * DdxTrainerScreen.kt / DdxCasePlay.kt for their
 * Cyclomatic/LongMethod cures). Bodies verbatim.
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
            Text("التشخيص النهائي", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            Text(fin?.diagnosisAr ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (!fin?.diagnosisEn.isNullOrBlank()) {
                Text(fin.diagnosisEn, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("الدليل الحاسم:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
    Text("الترتيب المرجعي الكامل", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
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
                        Text(
                            "${ref.rank ?: "—"}.",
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
                            Text("لا يُفوَّت", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = brandInk())
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (placement?.studentPosition != null) "موضعك لهذا التشخيص: ${placement.studentPosition}"
                        else "موضعك لهذا التشخيص: غائب عن قائمتك",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("سبب الموضع:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                    Text(ref.placementReasonAr ?: "", fontSize = 13.sp)
                    if (!ref.supportingAr.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("مؤيّد:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                        ref.supportingAr.forEach { item ->
                            Text("• $item", fontSize = 13.sp)
                        }
                    }
                    if (!ref.refutingAr.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("مفنّد / مضعّف:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                        ref.refutingAr.forEach { item ->
                            Text("• $item", fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("الفحص الحاسم:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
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
                Text("مجموعة «لا يُفوَّت» المرجعية", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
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
                        Text(
                            "${status.diagnosisAr ?: status.diagnosisEn ?: ""} — " +
                        "${if (status.markedByStudent) "مُعلَّم في مجموعتك" else "غير مُعلَّم في مجموعتك"}",
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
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
                Text("الأعلام الحمراء", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(6.dp))
                case.redFlagsAr.forEach { flag ->
                    Text("• $flag", fontSize = 13.sp)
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
                Text("الخلاصة التعليمية", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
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
                Text("نتيجة التنقيط", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                if (practiceRun) {
                    Text("محاولة تدريبية — لم تُستبدل نتيجة المحاولة الأولى.", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "الدرجة الكلية: ${score.total}/100",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp, lineHeight = 30.sp,
                    color = brandInk()
                )
                Text(
                    score.bandText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                if (score.hasMissWarning) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        DDX_MISS_WARNING,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "موضع التشخيص الأرجح (أ1): ${score.a1Points}/30",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    if (score.topStudentPosition != null) {
                        "وضعتَ التشخيص الأرجح «${score.topDiagnosisAr ?: score.topDiagnosisEn ?: ""}» في الموضع ${score.topStudentPosition} من قائمتك."
                    } else {
                        "التشخيص الأرجح «${score.topDiagnosisAr ?: score.topDiagnosisEn ?: ""}» كان غائبًا عن قائمتك."
                    },
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "قرب باقي الترتيب (أ2): ${ddxFormatPoints(score.a2Points)}/20",
                    fontSize = 14.sp
                )
                Text(
                    "بُعد الخطر «لا يُفوَّت» (ب): ${ddxFormatPoints(score.riskPoints)}/30",
                    fontSize = 14.sp
                )
                Text(
                    "الاتساع (ج): ${ddxFormatPoints(score.breadthPoints)}/20" +
                        if (score.disciplineFactor < 1.0) {
                            " (خُفّض بعامل انضباط لتجاوز حدّ الإفراط)"
                        } else {
                            ""
                        },
                    fontSize = 14.sp
                )
                if (score.penaltyPoints > 0) {
                    Text(
                        "عقوبة إغفال خطر قاتل بالكامل: −${score.penaltyPoints}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (score.extraStudentCount > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "عناصر إضافية في قائمتك خارج الترتيب المرجعي: ${score.extraStudentCount}" +
                            if (score.extraStudentCount <= OVER_INCLUSION_FREE_LIMIT) {
                                " (ضمن حدّ الإفراط: بلا نقاط وبلا عقوبة)."
                            } else {
                                " (تجاوزت حدّ الإفراط (3) فخُفّض مكوّن الاتساع بعامل الانضباط)."
                            },
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/** The dictionary picker (batch 5.3: moved from
 * DdxTrainerScreen.kt and slimmed — the suggestion row and the
 * free-text action are children below). Free typing with
 * autocomplete suggestions from the bank dictionary; picking a
 * suggestion fixes the diagnosis identity (diagnosis_en). With
 * allowFreeText, unpicked text is accepted as a free entry,
 * displayed as typed and scored 0 points / 0 penalty. */
@Composable
internal fun DdxDiagnosisPicker(
    dictionary: List<DdxDictionaryEntry>,
    excludedKeys: Set<String>,
    allowFreeText: Boolean,
    fieldLabel: String,
    onPick: (DdxListEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val suggestions = remember(query, dictionary, excludedKeys) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            dictionary.filter { entry ->
                ddxMatchKey(entry.diagnosisEn) !in excludedKeys &&
                    (entry.diagnosisAr.contains(q, ignoreCase = true) ||
                        entry.diagnosisEn.contains(q, ignoreCase = true))
            }.take(SUGGESTION_LIMIT)
        }
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(fieldLabel) },
            placeholder = { Text("اكتب اسم تشخيص…") },
            singleLine = true
        )
        suggestions.forEach { entry ->
            DdxSuggestionRow(
                entry = entry,
                onSelect = { picked ->
                    onPick(
                        DdxListEntry(
                            keyEn = picked.diagnosisEn,
                            labelAr = picked.diagnosisAr,
                            labelEn = picked.diagnosisEn,
                            isFreeText = false
                        )
                    )
                    query = ""
                }
            )
        }
        if (isFreeTextDiagnosis(query, dictionary, allowFreeText)) {
            DdxFreeTextAction(
                query = query,
                onAdd = { text ->
                    onPick(
                        DdxListEntry(
                            keyEn = null,
                            labelAr = text,
                            labelEn = null,
                            isFreeText = true
                        )
                    )
                    query = ""
                }
            )
        }
    }
}

/** One suggestion row of [DdxDiagnosisPicker], verbatim. */
@Composable
internal fun DdxSuggestionRow(
    entry: DdxDictionaryEntry,
    onSelect: (DdxDictionaryEntry) -> Unit
) {
    Row(
    modifier = Modifier.fillMaxWidth()
        .clickable { onSelect(entry) }
        .padding(vertical = 8.dp, horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(Icons.Default.Add, contentDescription = null, tint = brandInk())
    Spacer(modifier = Modifier.width(8.dp))
    Column {
        Text(entry.diagnosisAr, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            entry.diagnosisEn,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}
}

/** The free-text action of [DdxDiagnosisPicker], verbatim. */
@Composable
internal fun DdxFreeTextAction(query: String, onAdd: (String) -> Unit) {
    TextButton(onClick = {
        val text = query.trim()
        if (text.isNotEmpty()) {
            onAdd(text)
        }
    }) {
        Text("إضافة «${query.trim()}» كنص حر (بلا مطابقة مرجعية)")
    }
}
