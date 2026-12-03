package sy.medpro.watani.ui.osce

import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import sy.medpro.watani.data.OsceEnvelope
import sy.medpro.watani.data.OsceStation
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

import androidx.compose.ui.platform.LocalContext
import sy.medpro.watani.data.WataniRepository

private const val DEFAULT_STATION_SECONDS = 300
private const val SECONDS_PER_MINUTE = 60
private const val TICK_MILLIS = 1000L
private const val PERCENT_FACTOR = 100

@Composable
// Catch convention: T17 documented keep — same visible-error reload pattern as T9.
@Suppress("TooGenericExceptionCaught")
fun OsceStationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var stations by remember { mutableStateOf<List<OsceStation>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedStation by remember { mutableStateOf<OsceStation?>(null) }
    var activeExamMode by remember { mutableStateOf(false) }

    // بوابة الأدوات (1.2.54): بدء محطة OSCE (فتحها) = استخدام واحد.
    LaunchedEffect(selectedStation) {
        if (selectedStation != null) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "osce")
        }
    }
    // Build 1.2.6: the procedures wing (osce_procedures.json checklists
    // + ordering trainer) lives inside this section behind its own
    // entry card — it has its own scaffold and loading flow.
    var showProcedures by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    // Disk-only reload (F6): reads the installed pack, silently
    // refreshes it if stale, and settles the screen state. NEVER
    // starts a download — a reload that did would loop on the
    // manager's completion signal.
    suspend fun reloadOsce() {
        isLoading = true
        errorMessage = null
        try {
            val repo = WataniRepository(context)
            var env = repo.getOsceEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("osce.json")) {
                env = repo.getOsceEnvelope() ?: env
            }
            if (env != null && !env.stations.isNullOrEmpty()) {
                stations = env.stations!!
            } else {
                errorMessage = "تعذر تحميل محطات الـ OSCE. يرجى التحقق من اتصال الإنترنت وإعادة المحاولة."
            }
        } catch (e: Exception) {
            errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
        } finally {
            isLoading = false
        }
    }

    // Entry point (cache audit fix F6, 1.2.45): with no pack on
    // disk, the first download is handed to the process-level
    // PackDownloadManager and the screen stays in its loading
    // state — leaving the screen no longer kills the transfer,
    // and the observers below reload from disk when it lands.
    suspend fun loadOsce() {
        val repo = WataniRepository(context)
        if (repo.getOsceEnvelope() == null) {
            isLoading = true
            errorMessage = null
            PackDownloadManager.startDownload(context, "osce.json")
        } else {
            reloadOsce()
        }
    }

    LaunchedEffect(Unit) {
        loadOsce()
    }

    // F6: the manager announces the pack's fate — completion
    // reloads from disk; failure also reloads, which settles the
    // screen with its error text (the retry calls loadOsce again).
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["osce.json"]) {
        if (stations.isEmpty() && (packState.completedRuns["osce.json"] ?: 0) > 0) {
            reloadOsce()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("osce.json" in packState.failed && "osce.json" !in packState.downloading &&
            stations.isEmpty()
        ) {
            reloadOsce()
        }
    }

    // Back-navigation fix (1.2.22): ONE stepping lambda for both
    // back paths. The scaffold's top-bar back already stepped
    // (exam mode → station detail → list → exit), but the system
    // BackHandler exited the whole section in one press — the two
    // buttons disagreed. The procedures wing composes its own
    // BackHandler later and keeps precedence while it is shown.
    val stepBack: () -> Unit = {
        if (activeExamMode) {
            activeExamMode = false
        } else if (selectedStation != null) {
            selectedStation = null
        } else {
            onBack()
        }
    }
    BackHandler { stepBack() }

    if (showProcedures) {
        ProceduresWingScreen(onBack = { showProcedures = false })
        return
    }

    DrawerScreenScaffold(
        title = "محطات الامتحان السريري المنهجي (OSCE Stations)",
        onBack = stepBack
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            if (isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = brandInk())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("جاري تحميل محطات الـ OSCE...", fontWeight = FontWeight.Bold, color = brandInk())
                }
            } else if (errorMessage != null || stations.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("تعذر تحميل محطات الامتحان السريري", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: "حدث خطأ أثناء تحميل محطات الـ OSCE. يرجى إعادة المحاولة.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(shape = MaterialTheme.shapes.medium,
                        onClick = { coroutineScope.launch { loadOsce() } },
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعادة المحاولة", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
            val currentStation = selectedStation
            if (activeExamMode && currentStation != null) {
                OsceExamRunnerScreen(
                    station = currentStation,
                    onFinish = { activeExamMode = false },
                    onExit = { activeExamMode = false; selectedStation = null }
                )
            } else if (currentStation != null) {
                OsceStationDetailScreen(
                    station = currentStation,
                    onStartExam = { activeExamMode = true },
                    onBack = { selectedStation = null }
                )
            } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            // Build 1.2.6: «الإجراءات» entry — opens the
                            // procedures wing (sourced checklists +
                            // step-ordering trainer).
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showProcedures = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.15f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Checklist, contentDescription = null, tint = Color.White)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("الإجراءات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            "إجراءات عملية بقوائم فحص موثّقة المصدر + تدرّب على ترتيب الخطوات",
                                            color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
                                        )
                                    }
                                    Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color.White)
                                }
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("محطات الامتحان السريري العملي (OSCE)", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "محطات تقييم سريري معيارية تغطي مهارات الفحص، التواصل، قراءة الاستقصاءات، " +
                                            "وإعطاء خطة التدبير الإسعافي.",
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        items(stations, key = { it.id ?: it.title ?: "" }) { station ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                border = BorderStroke(1.dp, lineColor()),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedStation = station }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = brandInk().copy(alpha = 0.1f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.MedicalServices, contentDescription = null, tint = brandInk())
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            "التخصص: ${station.specialty ?: "عام"} • المدة: " +
                                                "${(station.durationSec ?: DEFAULT_STATION_SECONDS) / SECONDS_PER_MINUTE} دقائق",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                    Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = brandInk())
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
private fun OsceStationDetailScreen(
    station: OsceStation,
    onStartExam: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowForward, contentDescription = "رجوع")
                }
                Text(station.specialty ?: "", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            Text(
                "المدة الزمنية للمحطة: ${(station.durationSec ?: DEFAULT_STATION_SECONDS) / SECONDS_PER_MINUTE} دقائق",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("السيناريو السريري (Clinical Scenario):", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(station.scenario ?: "", fontSize = 14.sp, lineHeight = 22.sp)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("تعليمات الطبيب المرشح (Candidate Instructions):", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(station.instructions ?: "", fontSize = 14.sp, lineHeight = 22.sp)
                }
            }
        }

        if (!station.tasks.isNullOrEmpty()) {
            item {
                Text("المطلوب منك تنفيذه في هذه المحطة:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            }
            items(station.tasks!!) { task ->
                Surface(
                    color = brandInk().copy(alpha = 0.06f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(task, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onStartExam,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("بدء وضع الامتحان الفعلي مع مؤقت المحطة", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun OsceExamRunnerScreen(
    station: OsceStation,
    onFinish: () -> Unit,
    onExit: () -> Unit
) {
    var timeLeft by remember { mutableIntStateOf(station.durationSec ?: DEFAULT_STATION_SECONDS) }
    var checkedItems by remember { mutableStateOf(setOf<Int>()) }
    var submitted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (timeLeft > 0 && !submitted) {
            delay(TICK_MILLIS)
            timeLeft--
        }
    }

    val checklist = station.checklist ?: emptyList()
    val totalPoints = checklist.sumOf { it.points ?: 1 }
    val earnedPoints = checklist.indices.filter { checkedItems.contains(it) }.sumOf { checklist[it].points ?: 1 }
    val scorePercent = if (totalPoints > 0) (earnedPoints * PERCENT_FACTOR) / totalPoints else 0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk(), modifier = Modifier.weight(1f))
                Surface(
                    color = if (timeLeft < 30) ErrorRed else MaroonPrimary,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    val mins = timeLeft / SECONDS_PER_MINUTE
                    val secs = timeLeft % SECONDS_PER_MINUTE
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        }

        if (!submitted) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("تعليمات الفاحص والتقييم المعياري:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(station.instructions ?: "", fontSize = 12.sp)
                    }
                }
            }

            if (checklist.isNotEmpty()) {
                item {
                    Text("بنود قائمة الفحص والإنجاز (Examiner Checklist):", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                }
                items(checklist.size) { idx ->
                    val checkItem = checklist[idx]
                    val isChecked = checkedItems.contains(idx)
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isChecked) successInk().copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isChecked) successInk() else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                checkedItems = if (isChecked) checkedItems - idx else checkedItems + idx
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = {
                                    checkedItems = if (isChecked) checkedItems - idx else checkedItems + idx
                                },
                                colors = CheckboxDefaults.colors(checkedColor = MaroonPrimary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = checkItem.item ?: "",
                                modifier = Modifier.weight(1f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Surface(
                                color = brandInk().copy(alpha = 0.1f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "+${checkItem.points ?: 1} درجات",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = brandInk(),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { submitted = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Default.DoneAll, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("إنهاء المحطة وإصدار تقرير الأداء", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("نتيجة أداء محطة الـ OSCE", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$scorePercent%",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 42.sp
                        )
                        Text(
                            text = "الدرجة المكتسبة: $earnedPoints من أصل $totalPoints نقطة",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp
                        )
                    }
                }
            }

            if (!station.keyPoints.isNullOrEmpty()) {
                item {
                    Text("النقاط الحرجة المفصلية (Key Performance Points):", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                }
                items(station.keyPoints!!) { kp ->
                    Surface(
                        color = brandInk().copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = goldInk(), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(kp, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            if (!station.learningPoints.isNullOrEmpty()) {
                item {
                    Text("الدروس المستفادة ونقاط التعلم الطبية:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                }
                items(station.learningPoints!!) { lp ->
                    Surface(
                        color = successInk().copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = successInk(), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(lp, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium) {
                    Text("العودة لقائمة محطات OSCE", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}
