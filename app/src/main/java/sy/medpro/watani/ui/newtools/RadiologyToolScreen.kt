package sy.medpro.watani.ui.newtools

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository

/**
 * 1.2.83 — اعثر على الآفة (DESIGN radiology-tool §2/§3).
 * غرفة قراءة داكنة: نموذج طلب الأشعة، عارض تكبير (قرصة حتى
 * 4× + سحب + نقرة مزدوجة)، نقرة واحدة على موضع الآفة، تشخيص
 * من 4 خيارات، كشف بالصورة المشروحة ونقرة الطالب عليها.
 *
 * مجانية للأبد (free_forever) — لا فحص تفعيل ولا عدّاد في أي
 * مسار من مسارات الأداة.
 *
 * صدق النقر: منطقة الإصابة (hit zone) غير مثبّتة بعد في v1.0
 * (x/y/r = null في كل الحالات — described_not_pinned). النقرة
 * تُسجَّل وتُعرض في الكشف مقابل الصورة المشروحة، لكنها **بلا
 * نقاط** حتى تُثبَّت الدائرة ويؤكدها مراجع أشعة — عندها تُقرأ
 * الإحداثيات من JSON نفسه (بلا تحديث للتطبيق) وتُحتسب النقاط
 * (أولى 20 / ثانية 10). النقاط في هذه النسخة على التشخيص فقط.
 */
@Composable
fun RadiologyToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val theme = RADIOLOGY_THEME
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf<List<ToolCaseDto>>(emptyList()) }
    var syncing by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            syncing = true
            val result = repository.sync()
            cases = repository.listLocalCases(NewToolKind.RADIOLOGY)
            syncing = false
            syncError = result.error
        }
    }

    LaunchedEffect(Unit) {
        cases = repository.listLocalCases(NewToolKind.RADIOLOGY)
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = "اعثر على الآفة", points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                title = "اعثر على الآفة",
                cases = cases,
                tool = NewToolKind.RADIOLOGY,
                context = context,
                syncing = syncing,
                syncError = syncError,
                onOpen = { selected = it },
                onRetrySync = { refresh() },
                badgeLabel = { solved ->
                    when {
                        solved == 0 -> "عين أولى"
                        solved < 10 -> "قارئ"
                        solved < 25 -> "عين الصقر"
                        else -> "طبيب أشعة"
                    }
                }
            )
        }
        return
    }
    RadiologyCasePlayer(context = context, theme = theme, case = case, onExit = { selected = null }, onBack = onBack)
}

private enum class RadiologyPhase { REQUEST, VIEWER, DIAGNOSIS, REVEAL }

@Composable
private fun RadiologyCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    val repository = remember { ToolsContentRepository(context) }
    var phase by remember(case.id) { mutableStateOf(RadiologyPhase.REQUEST) }
    var tap by remember(case.id) { mutableStateOf<Offset?>(null) }
    var tapAttempts by remember(case.id) { mutableStateOf(0) }
    var tapHit by remember(case.id) { mutableStateOf<Boolean?>(null) }
    var tapPoints by remember(case.id) { mutableStateOf(0) }
    var diagnosisPoints by remember(case.id) { mutableStateOf(0) }
    var diagnosisWrong by remember(case.id) { mutableStateOf(false) }
    var imageFile by remember(case.id) { mutableStateOf<File?>(null) }
    var imageLoading by remember(case.id) { mutableStateOf(false) }
    var imageError by remember(case.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pinned = ToolsContent.radiologyHitZonePinned(case)
    val points = tapPoints + diagnosisPoints
    val mistakes = (if (tapHit == false) 1 else 0) + (if (diagnosisWrong) 1 else 0)

    fun loadImage() {
        val image = case.image ?: return
        imageLoading = true
        scope.launch {
            val file = repository.imageFile(image)
            imageFile = file
            imageLoading = false
            if (file == null) imageError = "الصورة غير متاحة دون اتصال — تحقق من الشبكة وحاول مجددًا"
        }
    }

    LaunchedEffect(case.id) { loadImage() }

    fun judgeTap(relative: Offset) {
        tap = relative
        tapAttempts++
        val target = case.target
        if (!pinned || target == null) {
            // Hit zone not pinned yet: the tap is recorded and
            // shown at the reveal — no points until a radiologist
            // pins it (content update, no app update).
            tapHit = null
            return
        }
        val dx = relative.x - (target.x ?: 0.0)
        val dy = relative.y - (target.y ?: 0.0)
        val r = (target.r ?: 0.0) * 1.08
        val hit = dx * dx + dy * dy <= r * r
        tapHit = hit
        if (hit) {
            tapPoints = if (tapAttempts == 1) case.points?.tapFirst ?: 0 else case.points?.tapSecond ?: 0
        } else if (tapAttempts >= 2) {
            tapHit = false
        }
    }

    fun finishReveal() {
        recordToolCompletion(context, NewToolKind.RADIOLOGY, case, points, mistakes)
        phase = RadiologyPhase.REVEAL
    }

    when (phase) {
        RadiologyPhase.REQUEST -> ToolDarkScaffold(theme = theme, title = "طلب أشعة", points = points, onBack = onBack) {
            Column(modifier = Modifier.fillMaxSize()) {
                PaperCard(theme = theme) {
                    Column {
                        Text(
                            text = "نموذج طلب أشعة",
                            color = theme.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = case.title ?: "", color = theme.paperText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        val request = case.request
                        if (request != null) {
                            Text(
                                text = "العمر: ${request.age ?: "—"} — الجنس: ${if (request.sex == "male") "ذكر" else "أنثى"}",
                                color = theme.paperText,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = request.story ?: "", color = theme.paperText, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "نوع الفحص: ${request.modality ?: ""}", color = theme.paperText, fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "أين الآفة؟",
                            color = theme.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { phase = RadiologyPhase.VIEWER },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "افتح الصورة", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        RadiologyPhase.VIEWER -> ToolDarkScaffold(theme = theme, title = "افحص الصورة", points = points, onBack = onBack) {
            Column(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "انقر مرة واحدة على موضع الآفة — قرصة للتكبير، سحب للتحريك",
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (imageLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = theme.gold)
                    }
                } else if (imageFile == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = imageError ?: "الصورة غير متاحة",
                                color = theme.onDark,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { loadImage() },
                                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                            ) {
                                Text(text = "إعادة تحميل الصورة", color = Color.Black)
                            }
                        }
                    }
                } else {
                    ZoomableViewer(
                        theme = theme,
                        file = imageFile!!,
                        aspect = imageAspect(case),
                        tap = tap,
                        tapHit = tapHit,
                        showHitZone = false,
                        onTap = { relative -> judgeTap(relative) }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    tap == null -> Text(
                        text = "لم تنقر بعد",
                        color = theme.mutedOnDark,
                        fontSize = 13.sp
                    )
                    pinned && tapHit == true -> Text(
                        text = "أصبتَ الآفة! +$tapPoints",
                        color = theme.good,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    pinned && tapHit == false && tapAttempts < 2 -> Text(
                        text = "ليست هنا — جرّب مرة أخرى (محاولة واحدة متبقية)",
                        color = theme.danger,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    pinned && tapHit == false -> Text(
                        text = "انتهت المحاولتان — أكمل بالتشخيص",
                        color = theme.mutedOnDark,
                        fontSize = 13.sp
                    )
                    else -> Text(
                        text = "نقرتك مسجلة — تُقارن بالصورة المشروحة في الكشف",
                        color = theme.gold,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                val canProceed = tap != null && (!pinned || tapHit == true || tapAttempts >= 2)
                Button(
                    onClick = { phase = RadiologyPhase.DIAGNOSIS },
                    enabled = canProceed,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "اختر التشخيص", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        RadiologyPhase.DIAGNOSIS -> ToolDarkScaffold(theme = theme, title = "اختر التشخيص", points = points, onBack = onBack) {
            RadiologyDiagnosis(
                theme = theme,
                case = case,
                onAnswered = { correct ->
                    if (correct) {
                        diagnosisPoints = case.points?.diagnosis ?: 0
                    } else {
                        diagnosisWrong = true
                        recordToolMistake(
                            context, NewToolKind.RADIOLOGY, case,
                            stem = case.title ?: "",
                            options = case.options.orEmpty(),
                            correctIndex = case.correctIndex ?: -1,
                            why = case.why ?: ""
                        )
                    }
                },
                onReveal = { finishReveal() }
            )
        }
        RadiologyPhase.REVEAL -> ToolDarkScaffold(theme = theme, title = "الكشف", points = points, onBack = onBack) {
            RadiologyReveal(
                theme = theme,
                case = case,
                mainImageFile = imageFile,
                tap = tap,
                tapHit = tapHit,
                pointsEarned = points,
                mistakes = mistakes,
                onAnother = onExit,
                onMistakes = { onBack() }
            )
        }
    }
}

private fun imageAspect(case: ToolCaseDto): Float {
    val w = case.image?.width ?: 0
    val h = case.image?.height ?: 0
    if (w > 0 && h > 0) return w.toFloat() / h.toFloat()
    return 1f
}

@Composable
private fun ZoomableViewer(
    theme: NewToolTheme,
    file: File,
    aspect: Float,
    tap: Offset?,
    tapHit: Boolean?,
    showHitZone: Boolean,
    onTap: (Offset) -> Unit
) {
    var scale by remember(file) { mutableStateOf(1f) }
    var offset by remember(file) { mutableStateOf(Offset.Zero) }
    val bitmap = remember(file) {
        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(Color.Black)
            .pointerInput(file) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 4f)
                    offset = if (scale <= 1f) Offset.Zero else offset + pan
                }
            }
            .pointerInput(file) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2f
                        if (scale <= 1f) offset = Offset.Zero
                    },
                    onTap = { tapOffset ->
                        val relative = Offset(
                            x = ((tapOffset.x - offset.x) / scale / size.width).toFloat(),
                            y = ((tapOffset.y - offset.y) / scale / size.height).toFloat()
                        )
                        if (relative.x in 0f..1f && relative.y in 0f..1f) onTap(relative)
                    }
                )
            }
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
        tap?.let { marker ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            ) {
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(marker.x * size.width, marker.y * size.height)
                    val color = when (tapHit) {
                        true -> Color(0xFF43A047)
                        false -> Color(0xFFD32F2F)
                        null -> theme.gold
                    }
                    drawCircle(color, radius = 26f, center = center, style = Stroke(width = 5f))
                    drawLine(color, center - Offset(34f, 0f), center + Offset(34f, 0f), strokeWidth = 5f)
                    drawLine(color, center - Offset(0f, 34f), center + Offset(0f, 34f), strokeWidth = 5f)
                }
            }
        }
    }
    if (showHitZone) {
        Text(
            text = "الدائرة الذهبية: موضع الآفة في الصورة المشروحة",
            color = theme.mutedOnDark,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun RadiologyDiagnosis(
    theme: NewToolTheme,
    case: ToolCaseDto,
    onAnswered: (Boolean) -> Unit,
    onReveal: () -> Unit
) {
    val options = case.options.orEmpty()
    val correct = case.correctIndex ?: -1
    var selected by remember(case.id) { mutableStateOf<Int?>(null) }
    val answered = selected != null
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "ما التشخيص الأرجح؟",
            color = theme.onDark,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        options.forEachIndexed { index, option ->
            val isCorrect = index == correct
            val isSelected = index == selected
            val bg = when {
                answered && isCorrect -> theme.good
                answered && isSelected -> theme.danger
                else -> Color(0xFF2E2E3A)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(bg, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable(enabled = !answered) {
                        selected = index
                        onAnswered(index == correct)
                    }
                    .padding(14.dp)
            ) {
                Text(text = option, color = theme.onDark, fontSize = 14.sp)
            }
        }
        if (answered) {
            Spacer(modifier = Modifier.height(8.dp))
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = if (selected == correct) "تشخيص صحيح ✓" else "التشخيص الصحيح:",
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = case.why ?: "", color = theme.paperText, fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onReveal,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "اكشف النتيجة", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RadiologyReveal(
    theme: NewToolTheme,
    case: ToolCaseDto,
    mainImageFile: File?,
    tap: Offset?,
    tapHit: Boolean?,
    pointsEarned: Int,
    mistakes: Int,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { ToolsContentRepository(context) }
    var annotatedFile by remember(case.id) { mutableStateOf<File?>(null) }
    var annotatedLoading by remember(case.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(case.id) {
        val annotated = case.annotatedImage
        if (annotated != null && annotated.downloaded == true) {
            annotatedLoading = true
            annotatedFile = repository.imageFile(annotated)
            annotatedLoading = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        item {
            // The annotated image when present; otherwise the main
            // image with the student's tap on it (the annotated
            // image arrives with the hit-zone pinning content update).
            val fileToShow = annotatedFile ?: mainImageFile
            if (annotatedLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = theme.gold)
                }
            } else if (fileToShow != null) {
                ZoomableViewer(
                    theme = theme,
                    file = fileToShow,
                    aspect = imageAspect(case),
                    tap = tap,
                    tapHit = tapHit,
                    showHitZone = annotatedFile != null,
                    onTap = {}
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (annotatedFile != null) {
                        "الصورة المشروحة من المصدر — ونقرتك عليها"
                    } else {
                        "صورتك ونقرتك عليها — الصورة المشروحة تُضاف مع تثبيت مناطق الإصابة"
                    },
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
            } else {
                Text(
                    text = "الصورة غير متاحة دون اتصال",
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
            }
        }
        item {
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = "التشخيص الحقيقي: ${case.options?.getOrNull(case.correctIndex ?: -1) ?: ""}",
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = case.reveal ?: "", color = theme.paperText, fontSize = 14.sp)
                    if (!case.attribution.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(text = case.attribution, color = Color(0xFF777777), fontSize = 11.sp)
                    }
                    if (!case.revealUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                        Text(
                            text = "اقرأ الحالة الأصلية في Radiopaedia",
                            color = theme.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { uriHandler.openUri(case.revealUrl) }
                        )
                    }
                }
            }
        }
        item {
            DarkCard(theme = theme) {
                Column {
                    Text(
                        text = "نقاطك: $pointsEarned من ${case.maxPoints ?: 40}",
                        color = theme.gold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    if (mistakes > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$mistakes أخطاء سُجّلت في «أخطائي» للمراجعة",
                            color = theme.mutedOnDark,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAnother,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "حالة أخرى", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onMistakes,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E3A))
                ) {
                    Text(text = "راجع أخطائي", color = theme.onDark, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
