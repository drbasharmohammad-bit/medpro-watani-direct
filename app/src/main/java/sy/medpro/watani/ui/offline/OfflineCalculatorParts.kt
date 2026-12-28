package sy.medpro.watani.ui.offline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep

/**
 * Batch 5.4: OfflineClinicalCalculatorsScreen children (CURB-65
 * tab and ABG tab), extracted verbatim from the host screen. The
 * ABG result keeps its original String.format call untouched —
 * the D-LOC-6 documented keep: no Locale is added anywhere.
 */
internal class CurbState(
    confusion: MutableState<Boolean>,
    urea: MutableState<Boolean>,
    resp: MutableState<Boolean>,
    bp: MutableState<Boolean>,
    age65: MutableState<Boolean>
) {
    var cConfusion by confusion
    var cUrea by urea
    var cResp by resp
    var cBp by bp
    var cAge65 by age65
}

internal class AbgInputState(
    ph: MutableState<String>,
    pco2: MutableState<String>,
    hco3: MutableState<String>,
    na: MutableState<String>,
    cl: MutableState<String>
) {
    var phInput by ph
    var pco2Input by pco2
    var hco3Input by hco3
    var naInput by na
    var clInput by cl
}

@Composable
internal fun Curb65Tab(state: CurbState) {
    val curbScore = listOf(state.cConfusion, state.cUrea, state.cResp, state.cBp, state.cAge65).count { it }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CurbScoreCard(curbScore)
        }

        val criteria = listOf(
            Triple("C — تخليط ذهني حديث البدء (Confusion)", state.cConfusion) { v: Boolean -> state.cConfusion = v },
            Triple("U — يوريا الدم > 42 ملغ/دل أو BUN > 19 mg/dL", state.cUrea) { v: Boolean -> state.cUrea = v },
            Triple("R — تسرع التنفس ≥ 30 مرة/دقيقة", state.cResp) { v: Boolean -> state.cResp = v },
            Triple("B — هبوط الضغط (الانقباضي < 90 أو الانبساطي ≤ 60 mmHg)", state.cBp) { v: Boolean -> state.cBp = v },
            Triple("65 — العمر ≥ 65 سنة", state.cAge65) { v: Boolean -> state.cAge65 = v }
        )

        items(criteria) { (label, checked, onToggle) ->
            CurbCriterionRow(label, checked, onToggle)
        }
    }
}

@Composable
internal fun CurbScoreCard(curbScore: Int) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("مجموع حرز CURB-65: $curbScore من 5"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(modifier = Modifier.height(6.dp))
            val recommendation = when (curbScore) {
                0, 1 -> "خطورة منخفضة — التدبير خارج المشفى (Outpatient) بصادات فموية."
                2 -> "خطورة متوسطة — استشفاء قصير في الجناح العام أو مراقبة حثيثة."
                else -> "ذات رئة وخيمة عالية الخطورة (3-5) — استشفاء فوري وتقييم للقبول في العناية المشددة (ICU)."
            }
            Text(recommendation, color = Color.White, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun CurbCriterionRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggle(it) })
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr(label), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

internal fun abgDisorder(ph: Float, pco2: Float, hco3: Float, anionGap: Float): String = when {
    ph < ABG_PH_ACIDOSIS_LIMIT && hco3 < ABG_HCO3_LOW_LIMIT_MEQ_L ->
        if (anionGap > ABG_ANION_GAP_HIGH_LIMIT_MEQ_L) "حماض استقلابي مرتفع الفجوة الأنيونية (High Anion Gap Metabolic Acidosis " +
            "- MUDPILES/DKA)"
            else "حماض استقلابي طبيعي الفجوة الأنيونية (مفرط الكلور - إسهال أو RTA)"
    ph < ABG_PH_ACIDOSIS_LIMIT && pco2 > ABG_PCO2_HIGH_LIMIT_MMHG -> "حماض تنفسي (Respiratory Acidosis - نقص تهوية / COPD)"
    ph > ABG_PH_ALKALOSIS_LIMIT && hco3 > ABG_HCO3_HIGH_LIMIT_MEQ_L ->
        "قلاء استقلابي (Metabolic Alkalosis - إقياءات متكررة / تضيق بواب / مدرات)"
    ph > ABG_PH_ALKALOSIS_LIMIT && pco2 < ABG_PCO2_LOW_LIMIT_MMHG -> "قلاء تنفسي (Respiratory Alkalosis - فرط تهوية / صمة رئوية)"
    else -> "توازن حمضي قلوي ضمن الحدود الطبيعية أو اضطراب مختلط معوض"
}

@Composable
internal fun AbgTab(state: AbgInputState) {
    val ph = state.phInput.toFloatOrNull() ?: ABG_PH_DEFAULT
    val pco2 = state.pco2Input.toFloatOrNull() ?: ABG_PCO2_DEFAULT_MMHG
    val hco3 = state.hco3Input.toFloatOrNull() ?: ABG_HCO3_DEFAULT_MEQ_L
    val na = state.naInput.toFloatOrNull() ?: ABG_NA_DEFAULT_MEQ_L
    val cl = state.clInput.toFloatOrNull() ?: ABG_CL_DEFAULT_MEQ_L
    val anionGap = na - (cl + hco3)
    val disorder = abgDisorder(ph, pco2, hco3, anionGap)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AbgResultCard(disorder, anionGap)
        }

        item {
            AbgInputRowFirst(state)
        }

        item {
            AbgInputRowSecond(state)
        }
    }
}

@Composable
internal fun AbgResultCard(disorder: String, anionGap: Float) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("النتيجة الفورية لتحليل ABG:"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(disorder, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("الفجوة الأنيونية (Anion Gap): ${String.format("%.1f", anionGap)} mEq/L (الطبيعي " +
                    "8–12)"),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
internal fun AbgInputRowFirst(state: AbgInputState) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = state.phInput,
            onValueChange = { state.phInput = it },
            label = { Text(sy.medpro.watani.data.tr("pH")) },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
        OutlinedTextField(
            value = state.pco2Input,
            onValueChange = { state.pco2Input = it },
            label = { Text(sy.medpro.watani.data.tr("PaCO2")) },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
        OutlinedTextField(
            value = state.hco3Input,
            onValueChange = { state.hco3Input = it },
            label = { Text(sy.medpro.watani.data.tr("HCO3-")) },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
    }
}

@Composable
internal fun AbgInputRowSecond(state: AbgInputState) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = state.naInput,
            onValueChange = { state.naInput = it },
            label = { Text(sy.medpro.watani.data.tr("Na+ (mEq/L)")) },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
        OutlinedTextField(
            value = state.clInput,
            onValueChange = { state.clInput = it },
            label = { Text(sy.medpro.watani.data.tr("Cl- (mEq/L)")) },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalcTabRow(selectedTab: Int, onSelect: (Int) -> Unit) {
    // 1.2.87: تبويبات قابلة للتمرير — النص الطويل لا ينضغط بنصف الشاشة.
    PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
        Tab(
            selected = selectedTab == 0,
            onClick = { onSelect(0) },
            text = { Text(sy.medpro.watani.data.tr("معيار CURB-65 لذات الرئة"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
        )
        Tab(
            selected = selectedTab == 1,
            onClick = { onSelect(1) },
            text = { Text(sy.medpro.watani.data.tr("مفسر غازات الدم ABG"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
        )
    }
}
