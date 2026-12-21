package sy.medpro.watani.ui.ratecalc

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libGoldText

/**
 * بحث الاختصاصات المتاحة بحدود مفاضلات 2022–2024 (صحة ودراسات
 * عليا) المدمجة في التطبيق — يعمل بلا اتصال، والحدود السابقة
 * استرشادية لا تضمن قبول السنة القادمة.
 */
/** حالة فلاتر بحث الاختصاصات مجمعة حتى لا تتضخم تواقيع الدوال. */
internal class SpecialtyUiState {
    var type by mutableStateOf<String?>(null)
    var year by mutableStateOf<String?>(null)
    var admission by mutableStateOf<String?>(null)
    var province by mutableStateOf<String?>(null)
    var sort by mutableStateOf(SpecialtySort.HIGHEST_LIMIT)
    var onlyAvailable by mutableStateOf(true)
}

@Composable
internal fun SpecialtiesTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    differential: Double?
) {
    val all = remember(context) { loadSpecialtyLimits(context) }
    val state = remember { SpecialtyUiState() }
    val mark = RateCalcLogic.parseMark(inputs["spec_mark"] ?: "")
    val results = SpecialtySearch.filter(
        all,
        SpecialtyFilter(
            mark = mark,
            onlyAvailable = state.onlyAvailable,
            type = state.type,
            year = state.year,
            province = state.province,
            admission = state.admission,
            branchQuery = inputs["spec_query"] ?: "",
            sort = state.sort
        )
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
        SpecialtyFilters(
            context = context,
            inputs = inputs,
            differential = differential,
            state = state,
            provinces = remember(all) { all.map { it.province }.distinct().sorted() }
        )
        }
        item {
            Text(
                "النتائج: ${results.size} من ${all.size} حدًا سابقًا",
                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = libAccentText()
            )
        }
        items(results, key = { "${it.type}|${it.year}|${it.admission}|${it.province}|${it.branch}" }) { item ->
            SpecialtyCard(item, mark)
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

private fun loadSpecialtyLimits(context: Context): List<SpecialtyLimit> =
    runCatching {
        context.assets.open("rate_specialties.tsv").bufferedReader().use { reader ->
            SpecialtySearch.parseTsv(reader.readText())
        }
    }.getOrDefault(emptyList())

@Composable
private fun SpecialtyFilters(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    differential: Double?,
    state: SpecialtyUiState,
    provinces: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RateHintCard(
            "الحدود التالية من مفاضلات 2022–2024 وهي استرشادية فقط؛ " +
                "حدود كل سنة تتغير بعدد المقاعد والمتقدمين، فلا تعتبرها وعد قبول."
        )
        SpecialtyMarkRow(context, inputs, differential)
        OutlinedTextField(
            value = inputs["spec_query"] ?: "",
            onValueChange = { saveRateInput(context, inputs, "spec_query", it) },
            label = { Text("ابحث باسم الاختصاص", fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SpecialtyChipFilters(state, provinces)
    }
}

@Composable
private fun SpecialtyMarkRow(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    differential: Double?
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RateNumberField(
            label = "معدل التفاضل الذي ستتقدم به",
            value = inputs["spec_mark"] ?: "",
            maxHint = "/100",
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "spec_mark", it) }
        if (differential != null) {
            Button(
                onClick = { saveRateInput(context, inputs, "spec_mark", fmtRate(differential)) },
                modifier = Modifier.padding(top = 8.dp)
            ) { Text("معدلي المحسوب") }
        }
    }
}

@Composable
private fun SpecialtyChipFilters(state: SpecialtyUiState, provinces: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChipRow(
            "النوع",
            listOf(null to "الكل", "صحة" to "صحة", "دراسات عليا" to "دراسات عليا"),
            state.type
        ) { state.type = it }
        ChipRow(
            "سنة الحد",
            listOf(null to "الكل", "2024" to "2024", "2023" to "2023", "2022" to "2022"),
            state.year
        ) { state.year = it }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChipRow(
                "القبول",
                listOf(null to "الكل", "عام" to "عام", "موازي" to "موازي"),
                state.admission
            ) { state.admission = it }
            ProvincePicker(state.province, provinces) { state.province = it }
        }
        SpecialtySortRow(state)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = state.onlyAvailable,
                onCheckedChange = { state.onlyAvailable = it }
            )
            Text(
                "  إظهار ما يفتحه معدلي فقط",
                fontSize = 13.5.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SpecialtySortRow(state: SpecialtyUiState) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("الترتيب:", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        FilterChip(
            selected = state.sort == SpecialtySort.HIGHEST_LIMIT,
            onClick = { state.sort = SpecialtySort.HIGHEST_LIMIT },
            label = { Text("الأعلى حدًا") }
        )
        FilterChip(
            selected = state.sort == SpecialtySort.LOWEST_LIMIT,
            onClick = { state.sort = SpecialtySort.LOWEST_LIMIT },
            label = { Text("الأدنى حدًا") }
        )
        FilterChip(
            selected = state.sort == SpecialtySort.BRANCH_NAME,
            onClick = { state.sort = SpecialtySort.BRANCH_NAME },
            label = { Text("الاسم") }
        )
    }
}

@Composable
private fun ChipRow(
    label: String,
    options: List<Pair<String?, String>>,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label:", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        options.forEach { (value, text) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(text) }
            )
        }
    }
}

@Composable
private fun ProvincePicker(
    province: String?,
    provinces: List<String>,
    onProvince: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("المحافظة: ${province ?: "الكل"}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("كل المحافظات") },
                onClick = { onProvince(null); expanded = false }
            )
            provinces.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item) },
                    onClick = { onProvince(item); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun SpecialtyCard(item: SpecialtyLimit, mark: Double?) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    item.branch,
                    fontSize = 15.5.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    fmtRate(item.minMark),
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText()
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${item.type} · ${item.year} · ${item.province} · قبول ${item.admission}",
                fontSize = 12.5.sp, color = libGoldText(), fontWeight = FontWeight.Bold
            )
            if (mark != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (item.minMark <= mark) {
                        "معدلك أعلى من هذا الحد السابق بمقدار ${fmtRate(mark - item.minMark)}"
                    } else {
                        "ينقصك ${fmtRate(item.minMark - mark)} عن هذا الحد السابق"
                    },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
