package sy.medpro.watani.ui.home

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libGreenText

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import sy.medpro.watani.data.DailyGoalEngine
import sy.medpro.watani.data.DailyGoalMath
import sy.medpro.watani.data.DailyGoalStore
import sy.medpro.watani.data.DayGoalsMath
import sy.medpro.watani.data.DayGoalsStore
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.SupportFavorites
import sy.medpro.watani.data.SupportMessages
import sy.medpro.watani.ui.share.shareTipAsImage
import androidx.compose.ui.draw.shadow
import sy.medpro.watani.ui.library.LibAppLogo
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.LibGoldBar
import sy.medpro.watani.ui.library.libScreenBackground
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.theme.FallingPetals
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.GirlGoalMilestones
import sy.medpro.watani.ui.theme.GirlIvory
import sy.medpro.watani.ui.theme.GirlLine
import sy.medpro.watani.ui.theme.GirlSoftText
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.PENDING_ROSE_ALPHA
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.girlGoalMilestoneReached
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme

// Legacy home hub: one long declarative composition, kept as a
// single function by design (same scoped suppression as HomeScreen).
@Suppress("LongMethod")
@Composable
fun HomeDashboardScreen(
    manifestVersion: String?,
    onOpenSupport: () -> Unit = {},
    onOpenFocusTimer: () -> Unit = {},
    onOpenReviewDue: () -> Unit = {},
    onOpenTips: () -> Unit = {}
) {
    val context = LocalContext.current
    // بطاقة الدعم: تقديم فهرس الرسالة اليومية بذاكرة الجلسة (يُصفَّر مع
    // إعادة إنشاء الشاشة، والأساس دائمًا فهرس اليوم الحقيقي).
    var supportOffset by remember { mutableStateOf(0) }
    val supportFavorites by SupportFavorites.favorites.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
        FocusTimerEngine.init(context)
        SupportFavorites.init(context)
        // نشاط التطبيق يحدّث الويدجت بأرقام اليوم (1.2.23).
        sy.medpro.watani.ui.widget.Widgets.updateAll(context)
        // وبطاقة العدّاد الدائمة على القفل معها (1.2.30).
        sy.medpro.watani.notify.StudyNotifications.refreshCountdownCard(context)
    }

    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    // Readiness for the hero bar: with no answers yet the bar keeps
    // its small seed value and the percent label shows a dash.
    val totalAns = stats.totalAnswered
    val totalCor = stats.totalCorrect
    val accuracy = if (totalAns == 0) 0 else (totalCor * PERCENT_FACTOR) / totalAns
    val progressVal = if (totalAns == 0) PROGRESS_FLOOR_FRACTION else (totalCor.toFloat() / totalAns.toFloat()).coerceIn(PROGRESS_FLOOR_FRACTION, 1f)

    // Girl mode (1.2.66): the falling petals live ONLY on this home
    // dashboard (the doctor's scope — they stop on every study
    // screen because this composable exists nowhere else).
    val girl = wataniGirlTheme()
    // Research spec: petals stop at the first scroll and are fully
    // off when the system asks for reduced motion.
    val homeListState = rememberLazyListState()
    val reduceMotion = remember { systemReduceMotion(context) }
    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = homeListState,
        modifier = Modifier
            .fillMaxSize()
            .background(libScreenBackground())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Home header (doctor's device ruling, build 1.2.55):
        // the M logo with the student's name BESIDE it in the
        // same row, larger than before; the «Med Pro» word no
        // longer sits next to the logo in this block (the top
        // app-bar title is a different surface and is untouched);
        // and the study line below fits on ONE line, unbroken.
        // The name comes from the same profile store the gate
        // writes and the profile screen edits.
        item {
            val greetingName = sy.medpro.watani.data.ProfileNameStore.resolveName(
                sy.medpro.watani.data.ProfileNameStore.savedName(
                    context,
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                ),
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName
            )
            HomeBrandHeader(
                displayName = sy.medpro.watani.data.ProfileNameStore.greetingFor(greetingName)
            )
        }

        item {
            ExamCountdownCard()
        }

        // Girl mode: the models' rose divider (home only).
        roseDividerItem(girl)

        item {
            // Readiness — compact card (1.2.51, doctor's device
            // report: the hero block shouted over the whole home).
            // SAME content as the old hero, proportional size:
            // the continue state («تابع من حيث توقفت» + play), the
            // answered-question count, and the progress bar with
            // its percent. The decorative gold chip is gone — one
            // accent moment per card, not three competing ones.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(4.dp, RoundedCornerShape(20.dp), clip = false)
                    .clip(RoundedCornerShape(20.dp))
                    // Girl (models): a light translucent-white
                    // card with maroon ink, not the maroon hero.
                    .readinessBackground(girl)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = girlText(girl, "تابعي من حيث توقفتِ", "تابع من حيث توقفت"),
                                color = girlColor(girl, GirlAccent, LibColors.GoldSoft),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = girlText(girl, "جاهزيتكِ للامتحان الوطني", "جاهزيتك للامتحان الوطني"),
                                fontFamily = NotoKufiFontFamily,
                                color = girlColor(girl, LibColors.Maroon, Color.White),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = readinessSubText(girl, totalAns),
                                color = girlColor(girl, GirlSoftText, Color.White.copy(alpha = 0.85f)),
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .playCircleBackground(girl),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = girlColor(girl, GirlIvory, LibColors.MaroonDeep),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LibGoldBar(
                            fraction = progressVal,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (totalAns == 0) "—" else "$accuracy%",
                            color = girlColor(girl, LibColors.Maroon, LibColors.GoldSoft),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }


        item {
            MyDayGoalsCard()
        }

        item {
            // «زوادة الطالب» (1.2.51): home entry card — tips from
            // fellow students, per subject and section.
            LibCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenTips() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = libGoldTint(),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = brandInk(),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "زوادة الطالب",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = brandInk()
                        )
                        Text(
                            girlText(
                                girl,
                                "نصائح زميلاتك وزملائك في كل مادة — الأشيع، النقاط المهمة، ربطات الذاكرة وفخاخ الامتحان. أضيفي زوادتك أنتِ أيضًا.",
                                "نصائح زملائك في كل مادة — الأشيع، النقاط المهمة، ربطات الذاكرة وفخاخ الامتحان. أضف زوادتك أنت أيضًا."
                            ),
                            fontSize = 12.sp,
                            color = libMuted()
                        )
                    }
                }
            }
        }


        item {
            val supportMessage = SupportMessages.all[
                (SupportMessages.dailyIndex() + supportOffset) % SupportMessages.all.size
            ]
            val supportIsFavorite = supportFavorites.contains(supportMessage.id)
            LibCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenSupport() }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = libGoldTint(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = SupportMessages.categoryTitle(supportMessage.categoryId),
                                color = brandInk(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row {
                            IconButton(onClick = { shareTipAsImage(context, supportMessage) }) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "مشاركة الرسالة كصورة",
                                    tint = brandInk()
                                )
                            }
                            IconButton(onClick = { supportOffset++ }) {
                                Icon(Icons.Default.Refresh, contentDescription = "رسالة أخرى", tint = brandInk())
                            }
                            IconButton(onClick = { SupportFavorites.toggle(context, supportMessage.id) }) {
                                Icon(
                                    imageVector = if (supportIsFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = if (supportIsFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                                    tint = brandInk()
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = supportMessage.text,
                        fontFamily = ThmanyahFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        lineHeight = 26.sp
                    )
                }
            }
        }

        item {
            val focusAccent = LibColors.Maroon
            val focusState by FocusTimerEngine.state.collectAsStateWithLifecycle()
            val focusTimeText = if (focusState.isIdle) {
                String.format("%02d:%02d", focusState.timeLeftSec / SECONDS_PER_MINUTE, focusState.timeLeftSec % SECONDS_PER_MINUTE) + " — جاهز"
            } else {
                String.format("%02d:%02d", focusState.timeLeftSec / SECONDS_PER_MINUTE, focusState.timeLeftSec % SECONDS_PER_MINUTE)
            }
            LibCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenFocusTimer() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = libGoldTint(),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = brandInk(), modifier = Modifier.size(26.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("مؤقت التركيز", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(focusTimeText, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = brandInk())
                        Text(
                            "جلسات اليوم: ${focusState.sessionsToday} · تركيز اليوم: ${focusState.minutesToday} دقيقة",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Button(
                        onClick = { FocusTimerEngine.toggle(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = focusAccent),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(if (focusState.isRunning) "إيقاف مؤقت" else "بدء التركيز", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        if (stats.savedMistakes.size + stats.wrongFlashcardIds.size > 0) {
            item {
                val reviewAccent = LibColors.Maroon
                val reviewCount = stats.savedMistakes.size + stats.wrongFlashcardIds.size
                LibCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, tint = brandInk(), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مراجعة مستحقة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = girlText(
                                girl,
                                "لديكِ $reviewCount عنصرًا بانتظار المراجعة: " +
                                    "${stats.savedMistakes.size} من الأخطاء المحفوظة و${stats.wrongFlashcardIds.size} من البطاقات الخاطئة.",
                                "لديك $reviewCount عنصرًا بانتظار المراجعة: " +
                                    "${stats.savedMistakes.size} من الأخطاء المحفوظة و${stats.wrongFlashcardIds.size} من البطاقات الخاطئة."
                            ),
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenReviewDue,
                            colors = ButtonDefaults.buttonColors(containerColor = reviewAccent),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text(girlText(girl, "ابدئي المراجعة", "ابدأ المراجعة"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        item {
            LibCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CloudDone, contentDescription = null,
                        tint = libGreenText(), modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "حالة المزامنة وقاعدة البيانات",
                            fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 14.sp
                        )
                        Text(
                            // User-facing sync status only: the raw manifest
                            // version is an internal timestamp and must never
                            // be shown to users (it also renders mangled RTL).
                            text = "الفهرس متزامن مع الخادم الرسمي للبنك",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
        // Student-set offline exam countdown — its own section directly
        // under the top bar. The student picks the date; it ticks
        // locally (days / hours / minutes / seconds) with no network.
        // بطاقة «أهدافي اليوم» (1.2.24): هدف الأسئلة برقم يختاره
        // الطالب بنفسه + أهدافه النصية لليوم، وسطر تركيز اليوم من
        // محرك المؤقت نفسه (لا قسم مكرر). تنعكس على الويدجت مباشرة.
        // بطاقة الدعم النفسي — أول عنصر بعد عدّاد الامتحان: رسالة اليوم
        // من بنك الدعم v2 بتدوير epochDay، مع تقديم يدوي وقلب مفضلة.
        // بطاقة البومودورو: العدّاد الحي من محرك المؤقت المشترك نفسه.
        // بطاقة المراجعة المستحقة — شرطية: لا تُرسم عند صفر العناصر.
    }
    if (girl && !reduceMotion && !homeListState.isScrollInProgress) {
        FallingPetals(modifier = Modifier.fillMaxSize())
    }
    }
}

/**
 * Student-set offline exam countdown (Nov 2026, doctor's order).
 *
 * The student picks his own exam date — nobody else's date (panel or
 * default) decides it. The date is stored in OfflineStudyVault prefs
 * (setExamDate, local midnight) and the countdown is pure local math
 * ticking every second: days / hours / minutes / seconds until that
 * day. No network call happens here at all.
 *
 * Target precedence mirrors the vault: the student's date first, the
 * admin panel date only as a fallback while the student has set none.
 * With no date anywhere, the card shows the picker prompt instead of
 * any made-up number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamCountdownCard() {
    val girl = wataniGirlTheme()
    // 1.2.67 night palette: the card's maroon texts/icons (title,
    // digits, separators, exam-day tile) measured ~1.1:1 on the old
    // dark maroon surfaces — the doctor's «الوضع الليلي سيء»
    // screenshot. In dark mode they take the ivory ink (12.9:1 on
    // the featured surface, pinned by DarkContrastTest); light and
    // Girl keep their exact colours.
    val dark = wataniDarkTheme()
    val countdownInk = if (dark) TextOnDark else LibColors.Maroon
    val context = LocalContext.current
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    val target = stats.examDateMillis ?: stats.adminExamDateMillis
    var showPicker by remember { mutableStateOf(false) }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(target) {
        while (true) {
            now = System.currentTimeMillis()
            delay(TICK_MILLIS)
        }
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = target?.let { localMidnight ->
                Instant.ofEpochMilli(localMidnight).atZone(ZoneId.systemDefault())
                    .toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utcMidnight ->
                        val localDate = Instant.ofEpochMilli(utcMidnight)
                            .atZone(ZoneOffset.UTC).toLocalDate()
                        val localMidnight = localDate.atStartOfDay(ZoneId.systemDefault())
                            .toInstant().toEpochMilli()
                        OfflineStudyVault.setExamDate(context, localMidnight)
                    }
                    showPicker = false
                }) { Text("تأكيد") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = pickerState, showModeToggle = false)
        }
    }

    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (target != null) {
                    // Model (01) exam tile: the exam's day-of-month on
                    // an ivory tile, e.g. «٢٢» for 22 December 2026.
                    val examDay = Instant.ofEpochMilli(target).atZone(ZoneId.systemDefault())
                        .toLocalDate().dayOfMonth
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(libGoldTint()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            sy.medpro.watani.data.CountdownDigits.unit(examDay.toLong()),
                            fontFamily = NotoKufiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = if (dark) TextOnDark else girlColor(girl, LibColors.Maroon, LibColors.MaroonDeep)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                } else {
                    Icon(
                        Icons.Default.Event, contentDescription = null,
                        tint = countdownInk, modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "العد التنازلي للامتحان الوطني",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = countdownInk
                    )
                    Text(
                        "يُحفظ على جهازك ويعمل دون إنترنت",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            when {
                target == null -> {
                    Text(
                        girlText(girl, "حدّدي تاريخ امتحانكِ ليبدأ العدّ التنازلي.", "حدد تاريخ امتحانك ليبدأ العد التنازلي."),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { showPicker = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = girlColor(girl, LibColors.Maroon, LibColors.Gold),
                            contentColor = girlColor(girl, GirlIvory, LibColors.MaroonDeep)
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("تحديد تاريخ الامتحان", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                target - now <= 0L -> {
                    Text(
                        girlText(girl, "حان موعد الامتحان! بالتوفيق يا طبيبة المستقبل", "حان موعد الامتحان! بالتوفيق يا طبيب المستقبل"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = countdownInk
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showPicker = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("تغيير التاريخ", fontSize = 14.sp)
                    }
                }
                else -> {
                    val remaining = target - now
                    val days = remaining / DAY_MILLIS
                    val hours = (remaining % DAY_MILLIS) / HOUR_MILLIS
                    val minutes = (remaining % HOUR_MILLIS) / MINUTE_MILLIS
                    val seconds = (remaining % MINUTE_MILLIS) / SECOND_MILLIS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(days), label = "يوماً")
                        Text(":", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
                        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(hours, 2), label = "ساعة")
                        Text(":", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
                        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(minutes, 2), label = "دقيقة")
                        Text(":", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
                        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(seconds, 2), label = "ثانية")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val dateText = Instant.ofEpochMilli(target).atZone(ZoneId.systemDefault())
                        .toLocalDate().format(
                            java.time.format.DateTimeFormatter.ofPattern(
                                "d MMMM yyyy", java.util.Locale("ar")
                            )
                        )
                    Text(
                        "تاريخ الامتحان: ${sy.medpro.watani.data.CountdownDigits.eastern(dateText)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showPicker = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("تغيير التاريخ", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/**
 * بطاقة «أهدافي اليوم» (1.2.24 — تحل محل بطاقة الهدف الذكي من
 * 1.2.23 بأمر الدكتور بعد تجربته على جهازه).
 *
 * الهدف هنا قرار الطالب وحده:
 * - هدف الأسئلة رقم يضبطه بنفسه (DailyGoalStore)؛ الرقم التلقائي
 *   (المتبقي ÷ الأيام) يظهر فقط كاقتراح اختياري داخل حوار الضبط
 *   ولا يُفرض ولا يُعرض كهدف بلا اختياره.
 * - أهداف نصية حرة لليوم (DayGoalsStore): يكتب مادة يدرسها أو أي
 *   نص، يضيف ويحذف ويعلّم منجزًا — وتخصّ اليوم الحالي فقط.
 * كل تعديل يبثّ تحديثًا فوريًا لعائلة الويدجتات فتنعكس أهدافه
 * على شاشة هاتفه الرئيسية مباشرة. أسفل البطاقة سطر تركيز اليوم
 * من محرك المؤقت — بجانب الأهداف دون قسم مكرر بالرئيسية.
 * العرض محصور بسقف 640dp ومتوسّط أفقيًا: على التابلت لا تتمدد
 * البطاقة بعرض الشاشة كله فتبقى مقروءة بلا فراغات مشوّهة.
 */
/** Girl goal-ring geometry (1.2.67): milestone roses sit on the
 * ring starting at the top (-90°) and sweeping the full circle. */
private const val GOAL_RING_START_DEGREES = -90.0
private const val GOAL_RING_FULL_DEGREES = 360.0

@Composable
private fun MyDayGoalsCard() {
    val girl = wataniGirlTheme()
    val dark = wataniDarkTheme()
    val context = LocalContext.current
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    val focusState by FocusTimerEngine.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableStateOf(0) }
    val snapshot = remember(stats.totalAnswered, stats.answeredToday, refresh) {
        DailyGoalEngine.snapshot(context)
    }
    val items = remember(refresh) { DayGoalsStore.todayItems(context) }
    // 1.2.67 Girl celebration gate: the daily goal counts as
    // achieved only when the student set one and today's answered
    // count reaches it; the celebration also honours the system
    // reduce-motion setting, exactly like the Home petals.
    val goalAchieved = snapshot.hasStudentGoal && snapshot.goal > 0 &&
        snapshot.doneToday >= snapshot.goal
    val reduceMotion = remember { systemReduceMotion(context) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var newGoalText by remember { mutableStateOf("") }

    fun afterChange() {
        refresh++
        sy.medpro.watani.ui.widget.Widgets.updateAll(context)
        sy.medpro.watani.notify.StudyNotifications.refreshCountdownCard(context)
    }

    if (showTargetDialog) {
        var input by remember { mutableStateOf((snapshot.manualGoal ?: "").toString()) }
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = { Text("هدف الأسئلة اليومي") },
            text = {
                Column {
                    Text(
                        "اختر بنفسك عدد الأسئلة الذي تريد إنجازه كل يوم. الهدف قرارك — لن يفرض التطبيق عليك أي رقم.",
                        fontSize = 13.sp
                    )
                    if (snapshot.hasBank && snapshot.autoGoal > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "اقتراح اختياري من التطبيق: ${snapshot.autoGoal} سؤالًا في اليوم (المتبقي " +
                                "${snapshot.remaining} سؤالًا على ${snapshot.daysLeft} يومًا حتى الامتحان).",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        TextButton(onClick = { input = snapshot.autoGoal.toString() }) {
                            Text("استخدام الاقتراح")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter { ch -> ch.isDigit() }.take(DAILY_GOAL_MAX_DIGITS) },
                        label = { Text("هدفي اليومي (سؤال)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    input.toIntOrNull()?.let { DailyGoalStore.setManualGoal(context, it) }
                    afterChange()
                    showTargetDialog = false
                }) { Text("حفظ الهدف") }
            },
            dismissButton = {
                Row {
                    if (snapshot.isManual) {
                        TextButton(onClick = {
                            DailyGoalStore.setManualGoal(context, null)
                            afterChange()
                            showTargetDialog = false
                        }) { Text("إزالة الهدف") }
                    }
                    TextButton(onClick = { showTargetDialog = false }) { Text("إلغاء") }
                }
            }
        )
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        LibCard(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
                        val fraction = if (snapshot.hasStudentGoal) {
                            DailyGoalMath.progressFraction(snapshot.doneToday, snapshot.goal)
                        } else 0f
                        // 1.2.67 Girl ring: inside Girl mode the ring
                        // FILLS gradually (an animated sweep toward
                        // the real fraction) and a small rose sits on
                        // the ring at each quarter milestone — dimmed
                        // until reached, full once reached. The other
                        // modes keep the static ring, unchanged.
                        val animatedFraction by animateFloatAsState(
                            targetValue = fraction,
                            animationSpec = tween(durationMillis = 900),
                            label = "girlGoalRingFill"
                        )
                        val ringFraction = if (girl) animatedFraction else fraction
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = when {
                                    girl -> GirlLine.copy(alpha = 0.55f)
                                    dark -> DarkPrimaryLift.copy(alpha = 0.30f)
                                    else -> LibColors.Maroon.copy(alpha = 0.15f)
                                },
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = when {
                                    girl -> GirlAccent
                                    dark -> DarkPrimaryLift
                                    else -> LibColors.Maroon
                                },
                                startAngle = -90f,
                                sweepAngle = 360f * ringFraction,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        if (girl) {
                            GirlGoalMilestones.forEach { milestone ->
                                val angleRad = Math.toRadians(
                                    GOAL_RING_START_DEGREES + GOAL_RING_FULL_DEGREES * milestone.toDouble()
                                )
                                SmallRose(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset(
                                            x = (38f + 34.5f * cos(angleRad).toFloat()).dp - 6.5.dp,
                                            y = (38f + 34.5f * sin(angleRad).toFloat()).dp - 6.5.dp
                                        )
                                        .size(13.dp)
                                        .alpha(
                                            if (girlGoalMilestoneReached(fraction, milestone)) {
                                                1f
                                            } else {
                                                PENDING_ROSE_ALPHA
                                            }
                                        )
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${snapshot.doneToday}",
                                fontWeight = FontWeight.Bold, fontSize = 17.sp, color = brandInk()
                            )
                            Text(
                                if (snapshot.hasStudentGoal) "من ${snapshot.goal}" else "اليوم",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("أهدافي اليوم", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                girl && !snapshot.hasStudentGoal ->
                                    "لم تضبطي هدف أسئلة بعد. اضبطي رقمك بنفسك — عدد الأسئلة الذي تنجزينه كل يوم قرارك أنتِ."
                                girl && snapshot.doneToday >= snapshot.goal ->
                                    "هدف الأسئلة: ${snapshot.goal} — أنجزتِه كاملًا اليوم، أحسنتِ."
                                girl ->
                                    "هدف الأسئلة: ${snapshot.goal} سؤالًا في اليوم — أنجزتِ ${snapshot.doneToday} حتى الآن."
                                !snapshot.hasStudentGoal ->
                                    "لم تضبط هدف أسئلة بعد. اضبط رقمك بنفسك — عدد الأسئلة الذي تنجزه كل يوم قرارك أنت."
                                snapshot.doneToday >= snapshot.goal ->
                                    "هدف الأسئلة: ${snapshot.goal} — أنجزته كاملًا اليوم، أحسنت."
                                else ->
                                    "هدف الأسئلة: ${snapshot.goal} سؤالًا في اليوم — أنجزت ${snapshot.doneToday} حتى الآن."
                            },
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showTargetDialog = true },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(if (snapshot.hasStudentGoal) "تعديل هدف الأسئلة" else "ضبط هدف الأسئلة", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "أهداف اليوم المكتوبة",
                        fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk(),
                        modifier = Modifier.weight(1f)
                    )
                    if (items.isNotEmpty()) {
                        Text(
                            if (girl) {
                                "أنجزتِ ${DayGoalsMath.doneCount(items)} من ${items.size}"
                            } else {
                                "أنجزت ${DayGoalsMath.doneCount(items)} من ${items.size}"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
                if (items.isEmpty()) {
                    Text(
                        if (girl) {
                            "لا أهداف مكتوبة لليوم — اكتبي مادة تدرسينها اليوم أو أي هدف تريدين إنجازه."
                        } else {
                            "لا أهداف مكتوبة لليوم — اكتب مادة تدرسها اليوم أو أي هدف تريد إنجازه."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (girl) {
                            // Girl (doctor's scope): progress is
                            // marked with roses instead of checkboxes
                            // — a full rose for a done goal, a faint
                            // rose for a pending one. Same toggle,
                            // appearance only.
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable {
                                        DayGoalsStore.saveItems(context, DayGoalsMath.toggleItem(items, item.id))
                                        afterChange()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                SmallRose(
                                    modifier = Modifier.size(24.dp)
                                        .alpha(if (item.done) 1f else PENDING_ROSE_ALPHA)
                                )
                            }
                        } else {
                            Checkbox(
                                checked = item.done,
                                onCheckedChange = {
                                    DayGoalsStore.saveItems(context, DayGoalsMath.toggleItem(items, item.id))
                                    afterChange()
                                }
                            )
                        }
                        Text(
                            item.text,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (item.done) 0.55f else 0.9f)
                        )
                        IconButton(onClick = {
                            DayGoalsStore.saveItems(context, DayGoalsMath.removeItem(items, item.id))
                            afterChange()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الهدف", tint = libAccentText())
                        }
                    }
                }
                if (items.size < DayGoalsMath.MAX_ITEMS) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        OutlinedTextField(
                            value = newGoalText,
                            onValueChange = { newGoalText = it.take(GOAL_TEXT_MAX_CHARS) },
                            label = { Text("هدف جديد — مادة أو مهمة اليوم") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val updated = DayGoalsMath.addItem(items, newGoalText, DayGoalsStore.nextId(context))
                                if (updated.size > items.size) {
                                    DayGoalsStore.saveItems(context, updated)
                                    newGoalText = ""
                                    afterChange()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text("إضافة", fontSize = 13.sp)
                        }
                    }
                } else {
                    Text(
                        "وصلت للحد الأقصى لأهداف اليوم (${DayGoalsMath.MAX_ITEMS}).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Timer, contentDescription = null,
                        tint = libAccentText(), modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "تركيز اليوم: ${focusState.minutesToday} دقيقة · ${focusState.sessionsToday} جلسة",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }
        // 1.2.67 Girl celebration: on the day the daily goal is
        // achieved, one short bounded burst of petals falls over
        // the goal card — Girl mode only, one shot, reduce-motion
        // honoured, and the Canvas never intercepts the card's
        // touches (GirlCelebrationPetals' structural bounds).
        if (girl) {
            GirlCelebrationPetals(
                trigger = goalAchieved && !reduceMotion,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun CountdownUnit(modifier: Modifier = Modifier, value: String, label: String) {
    // 1.2.67: the digits sit on libGoldTint() — DarkFeaturedContainer
    // in dark mode — where raw maroon measured 1.07:1 (the doctor's
    // screenshot). Dark takes the ivory ink: 12.88:1, pinned by
    // DarkContrastTest.countdownPairs_meetExplicitHighContrast.
    val digitColor = if (wataniDarkTheme()) TextOnDark else LibColors.Maroon
    Surface(
        color = libGoldTint(),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = digitColor)
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        }
    }
}

/**
 * Home header block (build 1.2.55, doctor's literal spec from his
 * device screenshot): the M logo alone in its row with the
 * student's name directly beside it — the name at 20.sp Kufi bold
 * (it was a 13.sp small line under the logo before, and the
 * «Med Pro» word that sat beside the logo in this block is gone;
 * the top app-bar title is a different surface, untouched) — and
 * below it the study line on exactly ONE line: 17.sp Kufi bold
 * with wrapping disabled, sized to fit the full sentence
 * unbroken at phone widths.
 */
@Composable
internal fun HomeBrandHeader(displayName: String) {
    val girl = wataniGirlTheme()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LibAppLogo()
            if (girl) {
                // The doctor's symbol touch: a small pink rose
                // beside the logo in the app header, Girl mode only.
                // The official logo asset itself is never touched.
                Spacer(modifier = Modifier.width(6.dp))
                SmallRose(modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = displayName,
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                color = libHeading(),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "دراستك اليوم… خطوة أقرب للنجاح",
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                color = libHeading(),
                maxLines = 1,
                softWrap = false
            )
            if (girl) {
                // The models' small rose beside the tagline.
                Spacer(modifier = Modifier.width(7.dp))
                SmallRose(modifier = Modifier.size(21.dp))
            }
        }
    }
}

