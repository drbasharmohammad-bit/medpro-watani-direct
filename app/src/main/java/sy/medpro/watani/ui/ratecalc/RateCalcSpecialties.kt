@file:Suppress("LongParameterList", "LongMethod") // 1.2.110 specialties tab
package sy.medpro.watani.ui.ratecalc

import android.content.Context
import androidx.compose.ui.graphics.Color
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libGoldTint
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
 * بحث الاختصاصات المتاحة بحدود مفاضلات 2022–2026 (صحة ودراسات
 * عليا) المدمجة في التطبيق — يعمل بلا اتصال، والحدود السابقة
 * استرشادية لا تضمن قبول السنة القادمة.
 */
@Composable
internal fun SpecialtiesTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    differential: Double?
) {
    val all = remember(context) { loadSpecialtyLimits(context) }
    val state = remember { SpecialtyUiState() }
    val rawMark = RateCalcLogic.parseMark(inputs["spec_mark"] ?: "")
    val mark = rawMark?.takeIf { it in RATE_MIN..RATE_MAX }
    val results = remember(
        all, mark, state.type, state.year, state.admission,
        state.province, state.sort, state.onlyAvailable, inputs["spec_query"]
    ) {
        SpecialtySearch.filter(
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
    }
    // قائمة واحدة قابلة للتمرير: الفلاتر والنتائج معًا، حتى لا
    // تخنق الفلاترُ النتائجَ لارتفاع صفر في الأفقي أو الشاشات القصيرة.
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
                provinces = all.map { it.province }.distinct().sorted(),
                markInvalid = rawMark != null && mark == null
            )
        }
        item {
            Text(sy.medpro.watani.data.tr("النتائج: ${results.size} من ${all.size} حدًا سابقًا"),
                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = libAccentText()
            )
        }
        if (results.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RateHintCard(
                        "لا نتائج بهذه الفلاتر. جرّب مسح اسم الاختصاص أو إيقاف " +
                            "«إظهار ما يفتحه معدلي فقط» أو اختيار «الكل»."
                    )
                    OutlinedButton(onClick = {
                        state.type = null
                        state.year = null
                        state.admission = null
                        state.province = null
                        state.onlyAvailable = false
                        saveRateInput(context, inputs, "spec_query", "")
                    }) { Text(sy.medpro.watani.data.tr("مسح الفلاتر")) }
                }
            }
        }
        items(
            results,
            key = { "${it.type}|${it.year}|${it.admission}|${it.province}|${it.branch}|${it.minMark}" }
        ) { item ->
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

private class SpecialtyUiState {
    var type by mutableStateOf<String?>(null)
    var year by mutableStateOf<String?>(null)
    var admission by mutableStateOf<String?>(null)
    var province by mutableStateOf<String?>(null)
    var sort by mutableStateOf(SpecialtySort.HIGHEST_LIMIT)
    var onlyAvailable by mutableStateOf(true)
}

@Composable
private fun SpecialtyFilters(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    differential: Double?,
    state: SpecialtyUiState,
    provinces: List<String>,
    markInvalid: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RateHintCard(
            "الحدود التالية من مفاضلات 2022–2026 وهي استرشادية فقط؛ حدود 2025 و2026 لدمشق فقط " +
                "وبعضها تقديرات غير رسمية، وبقية المحافظات تقف عند 2024، فلا تعتبرها وعد قبول."
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RateNumberField(
                RateFieldArgs(
                    label = sy.medpro.watani.data.tr("معدل التفاضل الذي ستتقدم به"),
                    value = inputs["spec_mark"] ?: "",
                    maxHint = "/100"), modifier = Modifier.weight(1f
                )
            ) { saveRateInput(context, inputs, "spec_mark", it) }
            if (differential != null) {
                Button(
                    onClick = { saveRateInput(context, inputs, "spec_mark", fmtRate(differential)) },
                    modifier = Modifier.padding(top = 8.dp)
                ) { Text(sy.medpro.watani.data.tr("معدلي المحسوب")) }
            }
        }
        if (markInvalid) {
            RateHintCard("المعدل يجب أن يكون بين 0 و100؛ تُعرض الآن كل الحدود بلا قيد المعدل.")
        }
        RateNumberField(
            RateFieldArgs(
                label = sy.medpro.watani.data.tr("ابحث باسم الاختصاص"),
                value = inputs["spec_query"] ?: "",
                maxHint = "",
                numeric = false
            )
        ) { saveRateInput(context, inputs, "spec_query", it) }
        ChipRow(
            "النوع",
            listOf(null to "الكل", "صحة" to "صحة", "دراسات عليا" to "دراسات عليا"),
            state.type
        ) { state.type = it }
        ChipRow(
            "سنة الحد",
            listOf(null to "الكل", "2026" to "2026", "2025" to "2025", "2024" to "2024", "2023" to "2023", "2022" to "2022"),
            state.year, { state.year = it }
        )
        ChipRow(
            "القبول",
            listOf(null to "الكل", "عام" to "عام", "موازي" to "موازي"),
            state.admission, { state.admission = it }
        )
        ProvincePicker(state.province, provinces) { state.province = it }
        SpecialtySortRow(state)
    }
}


@Composable
private fun SpecialtySortRow(state: SpecialtyUiState) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr("الترتيب:"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            FilterChip(
                selected = state.sort == SpecialtySort.HIGHEST_LIMIT,
                onClick = { state.sort = SpecialtySort.HIGHEST_LIMIT },
                label = { Text(sy.medpro.watani.data.tr("الأعلى حدًا")) }
            )
            FilterChip(
                selected = state.sort == SpecialtySort.LOWEST_LIMIT,
                onClick = { state.sort = SpecialtySort.LOWEST_LIMIT },
                label = { Text(sy.medpro.watani.data.tr("الأدنى حدًا")) }
            )
            FilterChip(
                selected = state.sort == SpecialtySort.BRANCH_NAME,
                onClick = { state.sort = SpecialtySort.BRANCH_NAME },
                label = { Text(sy.medpro.watani.data.tr("الاسم")) }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = state.onlyAvailable, onCheckedChange = { state.onlyAvailable = it })
            Text(sy.medpro.watani.data.tr("  إظهار ما يفتحه معدلي فقط"),
                fontSize = 13.5.sp, fontWeight = FontWeight.Bold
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
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(sy.medpro.watani.data.tr("$label:"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        options.forEach { (value, text) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(sy.medpro.watani.data.tr(text)) }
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
            Text(sy.medpro.watani.data.tr("المحافظة: ${province ?: "الكل"}"))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(sy.medpro.watani.data.tr("كل المحافظات")) },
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
            Text(sy.medpro.watani.data.tr("${item.type} · ${item.year} · ${item.province} · قبول ${item.admission}"),
                fontSize = 12.5.sp, color = libGoldText(), fontWeight = FontWeight.Bold
            )
            if (mark != null) {
                Spacer(Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr(if (item.minMark <= mark) {
                        "معدلك أعلى من هذا الحد السابق بمقدار ${fmtRate(mark - item.minMark)}"
                    } else {
                        "ينقصك ${fmtRate(item.minMark - mark)} عن هذا الحد السابق"
                    }),
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
internal fun RateHintCard(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(libGoldTint(), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(sy.medpro.watani.data.tr(text), fontSize = 12.5.sp, lineHeight = 19.sp, color = libGoldText())
    }
}

@Composable
internal fun RateResultCard(title: String, value: String, note: String? = null) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(LibColors.MaroonBrush, RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Column {
            Text(sy.medpro.watani.data.tr(title), color = LibColors.GoldSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(note, color = Color.White, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
internal fun YearSubjectFields(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    yearIndex: Int,
    year: RateYear
) {
    year.subjects.forEachIndexed { i, subject ->
        if (subject.hasPractical) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RateNumberField(
                    RateFieldArgs(
                        label = sy.medpro.watani.data.tr("${subject.name} — نظري"),
                        value = inputs["y${yearIndex}_m$i"] ?: "",
                        maxHint = "/100"), modifier = Modifier.weight(1f
                    )
                ) { saveRateInput(context, inputs, "y${yearIndex}_m$i", it) }
                RateNumberField(
                    RateFieldArgs(
                        label = sy.medpro.watani.data.tr("${subject.name} — عملي"),
                        value = inputs["y${yearIndex}_p$i"] ?: "",
                        maxHint = "/30"), modifier = Modifier.weight(1f
                    )
                ) { saveRateInput(context, inputs, "y${yearIndex}_p$i", it) }
            }
        } else {
            RateNumberField(
                RateFieldArgs(
                    label = subject.name,
                    value = inputs["y${yearIndex}_m$i"] ?: "",
                    maxHint = "/100"
                )
            ) { saveRateInput(context, inputs, "y${yearIndex}_m$i", it) }
        }
    }
}
