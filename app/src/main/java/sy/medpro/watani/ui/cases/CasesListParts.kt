package sy.medpro.watani.ui.cases

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import androidx.compose.material.icons.filled.Lock
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


@Composable
internal fun CaseListCard(caseItem: ClinicalCaseDto, locked: Boolean, onClick: () -> Unit) {
Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    border = BorderStroke(1.dp, lineColor()),
    modifier = Modifier
        .fillMaxWidth()
        .clickable { onClick() }
) {
    Column(modifier = Modifier.padding(16.dp)) {
        CaseListCardHeaderRow(caseItem)
        Spacer(modifier = Modifier.height(8.dp))
        CaseListCardTitleRow(caseItem, locked)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = caseItem.listPreviewText(),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
}

/** The list card's header row: specialty chip + XP chip
 * (extracted verbatim from CaseListCard). */
@Composable
private fun CaseListCardHeaderRow(caseItem: ClinicalCaseDto) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = brandInk().copy(alpha = 0.1f),
            shape = MaterialTheme.shapes.small
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (subjectIconRes(caseItem.specialty) != null) {
                    SubjectIcon(caseItem.specialty, Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = caseItem.specialty ?: "طب عام وباطنة",
                    color = brandInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
        Surface(
            color = goldInk().copy(alpha = 0.2f),
            shape = MaterialTheme.shapes.small
        ) {
            Text(text = sy.medpro.watani.data.tr("+${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP"),
                color = goldInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 17.sp,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

/** The list card's title row: title + lock icon when locked
 * (extracted verbatim from CaseListCard). */
@Composable
private fun CaseListCardTitleRow(caseItem: ClinicalCaseDto, locked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = caseItem.title ?: "حالة سريرية إسعافية",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 25.sp,
            color = brandInk(),
            modifier = Modifier.weight(1f).padding(top = 2.dp)
        )
        if (locked) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = sy.medpro.watani.data.tr("حالة للمفعّلين"),
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun EarlyDiagnosisDialog(state: CasePlayerState) {
    val de = state.de
    AlertDialog(
        onDismissRequest = { state.pendingDiagnosis = null },
        title = { Text(localized(de, "تشخيص مبكر", "Frühe Diagnose")) },
        text = {
            Text(localized(
                    de,
                    "لم تسأل بعدُ سؤالًا واحدًا على الأقل في 3 مجالات مختلفة من القصة. التشخيص الآن ممكن، لكنه " +
                        "سيُسجَّل في تقريرك كتشخيص مبكر، وما لم تسأل عنه سيبقى غائبًا عن درجتك.",
                    "Sie haben noch nicht in mindestens 3 verschiedenen Anamnese-Bereichen je eine Frage " +
                        "gestellt. Eine Diagnose ist jetzt möglich, wird aber in Ihrem Bericht als frühe " +
                        "Diagnose vermerkt, und nicht Erfragtes fehlt in Ihrer Bewertung."
                ))
        },
        confirmButton = {
            TextButton(onClick = {
                state.earlyDiagnosis = true
                state.selectedDiagnosis = state.pendingDiagnosis
                state.showExplanation = true
                state.pendingDiagnosis = null
            }) { Text(localized(de, "التشخيص الآن", "Jetzt diagnostizieren")) }
        },
        dismissButton = {
            TextButton(onClick = { state.pendingDiagnosis = null }) { Text(localized(de, "متابعة أخذ القصة", "Anamnese fortsetzen")) }
        }
    )
}

@Composable
internal fun CasesSearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(sy.medpro.watani.data.tr("بحث في الحالات السريرية حسب الاختصاص أو القصة...")) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium
    )
}

@Composable
internal fun CasesListColumn(
    filteredCases: List<IndexedValue<ClinicalCaseDto>>,
    familyRanks: List<Int>,
    activated: Boolean,
    onCardClick: (ClinicalCaseDto, Int) -> Unit
) {
    // Tablet 1.2.75: two case cards per row at ≥600 dp.
    if (isMediumWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            val rows = filteredCases.chunked(2)
            items(
                rows,
                key = {
                    val first = it.first()
                    "${first.value.id ?: first.value.title ?: "case"}-${first.index}"
                }
            ) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { indexed ->
                        Box(modifier = Modifier.weight(1f)) {
                            val caseItem = indexed.value
                            val rankInFamily = familyRanks.getOrElse(indexed.index) { Int.MAX_VALUE }
                            val locked = CaseAccessRules.isLockedRank(rankInFamily, activated)
                            CaseListCard(
                                caseItem = caseItem,
                                locked = locked,
                                onClick = { onCardClick(caseItem, rankInFamily) }
                            )
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(
            filteredCases,
            key = { "${it.value.id ?: it.value.title ?: "case"}-${it.index}" }
        ) { indexed ->
            val caseItem = indexed.value
            val rankInFamily = familyRanks.getOrElse(indexed.index) { Int.MAX_VALUE }
            val locked = CaseAccessRules.isLockedRank(rankInFamily, activated)
            CaseListCard(
                caseItem = caseItem,
                locked = locked,
                onClick = { onCardClick(caseItem, rankInFamily) }
            )
        }
    }
}

@Composable
internal fun CasesActivationGate(show: Boolean, onDismiss: () -> Unit, onActivated: () -> Unit) {
    if (show) {
        sy.medpro.watani.ui.activation.ActivationPromptDialog(
            onDismiss = onDismiss,
            onActivated = onActivated
        )
    }
}
