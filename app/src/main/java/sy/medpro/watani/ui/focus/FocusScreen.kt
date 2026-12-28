@file:Suppress("LongParameterList", "LongMethod", "TooManyFunctions", "MagicNumber")

package sy.medpro.watani.ui.focus

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FocusEvent
import sy.medpro.watani.data.FocusMode
import sy.medpro.watani.data.FocusPhase
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.FocusTimerState
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.wataniDarkTheme

private const val SECONDS_PER_MINUTE = 60
private const val FOCUS_STEP_MINUTES = 5

/** المواد الـ27 الرسمية لوسم جلسة التركيز (نفس أسماء بنوك الأسئلة). */
val FOCUS_SUBJECTS: List<String> = listOf(
    "الأذنية", "الأطفال 1", "الأطفال 2", "التوليد", "الجراحة البولية",
    "الجراحة التجميلية", "الجراحة العامة", "الجراحة العصبية", "الجراحة العظمية",
    "الجلدية", "الخمجية", "الدموية", "الرثوية", "الصدرية", "الطب النفسي",
    "العصبية", "العينية", "الغدية والسكري", "القلبية", "الكلية والشوارد",
    "النسائية", "الهضمية والكبد", "جراحة الأطفال", "جراحة الأورام",
    "جراحة الأوعية", "جراحة الصدر", "جراحة القلب"
)

private val MOTIVATION_LINES = listOf(
    "جلسة أُنجزت — خطوة ثابتة نحو هدفك.",
    "أحسنت. الاستمرارية الهادئة أهم من الكمال.",
    "كل جلسة تركيز تقرّبك من يوم الامتحان بثقة أكبر.",
    "تركيزك اليوم هو ما سيتذكره الغد. واصل.",
    "جلسة بعد جلسة تُبنى الجاهزية الحقيقية."
)

/** قطر حلقة العدّ بالوضع العمودي، وسقفها بالوضع الأفقي. */
private const val FOCUS_RING_MAX_DP = 248

/** أصغر قطر تبقى معه الحلقة وأرقامها مقروءة بالوضع الأفقي الضيّق. */
private const val FOCUS_RING_MIN_DP = 132

/** حجم أرقام العدّ عند القطر الأقصى؛ يتدرّج مع القطر الفعلي. */
private const val FOCUS_DIGITS_MAX_SP = 56f

/** ما يُحجز من ارتفاع اللوحة اليسرى فوق الحلقة لعنوان المرحلة والمادة. */
private const val FOCUS_RING_HEADER_RESERVE_DP = 76

/** وزن لوحة التحكّم الأفقية مقابل لوحة الحلقة (أوسع قليلًا لأزرارها). */
internal const val FOCUS_CONTROLS_PANE_WEIGHT = 1.15f

/**
 * شاشة التركيز (ترقية 1.2.23 لمؤقت البومودورو القائم، وإعادة بناء
 * 1.2.46 البصرية والتخطيطية).
 *
 * الهوية: سطح عاجي من نظام Premium كباقي شاشات التطبيق — العنابي
 * للترويسة والأزرار فقط، والذهبي العتيق لحلقة التقدم ولمسات
 * الأرقام، بلا غمر لوني لكامل الشاشة (كانت الشاشة قبل 1.2.46
 * متدرّجة عنابية مشبعة على كاملها فكسرت تناسق الهوية). التخطيط
 * يتكيّف مع الاتجاه: عمودي مألوف بالطول، وبالعرض لوحتان — حلقة
 * العدّ بحجم يلائم الارتفاع المتاح فتُرى كاملة دائمًا، ولوحة
 * تحكّم قابلة للتمرير بجانبها، فلا يختفي شيء تحت الشريط السفلي
 * العائم ولا يُقصّ المحتوى (بلاغ الجهاز 23 نوفمبر 21:31).
 * كل منطق العدّ في FocusTimerEngine — ممنوع عدّ محلي هنا.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { FocusTimerEngine.init(context) }
    val state by FocusTimerEngine.state.collectAsStateWithLifecycle()

    var selectedSubject by remember { mutableStateOf(state.subject) }
    var sectionText by remember { mutableStateOf(state.section ?: "") }
    LaunchedEffect(state.subject) {
        if (selectedSubject == null) selectedSubject = state.subject
    }
    var showMotivation by remember { mutableStateOf(false) }
    LaunchedEffect(state.lastEventAt) {
        if (state.lastEvent == FocusEvent.FOCUS_DONE && state.lastEventAt > 0L) {
            showMotivation = true
        }
    }

    // إبقاء الشاشة مضيئة أثناء جلسة جارية حين فعّلها الطالب.
    val view = LocalView.current
    val keepOn = state.keepScreenOn && state.isRunning
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    val phaseProgress = if (state.phaseTotalSec > 0) {
        1f - (state.timeLeftSec.toFloat() / state.phaseTotalSec.toFloat())
    } else 0f
    val isBreak = state.phase == FocusPhase.BREAK
    val motivationVisible = showMotivation && state.lastEvent == FocusEvent.FOCUS_DONE

    val visuals = FocusVisuals(
        isBreak = isBreak,
        progress = phaseProgress,
        motivationVisible = motivationVisible,
        ringSize = FOCUS_RING_MAX_DP.dp
    )
    val callbacks = FocusScreenCallbacks(
        onSubjectSelected = { selectedSubject = it },
        sectionText = sectionText,
        onSectionChange = { sectionText = it },
        onStart = {
            showMotivation = false
            FocusTimerEngine.startSession(context, selectedSubject, sectionText)
        }
    )

    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Tablet 1.2.75: the two-pane layout is chosen by WIDTH
        // (≥840 dp) in either orientation, not by orientation
        // alone — a portrait tablet gets the side-by-side panes
        // too. A short landscape window keeps the two-pane layout
        // as before (the ring would not fit stacked in 360 dp of
        // height), so the old orientation case survives as a
        // fallback, not as the rule.
        val twoPanes = maxWidth >= 840.dp || maxWidth > maxHeight
        if (twoPanes) {
            // الوضع الأفقي: لوحتان جنبًا إلى جنب. الحلقة تُقاس من
            // الارتفاع المتاح فتظهر كاملة بأرقامها، والتحكّم
            // والإحصاءات بلوحة تمرير مستقلة — لا قصّ ولا تغطية.
            // (يُلتقط الارتفاع هنا بنطاق القيود نفسه: داخل لامبدا
            // الصف لا يعود مستقبِل القيود الضمني متاحًا.)
            // على التابلت العريض تكبر الحلقة حتى 320dp.
            val ringMax = if (maxWidth >= 840.dp) 320.dp else FOCUS_RING_MAX_DP.dp
            val ringSize = (maxHeight - FOCUS_RING_HEADER_RESERVE_DP.dp)
                .coerceIn(FOCUS_RING_MIN_DP.dp, ringMax)
            FocusLandscapePane(state, context, visuals.copy(ringSize = ringSize), callbacks, selectedSubject)
        } else {
            // Tablet 1.2.75: the portrait ring grows to ~320 dp on
            // medium windows (≥600 dp) instead of 248 dp.
            val portraitRing = if (maxWidth >= 600.dp) 320.dp else FOCUS_RING_MAX_DP.dp
            FocusPortraitPane(state, context, visuals.copy(ringSize = portraitRing), callbacks, selectedSubject)
        }
    }
    }
}

/** The focus screen's derived display values (batch 5.7 holder). */
internal data class FocusVisuals(
    val isBreak: Boolean,
    val progress: Float,
    val motivationVisible: Boolean,
    val ringSize: Dp
)

/** The focus screen's two user actions (batch 5.7 holder). */
internal class FocusScreenCallbacks(
    val onSubjectSelected: (String?) -> Unit,
    val sectionText: String = "",
    val onSectionChange: (String) -> Unit = {},
    val onStart: () -> Unit
)



/**
 * ترويسة المرحلة + حلقة العدّ: العنوان عنابي (ذهبي بالوضع الليلي)،
 * مسار الحلقة بلون سطحي دافئ، وتقدّمها بالذهبي العتيق — لمسة
 * الهوية الوحيدة الكبيرة بالشاشة. أرقام العدّ تتدرّج مع قطر
 * الحلقة الفعلي حتى تبقى متناسبة بالوضع الأفقي المصغّر.
 */
@Composable
internal fun FocusTimerHero(state: FocusTimerState, isBreak: Boolean, progress: Float, ringSize: Dp) {
    val titleColor = if (wataniDarkTheme()) GoldAccent else brandInk()
    val minutes = state.timeLeftSec / SECONDS_PER_MINUTE
    val seconds = state.timeLeftSec % SECONDS_PER_MINUTE
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = sy.medpro.watani.data.tr(if (isBreak) "وقت الاستراحة" else "جلسة تركيز"),
            color = titleColor,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        if (state.subject != null && (state.isRunning || isBreak)) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = listOfNotNull(state.subject, state.section).joinToString(" — "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                drawArc(color = trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
                drawArc(
                    color = GoldAccent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = stroke
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format("%02d:%02d", minutes, seconds),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = (FOCUS_DIGITS_MAX_SP * (ringSize.value / FOCUS_RING_MAX_DP)).sp
                )
                Text(text = sy.medpro.watani.data.tr(when (state.mode) {
                        FocusMode.CLASSIC -> "كلاسيك ${state.mode.focusMin}/${state.mode.breakMin}"
                        FocusMode.DEEP -> "تركيز عميق ${state.mode.focusMin}/${state.mode.breakMin}"
                        FocusMode.CUSTOM -> "مخصص ${state.customFocusMin}/${state.customBreakMin}"
                    }),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

/** بطاقة بيضاء نظيفة بسطر التحفيز عند اكتمال جلسة. */
@Composable
internal fun FocusMotivationBanner(state: FocusTimerState) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 2.dp
    ) {
        Text(
            text = MOTIVATION_LINES[state.sessionsToday % MOTIVATION_LINES.size],
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

/** اختيار النمط + عدّادا المدد عند النمط المخصص. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FocusModePicker(state: FocusTimerState, context: Context) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // 1.2.87: FlowRow — أنماط التركيز تلتف على الضيق/الخط الكبير.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.mode == FocusMode.CLASSIC,
                onClick = { FocusTimerEngine.setMode(context, FocusMode.CLASSIC) },
                label = { Text(sy.medpro.watani.data.tr("كلاسيك 25/5"), maxLines = 1) },
                colors = focusChipColors()
            )
            FilterChip(
                selected = state.mode == FocusMode.DEEP,
                onClick = { FocusTimerEngine.setMode(context, FocusMode.DEEP) },
                label = { Text(sy.medpro.watani.data.tr("عميق 50/10"), maxLines = 1) },
                colors = focusChipColors()
            )
            FilterChip(
                selected = state.mode == FocusMode.CUSTOM,
                onClick = { FocusTimerEngine.setMode(context, FocusMode.CUSTOM) },
                label = { Text(sy.medpro.watani.data.tr("مخصص"), maxLines = 1) },
                colors = focusChipColors()
            )
        }
        if (state.mode == FocusMode.CUSTOM) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DurationStepper(
                    label = sy.medpro.watani.data.tr("دقائق التركيز"),
                    value = state.customFocusMin,
                    onMinus = { FocusTimerEngine.setCustomDurations(context, state.customFocusMin - FOCUS_STEP_MINUTES, state.customBreakMin) },
                    onPlus = { FocusTimerEngine.setCustomDurations(context, state.customFocusMin + FOCUS_STEP_MINUTES, state.customBreakMin) }
                )
                DurationStepper(
                    label = sy.medpro.watani.data.tr("دقائق الاستراحة"),
                    value = state.customBreakMin,
                    onMinus = { FocusTimerEngine.setCustomDurations(context, state.customFocusMin, state.customBreakMin - 1) },
                    onPlus = { FocusTimerEngine.setCustomDurations(context, state.customFocusMin, state.customBreakMin + 1) }
                )
            }
        }
    }
}

/**
 * إعداد ما قبل البدء كاملًا: النمط، مادة الجلسة، الإضاءة، وزر
 * البدء العنابي. بالطول يأتي البدء أخيرًا بعد اكتمال الإعداد،
 * وبالعرض ([startEarly]) يتقدّم زر البدء وكتلة الإضاءة فوق قائمة
 * المواد الطويلة حتى يظهر زر البدء في اللوحة القصيرة بلا تمرير.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FocusIdleSettings(
    state: FocusTimerState,
    selectedSubject: String?,
    onSubjectSelected: (String?) -> Unit,
    startEarly: Boolean,
    onStart: () -> Unit,
    sectionText: String = "",
    onSectionChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FocusModePicker(state = state, context = context)
        if (startEarly) {
            Spacer(modifier = Modifier.height(18.dp))
            FocusStartBlock(state = state, context = context, onStart = onStart)
            Spacer(modifier = Modifier.height(18.dp))
        }
        Text(sy.medpro.watani.data.tr("ماذا ستدرس في هذه الجلسة؟"),
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSubject == null,
                onClick = { onSubjectSelected(null) },
                label = { Text(sy.medpro.watani.data.tr("دراسة عامة")) },
                colors = focusChipColors()
            )
            FOCUS_SUBJECTS.forEach { subject ->
                FilterChip(
                    selected = selectedSubject == subject,
                    onClick = { onSubjectSelected(subject) },
                    label = { Text(subject) },
                    colors = focusChipColors()
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = sectionText,
            onValueChange = { onSectionChange(it.take(80)) },
            label = { Text(sy.medpro.watani.data.tr("القسم أو الموضوع (اختياري) — مثال: قصور القلب")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(sy.medpro.watani.data.tr("تُحفظ الجلسة على جهازك بالمادة والقسم وعدد الدقائق، وتظهر في تاريخ الجلسات أسفل الشاشة."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
        if (!startEarly) {
            Spacer(modifier = Modifier.height(18.dp))
            FocusStartBlock(state = state, context = context, onStart = onStart)
        }
    }
}

/** مفتاح إبقاء الشاشة مضيئة + زر بدء الجلسة (عنابي، نص أبيض). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FocusStartBlock(state: FocusTimerState, context: Context, onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(sy.medpro.watani.data.tr("إبقاء الشاشة مضيئة أثناء الجلسة"),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp
            )
            Switch(
                checked = state.keepScreenOn,
                onCheckedChange = { FocusTimerEngine.setKeepScreenOn(context, it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) {
            Text(sy.medpro.watani.data.tr("بدء جلسة التركيز"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** تحكّم أثناء الجلسة/الاستراحة: إيقاف/استئناف وتخطٍّ أو إنهاء، بلا أي إعداد. */
@Composable
internal fun FocusRunningControls(state: FocusTimerState, context: Context) {
    val isBreak = state.phase == FocusPhase.BREAK
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { FocusTimerEngine.toggle(context) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text(sy.medpro.watani.data.tr(if (state.isRunning) "إيقاف مؤقت" else "استئناف"),
                    fontWeight = FontWeight.Bold, fontSize = 15.sp
                )
            }
            OutlinedButton(
                onClick = {
                    if (isBreak) FocusTimerEngine.skipBreak(context)
                    else FocusTimerEngine.finishSession(context)
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text(sy.medpro.watani.data.tr(if (isBreak) "تخطي الاستراحة" else "إنهاء الجلسة"), fontSize = 15.sp)
            }
        }
        FocusResetControl(context = context)
        if (state.isRunning) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = sy.medpro.watani.data.tr(if (isBreak) "استرخِ — الاستراحة جزء من الخطة." else "أغلق كل شيء آخر، وركّز على مادتك فقط."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * بطاقة إحصاءات اليوم/الأسبوع: سطح أبيض نظيف بظل خفيف، أرقامها
 * بالذهبي العتيق (داكنه بالوضع الفاتح لقراءة مريحة) وتسمياتها
 * رمادية دافئة — بلا أي غمر لوني.
 */
@Composable
internal fun FocusStats(state: FocusTimerState) {
    val numberColor = if (wataniDarkTheme()) GoldAccent else goldInk()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sy.medpro.watani.data.tr("${state.minutesToday}"), color = numberColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(sy.medpro.watani.data.tr("دقيقة اليوم"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sy.medpro.watani.data.tr("${state.sessionsToday}"), color = numberColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(sy.medpro.watani.data.tr("جلسة اليوم"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sy.medpro.watani.data.tr("${state.minutesWeek}"), color = numberColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(sy.medpro.watani.data.tr("دقيقة بالأسبوع"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        if (state.subjectMinutesToday.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            val top = state.subjectMinutesToday.maxByOrNull { it.value }
            if (top != null) {
                Text(text = sy.medpro.watani.data.tr("أكثر مادة تركيزًا اليوم: ${top.key} (${top.value} دقيقة)"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
        FocusHistoryList(state)
    }
}

/** Saved session history (owner order 2026-12-13): what was
 * studied (subject — section), how long, when, completed or
 * ended early. Read straight from the persisted records. */
@Composable
internal fun FocusHistoryList(state: FocusTimerState) {
    Spacer(modifier = Modifier.height(16.dp))
    Text(sy.medpro.watani.data.tr("تاريخ الجلسات"),
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(6.dp))
    if (state.history.isEmpty()) {
        Text(sy.medpro.watani.data.tr("لا جلسات محفوظة بعد — أول جلسة تنهيها تُحفظ هنا بمادتها وقسمها ودقائقها."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }
    val dateFormat = remember {
        java.text.SimpleDateFormat("d/M/yyyy — h:mm a", java.util.Locale("ar"))
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        state.history.take(15).forEach { record ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = listOfNotNull(record.subject, record.section)
                            .joinToString(" — "),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(text = sy.medpro.watani.data.tr("${record.minutes} دقيقة" +
                            (if (record.completed) " — جلسة مكتملة" else " — أُنهيت مبكراً") +
                            " · " + dateFormat.format(java.util.Date(record.endedAtMs))),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun focusChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surface,
    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
private fun DurationStepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(sy.medpro.watani.data.tr(label), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onMinus) {
                Icon(Icons.Default.Remove, contentDescription = sy.medpro.watani.data.tr("إنقاص"), tint = MaterialTheme.colorScheme.primary)
            }
            Text(sy.medpro.watani.data.tr("$value"),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
            IconButton(onClick = onPlus) {
                Icon(Icons.Default.Add, contentDescription = sy.medpro.watani.data.tr("زيادة"), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
