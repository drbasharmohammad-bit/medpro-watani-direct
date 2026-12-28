package sy.medpro.watani.ui.ddx

// Diagnosis picker (ddxTypingPicksInstantly, owner defect
// 2026-12-13): typing must work immediately and every option
// must be tappable in one press. The mechanism, readable from
// the screen with no explanation:
//   1. An empty field shows one hint line saying what to do.
//   2. The first letters typed surface suggestion CARDS (border,
//      full width, 56dp+ tall) — one tap adds that diagnosis.
//   3. The keyboard's Done key adds the top suggestion (or the
//      typed free text when nothing matches and it is allowed).
//   4. No match is never silent: a line says so and, where free
//      text is allowed, a full-width button adds the typed words
//      with their scoring consequence stated under it.
//   5. Every addition confirms itself in place («أُضيف: …») so
//      the student sees it worked even with the keyboard open
//      covering the list above.
// Search itself (spelling variants, word order) lives in
// DdxDiagnosisSearch.kt. Picking a suggestion fixes the
// diagnosis identity (diagnosis_en) for scoring.

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.ui.theme.brandInk

/** The dictionary picker: type, then tap one suggestion card to
 * add it. With [allowFreeText], unmatched typed words can be
 * added as a free entry (displayed as typed, scored 0 points /
 * 0 penalty); without it, a no-match line explains and nothing
 * is added silently. */
@Composable
internal fun DdxDiagnosisPicker(
    dictionary: List<DdxDictionaryEntry>,
    excludedKeys: Set<String>,
    allowFreeText: Boolean,
    fieldLabel: String,
    onPick: (DdxListEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var lastAdded by remember { mutableStateOf<String?>(null) }
    val suggestions = remember(query, dictionary, excludedKeys) {
        ddxDiagnosisSuggestions(query, dictionary, excludedKeys)
    }
    val freeTextAllowed = isFreeTextDiagnosis(query, dictionary, allowFreeText)

    fun pick(entry: DdxListEntry) {
        onPick(entry)
        lastAdded = entry.labelAr
        query = ""
    }
    fun pickSuggestion(picked: DdxDictionaryEntry) = pick(
        DdxListEntry(
            keyEn = picked.diagnosisEn,
            labelAr = picked.diagnosisAr,
            labelEn = picked.diagnosisEn,
            isFreeText = false
        )
    )
    fun pickFreeText() {
        val text = query.trim()
        if (text.isNotEmpty()) {
            pick(
                DdxListEntry(
                    keyEn = null,
                    labelAr = text,
                    labelEn = null,
                    isFreeText = true
                )
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DdxPickerField(
            query = query,
            fieldLabel = fieldLabel,
            onQueryChange = {
                query = it
                lastAdded = null
            },
            onDone = {
                // Done = add what typing already found: the top
                // suggestion, else the typed words as free text.
                val top = suggestions.firstOrNull()
                when {
                    top != null -> pickSuggestion(top)
                    freeTextAllowed -> pickFreeText()
                }
            }
        )
        DdxPickerBody(
            state = DdxPickerBodyState(
                query = query,
                suggestions = suggestions,
                freeTextAllowed = freeTextAllowed,
                dictionaryEmpty = dictionary.isEmpty(),
                lastAdded = lastAdded
            ),
            onSelectSuggestion = { pickSuggestion(it) },
            onAddFreeText = { pickFreeText() }
        )
    }
}

/** The picker's text field: search icon, clear button while
 * typing, and a Done key that adds (see [DdxDiagnosisPicker]). */
@Composable
internal fun DdxPickerField(
    query: String,
    fieldLabel: String,
    onQueryChange: (String) -> Unit,
    onDone: () -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(sy.medpro.watani.data.tr(fieldLabel)) },
        placeholder = { Text(sy.medpro.watani.data.tr("مثال: احتشاء…")) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = sy.medpro.watani.data.tr("مسح"))
                }
            }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() })
    )
}

/** What the picker shows under the field, as one value bundle. */
internal data class DdxPickerBodyState(
    val query: String,
    val suggestions: List<DdxDictionaryEntry>,
    val freeTextAllowed: Boolean,
    val dictionaryEmpty: Boolean,
    val lastAdded: String?
)

/** The under-field area: added-confirmation, how-to hint,
 * suggestion cards, or the explicit no-match line + free-text
 * button. Exactly one state is visible at a time. */
@Composable
internal fun DdxPickerBody(
    state: DdxPickerBodyState,
    onSelectSuggestion: (DdxDictionaryEntry) -> Unit,
    onAddFreeText: () -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    when {
        state.lastAdded != null && state.query.isBlank() -> Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = brandInk(),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("أُضيف إلى القائمة: ${state.lastAdded} — اكتب تشخيصاً آخر أو تابع."),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
        }
        state.query.isBlank() -> Text(sy.medpro.watani.data.tr(if (state.dictionaryEmpty) {
                "اكتب اسم التشخيص ثم اضغط زر الإضافة."
            } else {
                "اكتب أول حروف التشخيص وستظهر اقتراحات — اضغط اقتراحاً واحداً لإضافته فوراً."
            }),
            fontSize = 12.sp,
            color = muted
        )
        state.suggestions.isNotEmpty() -> DdxPickerSuggestions(
            state = state,
            onSelectSuggestion = onSelectSuggestion,
            onAddFreeText = onAddFreeText
        )
        else -> DdxPickerNoMatch(state = state, onAddFreeText = onAddFreeText)
    }
}

/** The suggestion cards under the field, headed by the one-tap
 * instruction, with the free-text escape below them. */
@Composable
internal fun DdxPickerSuggestions(
    state: DdxPickerBodyState,
    onSelectSuggestion: (DdxDictionaryEntry) -> Unit,
    onAddFreeText: () -> Unit
) {
    Text(sy.medpro.watani.data.tr("اضغط تشخيصاً واحداً لإضافته:"),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = brandInk()
    )
    state.suggestions.forEach { entry ->
        DdxSuggestionRow(entry = entry, onSelect = onSelectSuggestion)
    }
    if (state.freeTextAllowed) {
        TextButton(
            onClick = onAddFreeText,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
        ) {
            Text(sy.medpro.watani.data.tr("ليس هذا ما قصدته — إضافة «${state.query.trim()}» كنص حر"))
        }
    }
}

/** The explicit no-match state: typing that found nothing says
 * so, and offers the free-text addition where it is allowed. */
@Composable
internal fun DdxPickerNoMatch(
    state: DdxPickerBodyState,
    onAddFreeText: () -> Unit
) {
    Text(sy.medpro.watani.data.tr("لا اقتراحات مطابقة لـ«${state.query.trim()}» — جرّب كلمة أقصر أو إملاءً آخر."),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    )
    if (state.freeTextAllowed) {
        DdxFreeTextAction(query = state.query, onAdd = { onAddFreeText() })
    }
}

/** One tappable suggestion card of [DdxDiagnosisPicker]: the
 * whole card is the button (full width, at least 56dp tall,
 * bordered so it reads as pressable), one tap adds it. */
@Composable
internal fun DdxSuggestionRow(
    entry: DdxDictionaryEntry,
    onSelect: (DdxDictionaryEntry) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, brandInk().copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button) { onSelect(entry) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.diagnosisAr, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    entry.diagnosisEn,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.Default.Add,
                contentDescription = sy.medpro.watani.data.tr("إضافة ${entry.diagnosisAr}"),
                tint = brandInk(),
                modifier = Modifier.size(24.dp)
            )
            Text(sy.medpro.watani.data.tr("إضافة"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
        }
    }
}

/** The free-text addition of [DdxDiagnosisPicker]: a full-width
 * button naming exactly what will be added, with the scoring
 * consequence stated under it before the student presses. */
@Composable
internal fun DdxFreeTextAction(query: String, onAdd: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
            onClick = {
                val text = query.trim()
                if (text.isNotEmpty()) {
                    onAdd(text)
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("إضافة «${query.trim()}» كما كتبتها"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
        Text(sy.medpro.watani.data.tr("نص حر: يظهر في قائمتك لكنه لا يُطابَق مع التشخيصات المرجعية عند التنقيط."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}
