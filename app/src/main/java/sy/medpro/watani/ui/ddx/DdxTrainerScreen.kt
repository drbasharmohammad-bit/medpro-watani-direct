package sy.medpro.watani.ui.ddx

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.ui.theme.brandInk

// ---------------------------------------------------------------------------
// First-attempt progress record (SharedPreferences).
// Only the FIRST attempt of each case is stored; replays are practice and
// never replace it (design doc, closing step). Stored per case id:
// the student's probability ranking, the danger set, the A1 points and
// the total score of that first attempt, and a timestamp. Records saved
// before the full scoring existed have no total and stay readable.
// ---------------------------------------------------------------------------

private const val DDX_PREFS_NAME = "watani_ddx_progress"
private const val DDX_PREFS_KEY_RECORDS = "first_attempts_json"

data class DdxAttemptRecord(
    val caseId: String,
    val rankingLabels: List<String>,
    val rankingEn: List<String>,
    val mnmLabels: List<String>,
    val mnmEn: List<String>,
    val a1Points: Int,
    val total: Int? = null,
    val timestamp: Long
)

internal fun readDdxAttemptRecords(context: Context): Map<String, DdxAttemptRecord> {
    return try {
        val prefs = context.getSharedPreferences(DDX_PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(DDX_PREFS_KEY_RECORDS, null) ?: return emptyMap()
        val root = JSONObject(raw)
        val result = mutableMapOf<String, DdxAttemptRecord>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val caseId = keys.next()
            val obj = root.optJSONObject(caseId) ?: continue
            fun stringList(name: String): List<String> {
                val arr = obj.optJSONArray(name) ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }
            }
            result[caseId] = DdxAttemptRecord(
                caseId = caseId,
                rankingLabels = stringList("rankingLabels"),
                rankingEn = stringList("rankingEn"),
                mnmLabels = stringList("mnmLabels"),
                mnmEn = stringList("mnmEn"),
                a1Points = obj.optInt("a1", 0),
                // Records saved before the full scoring existed carry
                // no total; they stay readable and show A1 only.
                total = if (obj.has("total") && !obj.isNull("total")) {
                    obj.optInt("total")
                } else {
                    null
                },
                timestamp = obj.optLong("ts", 0L)
            )
        }
        result
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun saveDdxFirstAttempt(context: Context, record: DdxAttemptRecord) {
    try {
        val prefs = context.getSharedPreferences(DDX_PREFS_NAME, Context.MODE_PRIVATE)
        val existing = readDdxAttemptRecords(context)
        if (existing.containsKey(record.caseId)) return // first attempt only
        val rawRecords = prefs.getString(DDX_PREFS_KEY_RECORDS, null)
        val root = if (rawRecords == null) {
            JSONObject()
        } else {
            try {
                JSONObject(rawRecords)
            } catch (_: Exception) {
                // Corrupt stored JSON: abort this save instead of
                // rebuilding from an empty root and wiping every other
                // case's first-attempt record.
                return
            }
        }
        val obj = JSONObject()
            .put("rankingLabels", JSONArray(record.rankingLabels))
            .put("rankingEn", JSONArray(record.rankingEn))
            .put("mnmLabels", JSONArray(record.mnmLabels))
            .put("mnmEn", JSONArray(record.mnmEn))
            .put("a1", record.a1Points)
            .put("ts", record.timestamp)
        record.total?.let { obj.put("total", it) }
        root.put(record.caseId, obj)
        prefs.edit().putString(DDX_PREFS_KEY_RECORDS, root.toString()).apply()
    } catch (_: Exception) {
        // Progress persistence is best-effort; a failed save never blocks play.
    }
}

internal fun ddxDifficultyLabel(difficulty: String?): String = when (difficulty) {
    "core" -> "أساسي"
    "advanced" -> "متقدّم"
    else -> difficulty ?: ""
}

internal fun ddxSexLabel(sex: String?): String = when (sex) {
    "male" -> "ذكر"
    "female" -> "أنثى"
    else -> sex ?: ""
}

// ---------------------------------------------------------------------------
// Screen root: self-contained hosting and loading, mirroring
// AuscultationTrainerScreen (disk copy first; the first download is
// owned by PackDownloadManager since 1.2.45 — cache audit fix F6).
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DdxTrainerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = remember { DdxPackState() }
    var selectedCaseId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var systemFilter by remember { mutableStateOf<String?>(null) }
    var difficultyFilter by remember { mutableStateOf<String?>(null) }

    DdxPackEffects(pack, context, scope)

    val cases = pack.envelope?.cases.orEmpty()
    val selectedCase = cases.firstOrNull { it.id != null && it.id == selectedCaseId }

    // بوابة الأدوات (1.2.54): بدء حالة تدريبية (فتحها) = استخدام واحد.
    LaunchedEffect(selectedCaseId) {
        if (selectedCaseId != null) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "ddx_trainer")
        }
    }

    // Back-navigation fix (1.2.22): the system back button steps
    // exactly like the top-bar back (open case → case list → exit);
    // it used to exit the whole trainer in one press.
    androidx.activity.compose.BackHandler {
        if (selectedCase != null) selectedCaseId = null else onBack()
    }

    DdxTrainerContent(
        pack = pack,
        selectedCase = selectedCase,
        filters = DdxListFilters(
            searchQuery = searchQuery,
            systemFilter = systemFilter,
            difficultyFilter = difficultyFilter
        ),
        listCallbacks = DdxListCallbacks(
            onSearchChange = { searchQuery = it },
            onSystemFilterChange = { systemFilter = it },
            onDifficultyFilterChange = { difficultyFilter = it },
            onSelectCase = { selectedCaseId = it }
        ),
        callbacks = DdxContentCallbacks(
            onBack = onBack,
            onExitCase = { selectedCaseId = null },
            onRetry = { pack.load(context, scope) },
            onFirstAttemptSaved = { pack.attemptRecords = readDdxAttemptRecords(context) }
        )
    )
}

// ---------------------------------------------------------------------------
// Dictionary picker: free typing with autocomplete suggestions from the
// bank dictionary. Picking a suggestion fixes the diagnosis identity
// (diagnosis_en). With allowFreeText, unpicked text is accepted as a
// free entry, displayed as typed and scored 0 points / 0 penalty.
// ---------------------------------------------------------------------------

// C2: free-text diagnosis intent — allowed, non-blank, and absent from the dictionary.
internal fun isFreeTextDiagnosis(
    query: String,
    dictionary: List<DdxDictionaryEntry>,
    allowFreeText: Boolean
): Boolean = allowFreeText && query.isNotBlank() && dictionary.none {
    it.diagnosisAr.trim() == query.trim() ||
        ddxMatchKey(it.diagnosisEn) == ddxMatchKey(query)
}

/** Row-state bundle of [DdxWorkingRow] (batch 5.3 parameter
 * bundle — the declaration the extraction referenced but never
 * wrote; fields copy the original DdxWorkingRow parameters
 * verbatim). */
internal data class DdxRankRowState(
    val index: Int,
    val entry: DdxListEntry,
    val isFirst: Boolean,
    val isLast: Boolean,
    val mnmChecked: Boolean?
)

@Composable
@Suppress("LongMethod")
internal fun DdxWorkingRow(
    state: DdxRankRowState,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: (() -> Unit)?,
    onMnmToggle: ((Boolean) -> Unit)?
) {
    val index = state.index
    val entry = state.entry
    val isFirst = state.isFirst
    val isLast = state.isLast
    val mnmChecked = state.mnmChecked
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr("${index + 1}."), fontWeight = FontWeight.Bold, color = brandInk())
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.labelAr, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (!entry.labelEn.isNullOrBlank()) {
                    Text(
                        entry.labelEn,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                if (entry.isFreeText) {
                    Text(sy.medpro.watani.data.tr("نص حر — بلا مطابقة مرجعية"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            if (mnmChecked != null && onMnmToggle != null) {
                // ddxTypingPicksInstantly: the must-not-miss box
                // carries its own label — an unlabelled checkbox
                // beside a diagnosis explains nothing. The whole
                // labelled column is the tap target.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onMnmToggle(!mnmChecked) }
                ) {
                    Checkbox(checked = mnmChecked, onCheckedChange = onMnmToggle)
                    Text(sy.medpro.watani.data.tr("لا يُفوَّت"),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk()
                    )
                }
            }
            IconButton(onClick = onMoveUp, enabled = !isFirst) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = sy.medpro.watani.data.tr("رفع"))
            }
            IconButton(onClick = onMoveDown, enabled = !isLast) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = sy.medpro.watani.data.tr("خفض"))
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف"))
                }
            }
        }
    }
}

