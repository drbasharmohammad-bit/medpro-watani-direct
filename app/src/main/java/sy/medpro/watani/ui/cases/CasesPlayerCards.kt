package sy.medpro.watani.ui.cases

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


@Composable
internal fun CaseHeaderCard(state: CasePlayerState, hidePresentationText: Boolean = false) {
    with(state) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
                    CaseHeaderMetaRow(state)
            // Owner order 2026-12-13: German cases show the case
            // text ONCE — in the narration transcript above — not
            // again here as presentation. When narration text is
            // unavailable this card still carries the story.
            if (!hidePresentationText) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = sy.medpro.watani.data.tr(if (isV2) localized(de, "المقدّمة السريرية (Opening):", "Einführung (Opening):")
                        else localized(
                            de,
                            "القصة السريرية والعرض البدئي (Presentation):",
                            "Krankengeschichte und Präsentation (Presentation):"
                        )),
                fontWeight = FontWeight.Bold,
                color = GoldAccent,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr(if (isV2) {
                    caseItem.openingVignette ?:
                        caseItem.presentation ?:
                        caseItem.legacyPresentation ?:
                        localized(de, "لا توجد قصة متاحة", "Keine Geschichte verfügbar")
                } else {
                    caseItem.presentation ?: localized(de, "لا توجد قصة متاحة", "Keine Geschichte verfügbar")
                }),
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 23.sp
            )
            }
        }
    }
}
}

@Composable
internal fun CaseHeaderMetaRow(state: CasePlayerState) {
    with(state) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            caseItem.specialty ?: localized(de, "حالة سريرية", "Klinischer Fall"),
            color = GoldAccent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                localized(
                    de,
                    "مكافأة الإنجاز: +${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP",
                    "Abschlussbelohnung: +${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP"
                ),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = { toggleFav() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = localized(de, "إضافة للمفضلة", "Zu Favoriten hinzufügen"),
                    tint = if (isFav) Color.Red else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
    }
}

@Composable
internal fun CaseHistoryQuestionCard(
    state: CasePlayerState,
    question: sy.medpro.watani.data.HistoryQuestionDto,
    qid: String,
    isAsked: Boolean
) {
    with(state) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = qid.isNotEmpty() && !(isV2 && showExplanation)) { askedQuestions = askedQuestions + qid },
        shape = MaterialTheme.shapes.small
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = question.text ?: localized(de, "سؤال", "Frage"),
                fontSize = 14.sp,
                color = brandInk(),
                fontWeight = FontWeight.Bold
            )
            if (isAsked) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = brandInk().copy(alpha = 0.08f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = localized(de, "جواب المريض: ", "Antwort des Patienten: ") + (
                            question.answer ?: localized(
                                de,
                                "لا توجد معلومات إضافية",
                                "Keine weiteren Angaben"
                            )
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    localized(de, "اضغط لطرح السؤال على المريض...", "Tippen, um die Frage zu stellen..."),
                    fontSize = 11.sp, color = goldInk()
                )
            }
        }
    }
}
}

@Composable
internal fun CaseLegacyHistoryCard(state: CasePlayerState, idx: Int) {
    with(state) {
        val item = caseItem.history.orEmpty()[idx]
        val isRevealed = revealedHistory.contains(idx)
Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
        .fillMaxWidth()
        .clickable { revealedHistory = revealedHistory + idx },
    shape = MaterialTheme.shapes.small
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Text(
            text = item.text ?: localized(de, "سؤال القصة ${idx + 1}", "Anamnesefrage ${idx + 1}"),
            fontSize = 14.sp,
            color = brandInk(),
            fontWeight = FontWeight.Bold
        )
        if (isRevealed) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = brandInk().copy(alpha = 0.08f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = localized(de, "النتيجة / الإجابة: ", "Ergebnis / Antwort: ") + (
                        item.answer ?: localized(
                            de,
                            "لا توجد معلومات إضافية",
                            "Keine weiteren Angaben"
                        )
                    ),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(2.dp))
            Text(localized(de, "اضغط لكشف الجواب...", "Tippen, um die Antwort zu zeigen..."), fontSize = 11.sp, color = goldInk())
        }
    }
}
    }
}

@Composable
internal fun CaseExaminationCard(state: CasePlayerState, idx: Int) {
    with(state) {
        val item = caseItem.examinations.orEmpty()[idx]
        val isRevealed = revealedExams.contains(idx)
Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = !(isV2 && showExplanation)) { revealedExams = revealedExams + idx },
    shape = MaterialTheme.shapes.small
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Text(
            text = item.text ?: localized(de, "الفحص ${idx + 1}", "Untersuchung ${idx + 1}"),
            fontSize = 14.sp,
            color = brandInk(),
            fontWeight = FontWeight.Bold
        )
        if (isRevealed) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = successInk().copy(alpha = 0.1f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = localized(de, "الموجودات السريرية: ", "Klinische Befunde: ") + (
                        item.finding ?: item.text ?: localized(
                            de,
                            "طبيعي / لا يوجد شذوذ",
                            "Unauffällig / keine Abweichung"
                        )
                    ),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = successInk(),
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                localized(de, "اضغط لإجراء الفحص وكشف الموجودات...", "Tippen, um zu untersuchen und die Befunde zu zeigen..."),
                fontSize = 11.sp, color = goldInk()
            )
        }
    }
}
    }
}

@Composable
internal fun CaseTestCard(state: CasePlayerState, idx: Int) {
    with(state) {
        val item = caseItem.tests.orEmpty()[idx]
        val isRevealed = revealedTests.contains(idx)
Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = !(isV2 && showExplanation)) { revealedTests = revealedTests + idx },
    shape = MaterialTheme.shapes.small
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Text(
            text = item.text ?: localized(de, "التحليل ${idx + 1}", "Test ${idx + 1}"),
            fontSize = 14.sp,
            color = brandInk(),
            fontWeight = FontWeight.Bold
        )
        if (isRevealed) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = brandInk().copy(alpha = 0.08f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = localized(de, "نتيجة التحليل / الصورة: ", "Test-/Bildergebnis: ") + (
                        item.result ?: localized(de, "متوفر", "Verfügbar")
                    ),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                localized(de, "اضغط لطلب الاستقصاء وقراءة النتيجة...", "Tippen, um den Test anzufordern und das Ergebnis zu lesen..."),
                fontSize = 11.sp, color = goldInk()
            )
        }
    }
}
    }
}

@Composable
internal fun CaseDiagnosisOption(state: CasePlayerState, option: String) {
    with(state) {
        val isSelected = selectedDiagnosis == option
        val correctDiag = caseItem.correctDiagnosis?.toString() ?: ""
        val isCorrect = option.trim().equals(correctDiag.trim(), ignoreCase = true)
        val borderColor = diagnosisBorderColor(showExplanation, isCorrect, isSelected)
        val bg = diagnosisBgColor(showExplanation, isCorrect, isSelected)
Surface(
    shape = MaterialTheme.shapes.small,
    color = bg,
    border = BorderStroke(1.5.dp, borderColor),
    modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
        .clip(MaterialTheme.shapes.small)
        .clickable(enabled = !showExplanation) {
            chooseDiagnosis(option)
        }
) {
    Row(
        modifier = Modifier.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = brandInk())
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = option,
            modifier = Modifier.weight(1f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (showExplanation && isCorrect) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successInk())
        } else if (showExplanation && isSelected && !isCorrect) {
            Icon(Icons.Default.Error, contentDescription = null, tint = errorInk())
        }
    }
}
    }
}

/** Diagnosis-option border color (extracted verbatim from
 * CaseDiagnosisOption — same branches, same colors). */
@Composable
private fun diagnosisBorderColor(showExplanation: Boolean, isCorrect: Boolean, isSelected: Boolean): Color = when {
    showExplanation && isCorrect -> successInk()
    showExplanation && isSelected && !isCorrect -> errorInk()
    isSelected -> brandInk()
    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
}

/** Diagnosis-option background color (extracted verbatim from
 * CaseDiagnosisOption — same branches, same colors). */
@Composable
private fun diagnosisBgColor(showExplanation: Boolean, isCorrect: Boolean, isSelected: Boolean): Color = when {
    showExplanation && isCorrect -> successInk().copy(alpha = 0.1f)
    showExplanation && isSelected && !isCorrect -> errorInk().copy(alpha = 0.1f)
    else -> MaterialTheme.colorScheme.surface
}
