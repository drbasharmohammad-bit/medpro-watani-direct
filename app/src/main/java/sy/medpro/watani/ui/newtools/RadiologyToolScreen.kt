@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.newtools

import android.content.Context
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolTargetDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.withIo
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * 1.2.83 — اعثر على الآفة (DESIGN radiology-tool §2/§3).
 * نموذج طلب الأشعة، عارض تكبير (قرصة حتى
 * 4× + سحب + نقرة مزدوجة)، نقرة واحدة على موضع الآفة، تشخيص
 * من 4 خيارات، كشف بالصورة المشروحة ونقرة الطالب عليها.
 *
 * مجانية للأبد (free_forever) — لا فحص تفعيل ولا عدّاد في أي
 * مسار من مسارات الأداة.
 *
 * مناطق الإصابة مثبّتة في المحتوى (x/y/r، وr كسر من عرض
 * الصورة) وتُحكم بنسبة عرض مصحّحة وحدّ أدنى 20dp، مع قفل
 * بعد إصابة أو محاولتين وتغذية قرب فورية.
 */
@Composable
fun RadiologyToolScreen(onBack: () -> Unit, onOpenMistakes: () -> Unit) {
    val context = LocalContext.current
    val theme = appToolTheme()
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf(repository.peekLocalCases(NewToolKind.RADIOLOGY).orEmpty()) }
    var syncing by remember { mutableStateOf(cases.isEmpty()) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableStateOf(0) }
    var progressTotal by remember { mutableStateOf(0) }
    var downloadComplete by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            if (cases.isEmpty()) syncing = true
            downloadComplete = false
            val result = repository.sync(NewToolKind.RADIOLOGY) { done, total ->
                progressDone = done
                progressTotal = total
            }
            val fresh = withIo { repository.listLocalCases(NewToolKind.RADIOLOGY) }
            if (!sy.medpro.watani.data.sameToolCaseIds(cases, fresh)) cases = fresh
            syncing = false
            syncError = result.error
            downloadComplete = result.failed.isEmpty() && result.error == null
        }
    }

    LaunchedEffect(Unit) {
        if (cases.isEmpty()) {
            val local = withIo { repository.listLocalCases(NewToolKind.RADIOLOGY) }
            if (local.isNotEmpty()) {
                cases = local
                syncing = false
            }
        }
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("اعثر على الآفة"), points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                cases = cases,
                tool = NewToolKind.RADIOLOGY,
                context = context,
                syncing = syncing,
                syncError = syncError,
                progressDone = progressDone,
                progressTotal = progressTotal,
                downloadComplete = downloadComplete,
                onOpen = { selected = it },
                onRetrySync = { refresh() },
                lessonsTitle = "دروس القراءة المنهجية", casesTitle = "حالات التشخيص",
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
    if (ToolsContent.isLesson(case)) {
        RadiologyLessonScreen(context = context, theme = theme, lesson = case, onBack = { selected = null })
    } else {
        RadiologyCasePlayer(context = context, theme = theme, case = case, onExit = { selected = null }, onBack = onBack, onOpenMistakes = onOpenMistakes)
    }
}

private enum class RadiologyPhase { REQUEST, VIEWER, DIAGNOSIS, REVEAL }

// Zoom / tap-marker constants (named so MagicNumber stays quiet).
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 4f
private const val TAP_MARKER_RADIUS = 26f
private const val TAP_MARKER_STROKE_WIDTH = 5f
private const val TAP_MARKER_CROSS_HALF_LENGTH = 34f

/** Tap marker drawn on the radiology image: the student's tap, its verdict, and whether the gold hit-zone hint is shown. */
internal data class TapOverlay(
    val tap: Offset?,
    val hit: Boolean?,
    val showHitZone: Boolean,
    val target: ToolTargetDto? = null,
    val locked: Boolean = false
)

/** Outcome of judging one tap against the pinned hit zone (pure — no state). */
private data class TapOutcome(
    val hit: Boolean?,
    val points: Int,
    val proximity: sy.medpro.watani.data.RadiologyProximity
)

/**
 * Mutable play state for one radiology case: tap, diagnosis, image
 * loading and score. Kept in one holder so the phase composables
 * below stay small and the player stays a thin phase dispatcher
 * (detekt LongMethod / complexity).
 */
private class RadiologyGameState(
    private val context: Context,
    private val case: ToolCaseDto,
    private val scope: CoroutineScope
) {
    private val repository = ToolsContentRepository(context)

    var tap by mutableStateOf<Offset?>(null)
    var tapAttempts by mutableStateOf(0)
    var tapHit by mutableStateOf<Boolean?>(null)
    var tapProximity by mutableStateOf(sy.medpro.watani.data.RadiologyProximity.UNPINNED)
    var tapPoints by mutableStateOf(0)
    var diagnosisPoints by mutableStateOf(0)
    var diagnosisWrong by mutableStateOf(false)
    var imageFile by mutableStateOf<File?>(null)
    var imageLoading by mutableStateOf(false)
    var imageError by mutableStateOf<String?>(null)
    var annotatedFile by mutableStateOf<File?>(null)
    var annotatedLoading by mutableStateOf(false)

    val pinned: Boolean = ToolsContent.radiologyHitZonePinned(case)
    val points: Int get() = tapPoints + diagnosisPoints
    val mistakes: Int get() = (if (tapHit == false) 1 else 0) + (if (diagnosisWrong) 1 else 0)
    val maxPoints: Int get() = case.points?.max ?: case.maxPoints ?: 0

    fun loadImage() {
        val image = case.image ?: return
        imageLoading = true
        imageError = null
        scope.launch {
            val file = repository.imageFile(image)
            imageFile = file
            imageLoading = false
            if (file == null) imageError = "الصورة غير متاحة دون اتصال — تحقق من الشبكة وحاول مجددًا"
        }
    }

    fun loadAnnotatedImage() {
        case.annotatedImage
            ?.takeIf { it.downloaded == true }
            ?.let { annotated ->
                annotatedLoading = true
                scope.launch {
                    annotatedFile = repository.imageFile(annotated)
                    annotatedLoading = false
                }
            }
    }

    val tapLocked: Boolean
        get() = pinned && sy.medpro.watani.data.RadiologyHitMath.tapLocked(tapAttempts, tapHit)

    fun judgeTap(relative: Offset, displayedWidthDp: Double) {
        if (tapLocked) return
        tap = relative
        tapAttempts++
        val verdict = sy.medpro.watani.data.RadiologyHitMath.judge(
            tapX = relative.x.toDouble(),
            tapY = relative.y.toDouble(),
            targetX = case.target?.x,
            targetY = case.target?.y,
            targetR = case.target?.r,
            imageAspect = imageAspect(case).toDouble(),
            displayedWidthDp = displayedWidthDp
        )
        tapProximity = verdict.proximity
        tapHit = if (pinned) verdict.hit else null
        if (verdict.hit) {
            tapPoints = if (tapAttempts == 1) {
                case.points?.tapFirst ?: 0
            } else {
                case.points?.tapSecond ?: 0
            }
        }
    }

    fun recordDiagnosisAnswer(correct: Boolean) {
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
    }

    fun finishReveal() {
        recordToolCompletion(context, NewToolKind.RADIOLOGY, case, points, mistakes)
    }
}

@Composable
@Suppress("LongParameterList") // six params = player wiring
private fun RadiologyCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val game = remember(case.id) { RadiologyGameState(context, case, scope) }
    var phase by remember(case.id) { mutableStateOf(RadiologyPhase.REQUEST) }

    LaunchedEffect(case.id) { game.loadImage() }

    when (phase) {
        RadiologyPhase.REQUEST -> RadiologyRequestPhase(
            theme = theme, case = case, points = game.points, onBack = onBack,
            onOpenViewer = { phase = RadiologyPhase.VIEWER }
        )
        RadiologyPhase.VIEWER -> RadiologyViewerPhase(
            theme = theme, game = game, aspect = imageAspect(case), onBack = onBack,
            onProceed = { phase = RadiologyPhase.DIAGNOSIS }
        )
        RadiologyPhase.DIAGNOSIS -> RadiologyDiagnosisPhase(
            theme = theme, case = case, game = game, onBack = onBack,
            onReveal = {
                game.finishReveal()
                phase = RadiologyPhase.REVEAL
            }
        )
        RadiologyPhase.REVEAL -> ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("الكشف"), points = game.points, onBack = onBack) {
            RadiologyReveal(
                theme = theme,
                case = case,
                game = game,
                onAnother = onExit,
                onMistakes = onOpenMistakes
            )
        }
    }
}

internal fun imageAspect(case: ToolCaseDto): Float {
    val w = case.image?.width ?: 0
    val h = case.image?.height ?: 0
    if (w > 0 && h > 0) return w.toFloat() / h.toFloat()
    return 1f
}

@Composable
private fun RadiologyRequestPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    onBack: () -> Unit,
    onOpenViewer: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("طلب أشعة"), points = points, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            PaperCard(theme = theme) {
                Column {
                    Text(text = sy.medpro.watani.data.tr("نموذج طلب أشعة"), color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    // File number only — the title IS the diagnosis (reveal only).
                    Text(text = sy.medpro.watani.data.tr("ملف رقم ${toolCaseNumber(case.number)}"), color = theme.paperText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    val request = case.request
                    if (request != null) {
                        Text(text = sy.medpro.watani.data.tr("العمر: ${request.age ?: "—"} — الجنس: ${when (request.sex) { "male" -> "ذكر"; "female" -> "أنثى"; else -> "—" }}"),
                            color = theme.paperText,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = request.story ?: "", color = theme.paperText, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        // Safe category, not the raw modality (it may name the finding).
                        Text(text = sy.medpro.watani.data.tr("نوع الفحص: ${ToolsContent.radiologyCategoryLabel(request.modality)}"), color = theme.paperText, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = sy.medpro.watani.data.tr("أين الآفة؟"), color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onOpenViewer,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = sy.medpro.watani.data.tr("افتح الصورة"), color = MaroonInk, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RadiologyViewerPhase(
    theme: NewToolTheme,
    game: RadiologyGameState,
    aspect: Float,
    onBack: () -> Unit,
    onProceed: () -> Unit
) {
    @Composable
    fun ImageSlot(modifier: Modifier) {
        if (game.imageLoading) {
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = theme.gold)
            }
        } else if (game.imageFile == null) {
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = game.imageError ?: "الصورة غير متاحة",
                        color = theme.onDark,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { game.loadImage() },
                        colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                    ) {
                        Text(text = sy.medpro.watani.data.tr("إعادة تحميل الصورة"), color = MaroonInk)
                    }
                }
            }
        } else {
            ZoomableViewer(
                theme = theme,
                file = game.imageFile!!,
                aspect = aspect,
                overlay = TapOverlay(
                    tap = game.tap, hit = game.tapHit, showHitZone = false,
                    locked = game.tapLocked
                ),
                onTap = { relative, widthDp -> game.judgeTap(relative, widthDp) }
            )
        }
    }

    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("افحص الصورة"), points = game.points, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(text = sy.medpro.watani.data.tr("انقر مرة واحدة على موضع الآفة — قرصة للتكبير، سحب للتحريك"),
                color = theme.mutedOnDark,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            ImageSlot(Modifier.fillMaxWidth().weight(1f))
            Spacer(modifier = Modifier.height(12.dp))
            TapStatusText(theme = theme, game = game)
            Spacer(modifier = Modifier.height(12.dp))
            val canProceed = game.tap != null && (!game.pinned || game.tapHit == true || game.tapAttempts >= 2)
            Button(
                onClick = onProceed,
                enabled = canProceed,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = sy.medpro.watani.data.tr("اختر التشخيص"), color = MaroonInk, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TapStatusText(theme: NewToolTheme, game: RadiologyGameState) {
    when {
        game.tap == null -> Text(text = sy.medpro.watani.data.tr("لم تنقر بعد"),
            color = theme.mutedOnDark,
            fontSize = 13.sp
        )
        game.pinned && game.tapHit == true -> Text(text = sy.medpro.watani.data.tr("أصبتَ الآفة! +${game.tapPoints}"),
            color = theme.good,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        game.pinned && game.tapHit == false && game.tapAttempts < 2 -> Text(text = sy.medpro.watani.data.tr(
                when (game.tapProximity) {
                    sy.medpro.watani.data.RadiologyProximity.VERY_CLOSE ->
                        "قريب جداً — جرّب مرة أخرى (محاولة واحدة متبقية)"
                    sy.medpro.watani.data.RadiologyProximity.CLOSE ->
                        "قريب — جرّب مرة أخرى (محاولة واحدة متبقية)"
                    else -> "ليست هنا — جرّب مرة أخرى (محاولة واحدة متبقية)"
                }
            ),
            color = theme.danger,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        game.pinned && game.tapHit == false -> Text(text = sy.medpro.watani.data.tr(
                when (game.tapProximity) {
                    sy.medpro.watani.data.RadiologyProximity.VERY_CLOSE ->
                        "قريب جداً — انتهت المحاولتان، أكمل بالتشخيص"
                    sy.medpro.watani.data.RadiologyProximity.CLOSE ->
                        "قريب — انتهت المحاولتان، أكمل بالتشخيص"
                    else -> "انتهت المحاولتان — أكمل بالتشخيص"
                }
            ),
            color = theme.mutedOnDark,
            fontSize = 13.sp
        )
        else -> Text(text = sy.medpro.watani.data.tr("نقرتك مسجلة — تُقارن بالصورة المشروحة في الكشف"),
            color = theme.gold,
            fontSize = 13.sp
        )
    }
}

@Composable
internal fun ZoomableViewer(
    theme: NewToolTheme,
    file: File,
    aspect: Float,
    overlay: TapOverlay,
    onTap: (Offset, Double) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var scale by remember(file) { mutableStateOf(1f) }
    var offset by remember(file) { mutableStateOf(Offset.Zero) }
    val bitmap = rememberDecodedImageBitmap(
        file, sy.medpro.watani.ui.ImageDecode.ENRICH_FIGURE_TARGET_WIDTH_PX
    )

    @Composable
    fun TapMarker() {
        overlay.tap?.let { marker ->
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
                    if (overlay.showHitZone) {
                        val t = overlay.target
                        if (t?.x != null && t.y != null && t.r != null) {
                            drawCircle(
                                theme.gold,
                                radius = (t.r * size.width).toFloat(),
                                center = Offset(
                                    (t.x * size.width).toFloat(),
                                    (t.y * size.height).toFloat()
                                ),
                                style = Stroke(width = TAP_MARKER_STROKE_WIDTH)
                            )
                        }
                    }
                    val center = Offset(marker.x * size.width, marker.y * size.height)
                    val color = when (overlay.hit) {
                        true -> theme.good
                        false -> theme.danger
                        null -> theme.gold
                    }
                    drawCircle(color, radius = TAP_MARKER_RADIUS, center = center, style = Stroke(width = TAP_MARKER_STROKE_WIDTH))
                    drawLine(
                        color,
                        center - Offset(TAP_MARKER_CROSS_HALF_LENGTH, 0f),
                        center + Offset(TAP_MARKER_CROSS_HALF_LENGTH, 0f),
                        strokeWidth = TAP_MARKER_STROKE_WIDTH
                    )
                    drawLine(
                        color,
                        center - Offset(0f, TAP_MARKER_CROSS_HALF_LENGTH),
                        center + Offset(0f, TAP_MARKER_CROSS_HALF_LENGTH),
                        strokeWidth = TAP_MARKER_STROKE_WIDTH
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(Color.Black)
            .pointerInput(file) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    offset = if (scale <= 1f) {
                        Offset.Zero
                    } else {
                        Offset(
                            sy.medpro.watani.data.RadiologyHitMath.clampPan(
                                offset.x + pan.x, size.width.toFloat(), scale
                            ),
                            sy.medpro.watani.data.RadiologyHitMath.clampPan(
                                offset.y + pan.y, size.height.toFloat(), scale
                            )
                        )
                    }
                }
            }
            .pointerInput(file, overlay.locked) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        if (overlay.locked) return@detectTapGestures
                        // graphicsLayer scales about the centre, so invert about the centre too.
                        val relative = Offset(
                            x = (0.5f + (tapOffset.x - size.width / 2f - offset.x) / (scale * size.width)).toFloat(),
                            y = (0.5f + (tapOffset.y - size.height / 2f - offset.y) / (scale * size.height)).toFloat()
                        )
                        if (relative.x in 0f..1f && relative.y in 0f..1f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTap(
                                relative,
                                (size.width / density.density * scale).toDouble()
                            )
                        }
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
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
            )
        }
        TapMarker()
    }
    if (overlay.showHitZone) {
        Text(text = sy.medpro.watani.data.tr("الدائرة الذهبية: موضع الآفة — ونقرتك عليها"),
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

    @Composable
    fun DiagnosisOption(index: Int, option: String) {
        val isCorrect = index == correct
        val isSelected = index == selected
        val bg = when {
            answered && isCorrect -> theme.good
            answered && isSelected -> theme.danger
            else -> theme.surfaceVariant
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

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = sy.medpro.watani.data.tr("ما التشخيص الأرجح؟"),
            color = theme.onDark,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        options.forEachIndexed { index, option ->
            DiagnosisOption(index, option)
        }
        if (answered) {
            Spacer(modifier = Modifier.height(8.dp))
            PaperCard(theme = theme) {
                Column {
                    Text(text = sy.medpro.watani.data.tr(if (selected == correct) "تشخيص صحيح ✓" else "التشخيص الصحيح:"),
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
                Text(text = sy.medpro.watani.data.tr("اكشف النتيجة"), color = MaroonInk, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RadiologyDiagnosisPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    game: RadiologyGameState,
    onBack: () -> Unit,
    onReveal: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("اختر التشخيص"), points = game.points, onBack = onBack) {
        RadiologyDiagnosis(
            theme = theme,
            case = case,
            onAnswered = { correct -> game.recordDiagnosisAnswer(correct) },
            onReveal = onReveal
        )
    }
}

@Composable
private fun RadiologyReveal(
    theme: NewToolTheme,
    case: ToolCaseDto,
    game: RadiologyGameState,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    LaunchedEffect(case.id) { game.loadAnnotatedImage() }

    @Composable
    fun RevealImage() {
        // The annotated image when present; otherwise the main
        // image with the student's tap on it (the annotated
        // image arrives with the hit-zone pinning content update).
        val fileToShow = game.annotatedFile ?: game.imageFile
        if (game.annotatedLoading) {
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
                overlay = TapOverlay(
                    tap = game.tap, hit = game.tapHit, showHitZone = true,
                    target = case.target, locked = true
                ),
                onTap = { _, _ -> }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr(if (game.annotatedFile != null) {
                    "الدائرة الذهبية: موضع الآفة — ونقرتك عليها"
                } else {
                    "الدائرة الذهبية: موضع الآفة — ونقرتك عليها"
                }),
                color = theme.mutedOnDark,
                fontSize = 12.sp
            )
        } else {
            Text(text = sy.medpro.watani.data.tr("الصورة غير متاحة دون اتصال"),
                color = theme.mutedOnDark,
                fontSize = 12.sp
            )
        }
    }

    @Composable
    fun RevealDiagnosis() {
        PaperCard(theme = theme) {
            Column {
                Text(text = sy.medpro.watani.data.tr("التشخيص الحقيقي: ${case.options?.getOrNull(case.correctIndex ?: -1).orEmpty()}"),
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = case.reveal ?: "", color = theme.paperText, fontSize = 14.sp)
                ToolsContent.partialSourceLine(case)?.let { sourceLine ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = sourceLine, color = theme.mutedOnDark, fontSize = 11.sp)
                }
            }
        }
    }

    @Composable
    fun RevealScore() {
        DarkCard(theme = theme) {
            Column {
                Text(text = sy.medpro.watani.data.tr("نقاطك: ${game.points} من ${game.maxPoints}"),
                    color = theme.gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                if (game.mistakes > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = sy.medpro.watani.data.tr("${game.mistakes} أخطاء سُجّلت في «أخطائي» للمراجعة"),
                        color = theme.mutedOnDark,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    @Composable
    fun RevealActions() {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onAnother,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = sy.medpro.watani.data.tr("حالة أخرى"), color = MaroonInk, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onMistakes,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = theme.surfaceVariant)
            ) {
                Text(text = sy.medpro.watani.data.tr("راجع أخطائي"), color = theme.onDark, fontWeight = FontWeight.Bold)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        item { RevealImage() }
        item { RevealDiagnosis() }
        item { RevealScore() }
        item { RevealActions() }
    }
}
