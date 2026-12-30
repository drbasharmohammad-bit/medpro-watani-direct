@file:Suppress("TooManyFunctions") // 1.2.114 one ECG contract
package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.data.EcgPatternDto
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/** The course home content (progress card + unit cards), extracted
 * from EcgCourseScreen in batch 5.4. */
@Composable
internal fun EcgCourseHome(
    envelope: EcgEnvelope,
    store: EcgProgressStore,
    usedSample: Boolean,
    progressTick: Int,
    onPush: (EcgDest) -> Unit
) {
    val env = envelope
    val patterns = env.patterns ?: emptyList()
    val strips = env.strips ?: emptyList()
    val methodCount = env.method?.size ?: 0
    val weak = store.weakPatternIds(patterns.mapNotNull { it.id })
    // progressTick read so returning from a unit refreshes figures.
    @Suppress("UNUSED_EXPRESSION") progressTick
    // Width read HERE, in composable context: the
    // LazyColumn content lambda is a LazyListScope
    // scope (not @Composable), so isMediumWidth()
    // cannot be called from inside it.
    val mediumWidth = isMediumWidth()
    LazyColumn(
        modifier = Modifier.widthIn(max = WidthBreakpoints.CONTENT_MAX).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (usedSample) {
            item {
                Text(sy.medpro.watani.data.tr("هذه نسخة عيّنة من المحتوى — الحزمة الكاملة تُنزَّل بالخلفية وتُبدَّل دون أن تفقد مكانك."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { EcgProgressCard(env, store, patterns, strips, weak.toSet()) }
        // 1.2.114: ثلاث مجموعات بلا حذف أي محتوى.
        item { EcgGroupHeader("تعلّم") }
        if ((env.methodLessons ?: emptyList()).isNotEmpty()) {
            item { EcgMethodCourseCard { onPush(EcgDest.METHOD_COURSE) } }
        }
        val units = ecgUnitEntries(env, store, patterns, strips)
        ecgUnitItems(units.filter { it.group == "تعلّم" }, mediumWidth, onPush)
        item { EcgGroupHeader("تدرّب") }
        ecgUnitItems(units.filter { it.group == "تدرّب" }, mediumWidth, onPush)
        item { EcgGroupHeader("أدوات وإصغاء") }
        ecgUnitItems(units.filter { it.group == "أدوات وإصغاء" }, mediumWidth, onPush)
    }
}

@Composable
internal fun EcgGroupHeader(title: String) {
    Text(
        sy.medpro.watani.data.tr(title),
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = brandInk(),
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
internal fun EcgMethodCourseCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("منهج القراءة — من الأساس إلى الاحتراف"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text(sy.medpro.watani.data.tr("دروس مرقّمة بمستويات: من أول مبادئ التخطيط إلى الحالات الثقيلة، بمصادر موثّقة وشرائط تطبيقية"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
internal fun EcgProgressCard(
    env: EcgEnvelope,
    store: EcgProgressStore,
    patterns: List<EcgPatternDto>,
    strips: List<sy.medpro.watani.data.EcgStripDto>,
    weak: Set<String>
) {
    val methodCount = env.method?.size ?: 0
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("تقدّمك بالكورس"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("منهج القراءة: ${store.methodDoneCount(methodCount)}/$methodCount خطوات • " +
                    "قراءات موجَّهة: ${store.guidedDoneCount(strips.mapNotNull { it.id })}/${strips.size} • " +
                    "أفضل لمحات: ${store.drillBestScore()}/10"),
                fontSize = 13.sp
            )
            if (weak.isNotEmpty()) {
                val names = patterns.filter { weak.contains(it.id) }
                    .mapNotNull { it.ar }.joinToString("، ")
                if (names.isNotBlank()) {
                    Text(sy.medpro.watani.data.tr("أنماط تحتاج تقوية: $names"),
                        fontSize = 12.sp,
                        color = brandInk()
                    )
                }
            }
        }
    }
}

internal fun ecgUnitEntries(
    env: EcgEnvelope,
    store: EcgProgressStore,
    patterns: List<EcgPatternDto>,
    strips: List<sy.medpro.watani.data.EcgStripDto>
): List<UnitEntry> {
    val methodCount = env.method?.size ?: 0
    return listOf(
        UnitEntry("تعلّم", "منهج القراءة", "الخطوات الخمس لقراءة أي تخطيط بثقة",
            Icons.Default.MenuBook,
            methodCount > 0 && store.methodDoneCount(methodCount) == methodCount,
            EcgDest.METHOD),
        UnitEntry("تعلّم", "مكتبة الأنماط", "${patterns.size} نمطًا بعلامات اللمحة ومعايير موثّقة بالمصادر",
            Icons.Default.Favorite, false, EcgDest.PATTERNS),
        UnitEntry("تدرّب", "القارئ الموجَّه", "اقرأ شرائط حقيقية خطوة بخطوة مع كشف تدريجي",
            Icons.Default.PlayArrow,
            strips.isNotEmpty() && store.guidedDoneCount(strips.mapNotNull { it.id }) == strips.size,
            EcgDest.GUIDED_LIST),
        UnitEntry("تدرّب", "تدريب اللمحات", "10 شرائط × 10 ثوانٍ — ويتكيّف مع أخطائك",
            Icons.Default.Speed, false, EcgDest.DRILL),
        UnitEntry("تدرّب", "بنك الشرائط الحقيقية",
            "شرائط موثّقة التشخيص متدرّجة المستوى — اقرأ وخمّن ثم راجع العلامات " +
                "(أفضل جلسة: ${store.ptbxlBestScore()})",
            Icons.Default.Favorite, false, EcgDest.PTBXL),
        UnitEntry("أدوات وإصغاء", "الفرجار والقياس", "قِس الفواصل بنفسك واحسب المعدّل وQTc",
            Icons.Default.Straighten, false, EcgDest.CALIPERS),
        UnitEntry("تعلّم", "خريطة الاتجاهات", "أي اتجاهات = أي جدار وأي شريان",
            Icons.Default.Map, store.isLeadMapDone(), EcgDest.LEAD_MAP),
        UnitEntry("أدوات وإصغاء", "الإصغاء القلبي", "مدرّب الإصغاء والأصوات القلبية (48 صوتًا)",
            Icons.Default.Hearing, false, EcgDest.AUSCULTATION),
        UnitEntry("أدوات وإصغاء", "اختبار الإصغاء", "اسمع وخمّن — أفضل نتيجة: ${store.auscQuizBestScore()}/10",
            Icons.Default.Hearing, false, EcgDest.AUSC_QUIZ)
    )
}

/** The unit cards of the course home: one column on phones, two
 * governed columns at ≥600 dp window width (tablet pass). */
internal fun LazyListScope.ecgUnitItems(
    units: List<UnitEntry>,
    mediumWidth: Boolean,
    onPush: (EcgDest) -> Unit
) {
    if (mediumWidth) {
        items(units.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { unit ->
                    Box(modifier = Modifier.weight(1f)) {
                        EcgUnitCard(
                            title = unit.title,
                            subtitle = unit.subtitle,
                            icon = unit.icon,
                            done = unit.done,
                            onClick = { onPush(unit.dest) }
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        items(units) { unit ->
            EcgUnitCard(
                title = unit.title,
                subtitle = unit.subtitle,
                icon = unit.icon,
                done = unit.done,
                onClick = { onPush(unit.dest) }
            )
        }
    }
}

/** The hooks section of the pattern detail, extracted verbatim from
 * EcgPatternDetailScreen in batch 5.4. */
internal fun LazyListScope.ecgPatternHooks(hooks: List<String>) {
    if (hooks.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("علامات اللمحة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(hooks) { hook -> Text(sy.medpro.watani.data.tr("• $hook"), fontSize = 14.sp) }
    }
}

/** The criteria section of the pattern detail, extracted verbatim
 * from EcgPatternDetailScreen in batch 5.4. */
internal fun LazyListScope.ecgPatternCriteria(criteria: List<sy.medpro.watani.data.EcgCriterionDto>) {
    if (criteria.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("المعايير"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(criteria) { criterion ->
            Column {
                Text(sy.medpro.watani.data.tr("• ${criterion.ar ?: ""}"), fontSize = 14.sp)
                criterion.source?.let {
                    Text(sy.medpro.watani.data.tr("  المصدر: $it"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The pitfalls section of the pattern detail, extracted verbatim
 * from EcgPatternDetailScreen in batch 5.4. */
internal fun LazyListScope.ecgPatternPitfalls(pitfalls: List<String>) {
    if (pitfalls.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("أخطاء شائعة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(pitfalls) { pitfall -> Text(sy.medpro.watani.data.tr("• $pitfall"), fontSize = 14.sp) }
    }
}

internal fun LazyListScope.ecgPatternActions(
    normStripExists: Boolean,
    patternStrips: List<sy.medpro.watani.data.EcgStripDto>,
    onCompare: () -> Unit,
    onGuidedStrip: (String) -> Unit
) {
    if (normStripExists && patternStrips.isNotEmpty()) {
        item {
            Button(onClick = onCompare, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CompareArrows, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text(sy.medpro.watani.data.tr("  قارن مع الطبيعي"))
            }
        }
    }
    if (patternStrips.isNotEmpty()) {
        item {
            OutlinedButton(
                onClick = { patternStrips.first().id?.let { onGuidedStrip(it) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text(sy.medpro.watani.data.tr("اقرأ شريطًا من هذا النمط بالقارئ الموجَّه")) }
        }
    }
}

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.EcgHomeContent(
    loadState: EcgLoadState,
    store: EcgProgressStore,
    navState: EcgNavState
) {
    when {
        loadState.isLoading -> CircularProgressIndicator(
            modifier = Modifier.align(Alignment.Center),
            color = MaterialTheme.colorScheme.primary
        )
        loadState.envelope == null -> Text(sy.medpro.watani.data.tr("تعذّر تحميل محتوى الكورس — تحقق من الاتصال وحاول مجددًا."),
            modifier = Modifier.align(Alignment.Center).padding(24.dp)
        )
        else -> EcgCourseHome(
            envelope = loadState.envelope!!,
            store = store,
            usedSample = loadState.usedSample,
            progressTick = navState.progressTick,
            onPush = { dest -> navState.push(dest) }
        )
    }
}
