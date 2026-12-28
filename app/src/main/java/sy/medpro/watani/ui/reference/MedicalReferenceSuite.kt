@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.reference

import android.content.Context
import com.squareup.moshi.JsonClass
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.BundledJsonContent
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.twoPaneForWidth
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk

// 1.2.74: @JsonClass so these models survive R8 even without the
// package keep (same two-layer pattern as the PDF DTOs in 1.2.37);
// the generated-adapter lookup falls back to the reflective
// adapter, whose names the keep rules now preserve.
@JsonClass(generateAdapter = true)
data class DdxEntry(
    val condition: String,
    val hallmark: String,
    val action: String
)

@JsonClass(generateAdapter = true)
data class ClinicalAlgorithmModel(
    val id: String,
    val title: String,
    val specialty: String,
    val guidelineSource: String,
    val initialAssessment: String,
    val steps: List<String>,
    val redFlags: List<String>,
    val ddxComparison: List<DdxEntry> // Condition, Key Hallmark, Definitive Test/Action
)

@JsonClass(generateAdapter = true)
data class FirstLineDrugModel(
    val conditionAr: String,
    val specialty: String,
    val firstLineDrug: String,
    val mechanismOrDose: String,
    val alternativeOrAllergy: String,
    val pregnancyOrContraindication: String,
    val sourceRef: String
)

@JsonClass(generateAdapter = true)
data class NormalLabReference(
    val category: String,
    val analyteName: String,
    val normalRange: String,
    val criticalClinicalNote: String
)

/**
 * D-18: the accredited reference content (50 algorithms, 4 first-line
 * drug entries, 30 normal-lab references) no longer lives as Kotlin
 * literals — it was converted 1:1 into bundled JSON assets
 * (medical_ref_algorithms.json / medical_ref_drugs.json /
 * medical_ref_labs.json) and loads through [BundledJsonContent],
 * in the same accessor pattern as calcSpecs. A missing/corrupt
 * asset yields an empty list (never a crash); the screens render
 * their empty states.
 */
object AccreditedMedicalData {
    fun algorithms(context: Context): List<ClinicalAlgorithmModel> =
        BundledJsonContent.loadList(context, "medical_ref_algorithms.json", ClinicalAlgorithmModel::class.java)

    fun firstLineDrugs(context: Context): List<FirstLineDrugModel> =
        BundledJsonContent.loadList(context, "medical_ref_drugs.json", FirstLineDrugModel::class.java)

    fun normalLabs(context: Context): List<NormalLabReference> =
        BundledJsonContent.loadList(context, "medical_ref_labs.json", NormalLabReference::class.java)
}

@Composable
fun ClinicalAlgorithmsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val algorithms = remember(context) { AccreditedMedicalData.algorithms(context) }
    var selectedSpecialty by remember { mutableStateOf<String?>(null) }
    var selectedAlgorithm by remember { mutableStateOf<ClinicalAlgorithmModel?>(null) }
    val specialties = remember(algorithms) { algorithms.map { it.specialty }.distinct() }

    BackHandler {
        when {
            selectedAlgorithm != null -> selectedAlgorithm = null
            selectedSpecialty != null -> selectedSpecialty = null
            else -> onBack()
        }
    }

    DrawerScreenScaffold(
        title = sy.medpro.watani.data.tr("خوارزميات التدبير السريري"),
        onBack = {
            when {
                selectedAlgorithm != null -> selectedAlgorithm = null
                selectedSpecialty != null -> selectedSpecialty = null
                else -> onBack()
            }
        }
    ) { padding ->
        if (algorithms.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
            ) { Text(sy.medpro.watani.data.tr("لا محتوى متاحاً حالياً.")) }
            return@DrawerScreenScaffold
        }
        // Tablet: grouped specialty list (360 dp) + detail pane.
        if (twoPaneForWidth(360.dp)) {
            val current = selectedAlgorithm ?: algorithms.first()
            Row(
                modifier = Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background).padding(padding)
            ) {
                LazyColumn(
                    modifier = Modifier.width(360.dp).fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    specialties.forEach { specialty ->
                        item(key = "h-$specialty") {
                            Text(
                                specialty, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                color = brandInk(),
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(algorithms.filter { it.specialty == specialty }, key = { it.id }) { alg ->
                            AlgorithmListCard(alg, selected = current.id == alg.id) {
                                selectedAlgorithm = alg
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) { algorithmDetailItems(current) }
            }
            return@DrawerScreenScaffold
        }
        // Phone: specialties -> algorithms of the specialty -> detail.
        val algorithm = selectedAlgorithm
        val specialty = selectedSpecialty
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            when {
                algorithm != null -> algorithmDetailItems(algorithm)
                specialty != null -> {
                    item {
                        Text(
                            specialty, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                            color = brandInk(), modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    items(algorithms.filter { it.specialty == specialty }, key = { it.id }) { alg ->
                        AlgorithmListCard(alg, selected = false) { selectedAlgorithm = alg }
                    }
                }
                else -> {
                    item {
                        Text(sy.medpro.watani.data.tr("اختر الاختصاص"), fontWeight = FontWeight.Bold, fontSize = 18.sp,
                            color = brandInk(), modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    items(specialties, key = { it }) { spec ->
                        val count = algorithms.count { it.specialty == spec }
                        Card(
                            onClick = { selectedSpecialty = spec },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    spec, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                    color = brandInk(), modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = goldInk().copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(sy.medpro.watani.data.tr("$count خوارزمية"), fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold, color = goldInk(),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlgorithmListCard(
    alg: ClinicalAlgorithmModel,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaroonPrimary else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            alg.title.removePrefix("خوارزمية تدبير ").removePrefix("خوارزمية مقاربة "),
            fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

/**
 * The algorithm detail (hero card, steps, red flags, ddx table) as
 * lazy-list items — shared by the narrow single column and the
 * expanded two-pane detail pane (tablet 1.2.75).
 */
private fun androidx.compose.foundation.lazy.LazyListScope.algorithmDetailItems(currentAlgorithm: ClinicalAlgorithmModel) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(currentAlgorithm.specialty, color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(sy.medpro.watani.data.tr(currentAlgorithm.title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(sy.medpro.watani.data.tr("التقييم الأولي الفوري: ${currentAlgorithm.initialAssessment}"), color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                    }
                }
            }

            items(currentAlgorithm.steps) { step ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(step, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = errorInk().copy(alpha = 0.09f)),
                    border = BorderStroke(1.dp, errorInk().copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(sy.medpro.watani.data.tr("الرايات الحمراء والتحذيرات السريرية الحاسمة (Red Flags):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = errorInk())
                        Spacer(modifier = Modifier.height(6.dp))
                        currentAlgorithm.redFlags.forEach { flag ->
                            Text(sy.medpro.watani.data.tr("• $flag"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk())
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }

            algorithmDdxCard(currentAlgorithm)
}

/** The differential-diagnosis comparison table card. */
private fun androidx.compose.foundation.lazy.LazyListScope.algorithmDdxCard(currentAlgorithm: ClinicalAlgorithmModel) {
    item {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(sy.medpro.watani.data.tr("جدول التشخيص التفريقي السريري المعتمد:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(8.dp))
                currentAlgorithm.ddxComparison.forEach { (cond, hallmark, action) ->
                    Surface(
                        color = brandInk().copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(cond, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                            Text(sy.medpro.watani.data.tr("العلامة المميزة: $hallmark"), fontSize = 12.sp)
                            Text(sy.medpro.watani.data.tr("الاستقصاء/التدبير الحاسم: $action"), fontSize = 12.sp, color = successInk(), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FirstLineDrugsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val drugs = remember(context) { AccreditedMedicalData.firstLineDrugs(context) }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    // 1.2.74: this screen had NO empty state — when the bundled
    // asset failed to load it rendered a bare white screen (the
    // DOC blank screen the owner reported). Same empty state as
    // the algorithms screen above.
    if (drugs.isEmpty()) {
        DrawerScreenScaffold(
            title = sy.medpro.watani.data.tr("دليل الخطوط العلاجية الأولى والأدوية الأساسية (DOC)"),
            onBack = onBack
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                Text(sy.medpro.watani.data.tr("لا محتوى متاحاً حالياً."))
            }
        }
        return
    }
    DrawerScreenScaffold(
        title = sy.medpro.watani.data.tr("دليل الخطوط العلاجية الأولى والأدوية الأساسية (DOC)"),
        onBack = onBack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Tablet 1.2.75: two drug cards per row at ≥600 dp.
            if (mediumWidth) {
                val rows = drugs.chunked(2)
                items(rows, key = { it.first().conditionAr }) { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { drug ->
                            Box(modifier = Modifier.weight(1f)) {
                                FirstLineDrugCard(drug = drug)
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                items(drugs) { drug ->
                    FirstLineDrugCard(drug = drug)
                }
            }
        }
    }
}

@Composable
private fun FirstLineDrugCard(drug: FirstLineDrugModel) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(drug.conditionAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk(), modifier = Modifier.weight(1f))
                            Surface(color = brandInk().copy(alpha = 0.1f), shape = RoundedCornerShape(8.dp)) {
                                Text(drug.specialty, color = brandInk(), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = successInk().copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(sy.medpro.watani.data.tr("خط العلاج الأول (Drug of Choice):"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = successInk())
                                Text(drug.firstLineDrug, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(drug.mechanismOrDose, fontSize = 12.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(sy.medpro.watani.data.tr("• البديل / الحالات الخاصة: ${drug.alternativeOrAllergy}"), fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(sy.medpro.watani.data.tr("• تحذير ومضاد استطباب: ${drug.pregnancyOrContraindication}"), fontSize = 12.sp, color = errorInk(), fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(sy.medpro.watani.data.tr("المرجع: ${drug.sourceRef}"), fontSize = 11.sp, color = goldInk())
                    }
                }
}

/** The quick-reference modal is 85% wide, at most 720 dp. */
private const val MODAL_WIDTH_FRACTION: Float = 0.85f
private val MODAL_MAX_WIDTH: androidx.compose.ui.unit.Dp = 720.dp

@Composable
fun QuickMedicalReferenceModal(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val labs = remember(context) { AccreditedMedicalData.normalLabs(context) }
    // Tablet 1.2.75: the labs dialog is wider and taller on
    // medium windows (85% width, max 720 dp) instead of the
    // narrow default dialog.
    AlertDialog(
        modifier = if (isMediumWidth()) Modifier.fillMaxWidth(MODAL_WIDTH_FRACTION).widthIn(max = MODAL_MAX_WIDTH) else Modifier,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Science, contentDescription = null, tint = brandInk())
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("القيم المخبرية المرجعية المعتمدة"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = if (isMediumWidth()) 560.dp else 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(labs) { lab ->
                    Surface(
                        color = brandInk().copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(sy.medpro.watani.data.tr(lab.analyteName), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                                Text(lab.category, fontSize = 10.sp, color = goldInk(), fontWeight = FontWeight.Bold)
                            }
                            Text(sy.medpro.watani.data.tr("المجال الطبيعي: ${lab.normalRange}"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(lab.criticalClinicalNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(shape = MaterialTheme.shapes.medium,
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) {
                Text(sy.medpro.watani.data.tr("إغلاق"))
            }
        }
    )
}
