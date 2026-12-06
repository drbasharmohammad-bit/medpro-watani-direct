package sy.medpro.watani.ui.ddx

// Diagnosis picker, split out of DdxCasePlayParts.kt (1.2.75
// compile fix): the picker + its suggestion row + the free-text
// action live here so the play-parts file stays under detekt's
// TooManyFunctions cap. Bodies verbatim from the pre-cure file.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.ui.theme.brandInk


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
