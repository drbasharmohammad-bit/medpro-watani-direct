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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.data.EcgPatternDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.clinical.AuscultationTrainerScreen
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.theme.brandInk

internal data class UnitEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val done: Boolean,
    val dest: EcgDest
)

/** Internal destinations of the ECG course (single-activity, no nav graph). */
internal enum class EcgDest {
    HOME, METHOD, METHOD_COURSE, PATTERNS, PATTERN_DETAIL, COMPARE, GUIDED_LIST, GUIDED,
    DRILL, LEAD_MAP, CALIPERS, AUSCULTATION, AUSC_QUIZ
}

/** One entry of the course's internal back stack (1.2.22): the
 * destination plus the selections it was opened with, so popping
 * restores the exact previous screen. */
internal data class EcgNavEntry(
    val dest: EcgDest,
    val patternId: String? = null,
    val stripId: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EcgSubScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack) {
                SlimBarTitle(title)
            }
        }
    ) { padding ->
        // Tablet pass (1.2.5): every ECG sub-screen centers its content
        // under a governed max width instead of stretching blindly on
        // wide windows; below the cap (all phones) nothing changes.
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(modifier = Modifier.fillMaxSize().widthIn(max = WidthBreakpoints.CONTENT_MAX)) {
                content()
            }
        }
    }
}

@Composable
internal fun EcgUnitCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    done: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = brandInk())
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (done) {
                Icon(Icons.Default.CheckCircle, contentDescription = "مكتمل", tint = brandInk())
            }
        }
    }
}

/**
 * Course home of the cardiology mini-course (build 1.2.4), the new
 * target of the «القلب والإصغاء» entry. Content loads exactly like
 * the auscultation pack: downloaded ecg.json section file first, then
 * the PackDownloadManager-owned first download (1.2.45, cache audit
 * fix F6), then the bundled sample pack as a last resort so the
 * course is never a dead screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcgCourseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val store = remember { EcgProgressStore(context) }
    val loadState = remember { EcgLoadState() }
    val navState = remember { EcgNavState() }
    val navTop = navState.top

    EcgStripUsageEffect(navTop.stripId, context)

    EcgLoadEffects(loadState, repo, context)

    val stepBack: () -> Unit = { navState.stepBack(onBack) }
    androidx.activity.compose.BackHandler { stepBack() }

    if (
        EcgDestDispatchA(navState, loadState.envelope, store, stepBack) ||
        EcgDestDispatchA2(navState, loadState.envelope, store, stepBack) ||
        EcgDestDispatchB(navState, loadState.envelope, store, stepBack)
    ) {
        return
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack) {
                SlimBarTitle("كورس القلب المصغّر")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            EcgHomeContent(loadState, store, navState)
        }
    }
}

/** First half of the destination dispatch (batch 5.4): true when the
 * destination owned the window and the host must return. */
@Composable
private fun EcgDestDispatchA(
    navState: EcgNavState,
    envelope: EcgEnvelope?,
    store: EcgProgressStore,
    stepBack: () -> Unit
): Boolean {
    val navTop = navState.top
    var handled = true
    when (navTop.dest) {
        EcgDest.METHOD -> EcgMethodScreen(envelope, store, onBack = stepBack)
        EcgDest.METHOD_COURSE -> MethodCourseScreen(
            envelope = envelope,
            store = store,
            onOpenStrip = { stripId -> navState.push(EcgDest.GUIDED, stripId = stripId) },
            onBack = stepBack
        )
        EcgDest.PATTERNS -> EcgPatternsScreen(
            envelope,
            onOpenPattern = { id -> navState.push(EcgDest.PATTERN_DETAIL, patternId = id) },
            onBack = stepBack
        )
        EcgDest.PATTERN_DETAIL -> {
            val pattern = envelope?.patterns?.firstOrNull { it.id == navTop.patternId }
            if (pattern != null) {
                EcgPatternDetailScreen(
                    envelope = envelope,
                    pattern = pattern,
                    store = store,
                    onCompare = { navState.push(EcgDest.COMPARE) },
                    onGuidedStrip = { stripId -> navState.push(EcgDest.GUIDED, stripId = stripId) },
                    onBack = stepBack
                )
            } else {
                handled = false
            }
        }
        else -> handled = false
    }
    return handled
}

/** Middle of the destination dispatch (batch 5.4). */
@Composable
private fun EcgDestDispatchA2(
    navState: EcgNavState,
    envelope: EcgEnvelope?,
    store: EcgProgressStore,
    stepBack: () -> Unit
): Boolean {
    val navTop = navState.top
    var handled = true
    when (navTop.dest) {
        EcgDest.COMPARE -> {
            val pattern = envelope?.patterns?.firstOrNull { it.id == navTop.patternId }
            if (envelope != null && pattern != null) {
                CompareScreen(envelope = envelope, pattern = pattern, onBack = stepBack)
            } else {
                handled = false
            }
        }
        EcgDest.GUIDED_LIST -> EcgGuidedListScreen(
            envelope = envelope,
            store = store,
            onOpenStrip = { stripId -> navState.push(EcgDest.GUIDED, stripId = stripId) },
            onBack = stepBack
        )
        EcgDest.GUIDED -> {
            val strip = envelope?.strips?.firstOrNull { it.id == navTop.stripId }
            if (envelope != null && strip != null) {
                GuidedReaderScreen(
                    envelope = envelope,
                    strip = strip,
                    store = store,
                    onBack = stepBack
                )
            } else {
                handled = false
            }
        }
        else -> handled = false
    }
    return handled
}

/** Second half of the destination dispatch (batch 5.4). */
@Composable
private fun EcgDestDispatchB(
    navState: EcgNavState,
    envelope: EcgEnvelope?,
    store: EcgProgressStore,
    stepBack: () -> Unit
): Boolean {
    var handled = true
    when (navState.top.dest) {
        EcgDest.DRILL -> {
            if (envelope != null) {
                FlashDrillScreen(
                    envelope = envelope,
                    store = store,
                    onOpenPattern = { id -> navState.push(EcgDest.PATTERN_DETAIL, patternId = id) },
                    onBack = stepBack
                )
            } else {
                handled = false
            }
        }
        EcgDest.LEAD_MAP -> {
            if (envelope != null) {
                LeadMapScreen(envelope = envelope, store = store, onBack = stepBack)
            } else {
                handled = false
            }
        }
        EcgDest.CALIPERS -> {
            if (envelope != null) {
                CaliperScreen(envelope = envelope, onBack = stepBack)
            } else {
                handled = false
            }
        }
        EcgDest.AUSCULTATION -> AuscultationTrainerScreen(onBack = stepBack)
        EcgDest.AUSC_QUIZ -> AuscultationQuizScreen(store = store, onBack = stepBack)
        else -> handled = false
    }
    return handled
}

@Composable
private fun EcgMethodScreen(envelope: EcgEnvelope?, store: EcgProgressStore, onBack: () -> Unit) {
    val steps = (envelope?.method ?: emptyList()).sortedBy { it.step ?: Int.MAX_VALUE }
    var tick by remember { mutableStateOf(0) }
    EcgSubScaffold(title = "منهج القراءة", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(steps) { step ->
                val num = step.step ?: 0
                @Suppress("UNUSED_EXPRESSION") tick
                val done = num > 0 && store.isMethodStepDone(num)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "الخطوة $num: ${step.title ?: ""}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (done) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "مكتملة", tint = brandInk())
                            }
                        }
                        step.ar?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, fontSize = 14.sp)
                        }
                        step.source?.let {
                            Spacer(Modifier.height(6.dp))
                            Text("المصدر: $it", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (num > 0 && !done) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = {
                                store.markMethodStepDone(num)
                                tick++
                            }) { Text("أتممت هذه الخطوة") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EcgPatternsScreen(
    envelope: EcgEnvelope?,
    onOpenPattern: (String) -> Unit,
    onBack: () -> Unit
) {
    val patterns = envelope?.patterns ?: emptyList()
    val grouped = patterns.groupBy { it.category ?: "أنماط" }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val expandedWidth = isExpandedWidth()
    EcgSubScaffold(title = "مكتبة الأنماط", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            grouped.forEach { (category, list) ->
                item {
                    Text(
                        category,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk(),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                // Tablet 1.2.75: two pattern cards per row at ≥840 dp.
                if (expandedWidth) {
                    val rows = list.chunked(2)
                    items(rows, key = { it.first().id ?: it.first().ar ?: "" }) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { pattern ->
                                Box(modifier = Modifier.weight(1f)) {
                                    EcgPatternCard(pattern = pattern, onOpenPattern = onOpenPattern)
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    items(list) { pattern ->
                        EcgPatternCard(pattern = pattern, onOpenPattern = onOpenPattern)
                    }
                }
            }
        }
    }
}

@Composable
private fun EcgPatternCard(pattern: EcgPatternDto, onOpenPattern: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable {
            pattern.id?.let { onOpenPattern(it) }
        },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pattern.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    listOfNotNull(pattern.en, pattern.level?.let { "مستوى $it" }).joinToString(" • "),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.Favorite, contentDescription = null, tint = brandInk())
        }
    }
}

@Composable
private fun EcgPatternDetailScreen(
    envelope: EcgEnvelope?,
    pattern: EcgPatternDto,
    store: EcgProgressStore,
    onCompare: () -> Unit,
    onGuidedStrip: (String) -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(pattern.id) { pattern.id?.let { store.markPatternSeen(it) } }
    val patternStrips = (envelope?.strips ?: emptyList()).filter { it.patternId == pattern.id }
    val normStripExists = (envelope?.strips ?: emptyList()).any { strip ->
        val p = envelope?.patterns?.firstOrNull { it.id == strip.patternId }
        p?.en?.equals("NORM", ignoreCase = true) == true || p?.id?.equals("norm", ignoreCase = true) == true
    }
    EcgSubScaffold(title = pattern.ar ?: "نمط", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    listOfNotNull(pattern.en, pattern.category).joinToString(" • "),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ecgPatternHooks(pattern.hooks ?: emptyList())
            ecgPatternCriteria(pattern.criteria ?: emptyList())
            ecgPatternPitfalls(pattern.pitfalls ?: emptyList())
            pattern.sourceLine?.let { line ->
                item {
                    Text("مرجع النمط: $line", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ecgPatternActions(normStripExists, patternStrips, onCompare, onGuidedStrip)
        }
    }
}

@Composable
private fun EcgGuidedListScreen(
    envelope: EcgEnvelope?,
    store: EcgProgressStore,
    onOpenStrip: (String) -> Unit,
    onBack: () -> Unit
) {
    val strips = envelope?.strips ?: emptyList()
    val patternsById = (envelope?.patterns ?: emptyList()).associateBy { it.id }
    EcgSubScaffold(title = "القارئ الموجَّه", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(strips) { strip ->
                val pattern = patternsById[strip.patternId]
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        strip.id?.let { onOpenStrip(it) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                pattern?.ar ?: "شريط تدريبي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                listOfNotNull(
                                    strip.age?.let { "العمر $it" },
                                    strip.sex,
                                    strip.hr?.let { "النبض $it" }
                                ).joinToString(" • "),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (strip.id != null && store.isGuidedDone(strip.id)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "مقروء", tint = brandInk())
                        }
                    }
                }
            }
        }
    }
}
