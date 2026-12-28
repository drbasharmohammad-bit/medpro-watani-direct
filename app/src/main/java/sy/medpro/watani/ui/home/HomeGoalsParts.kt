@file:Suppress("LongParameterList")

package sy.medpro.watani.ui.home

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import sy.medpro.watani.data.DailyGoalEngine
import sy.medpro.watani.data.DailyGoalMath
import sy.medpro.watani.data.DailyGoalSnapshot
import sy.medpro.watani.data.DailyGoalStore
import sy.medpro.watani.data.DayGoalItem
import sy.medpro.watani.data.DayGoalsStore
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.GirlGoalMilestones
import sy.medpro.watani.ui.theme.GirlLine
import sy.medpro.watani.ui.theme.PENDING_ROSE_ALPHA
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.girlGoalMilestoneReached
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme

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
/** The editable state of [MyDayGoalsCard], held in one
 * remembered object: refresh tick, dialog visibility and the
 * new-goal text, plus the post-change widget/notify refresh. */
internal class MyDayGoalsState(private val context: Context) {
    var refresh by mutableStateOf(0)
    var showTargetDialog by mutableStateOf(false)
    var newGoalText by mutableStateOf("")
    /** Owner order 2026-12-13: compact by default, expands on tap/typing. */
    var expanded by mutableStateOf(false)

    fun afterChange() {
        refresh++
        sy.medpro.watani.ui.widget.Widgets.updateAll(context)
        sy.medpro.watani.notify.StudyNotifications.refreshCountdownCard(context)
    }
}

/** The derived facts [MyDayGoalsCardBody] renders from. */
internal class MyDayGoalsFacts(
    val snapshot: DailyGoalSnapshot,
    val items: List<DayGoalItem>,
    val focusMinutes: Int,
    val focusSessions: Int,
    val goalAchieved: Boolean,
    val reduceMotion: Boolean
)

@Composable
internal fun MyDayGoalsCard() {
    val girl = wataniGirlTheme()
    val dark = wataniDarkTheme()
    val context = LocalContext.current
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    val focusState by FocusTimerEngine.state.collectAsStateWithLifecycle()
    val state = remember { MyDayGoalsState(context) }
    val snapshot = remember(stats.totalAnswered, stats.answeredToday, state.refresh) {
        DailyGoalEngine.snapshot(context)
    }
    val items = remember(state.refresh) { DayGoalsStore.todayItems(context) }
    // 1.2.67 Girl celebration gate: the daily goal counts as
    // achieved only when the student set one and today's answered
    // count reaches it; the celebration also honours the system
    // reduce-motion setting, exactly like the Home petals.
    val goalAchieved = snapshot.hasStudentGoal && snapshot.goal > 0 &&
        snapshot.doneToday >= snapshot.goal
    val reduceMotion = remember { systemReduceMotion(context) }

    if (state.showTargetDialog) {
        GoalTargetDialog(
            snapshot = snapshot,
            context = context,
            onDismiss = { state.showTargetDialog = false },
            onSaved = {
                state.afterChange()
                state.showTargetDialog = false
            }
        )
    }

    MyDayGoalsCardBody(
        state = state,
        facts = MyDayGoalsFacts(
            snapshot = snapshot,
            items = items,
            focusMinutes = focusState.minutesToday,
            focusSessions = focusState.sessionsToday,
            goalAchieved = goalAchieved,
            reduceMotion = reduceMotion
        ),
        girl = girl,
        dark = dark
    )
}

@Composable
internal fun MyDayGoalsCardBody(
    state: MyDayGoalsState,
    facts: MyDayGoalsFacts,
    girl: Boolean,
    dark: Boolean
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        LibCard(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                GoalRingHeader(
                    snapshot = facts.snapshot,
                    girl = girl,
                    dark = dark,
                    writtenCount = facts.items.size,
                    expanded = state.expanded,
                    onToggleExpanded = { state.expanded = !state.expanded },
                    onEditTarget = { state.showTargetDialog = true }
                )
                // Compact by default (owner order 2026-12-13): the
                // written-goals editor and focus line only take
                // space when expanded by tap — no fixed reserved
                // block inside this card.
                if (state.expanded) {
                    Spacer(modifier = Modifier.height(10.dp))
                    GoalItemsSection(
                        data = GoalItemsData(
                            items = facts.items,
                            girl = girl,
                            newGoalText = state.newGoalText
                        ),
                        context = context,
                        onTextChange = { state.newGoalText = it },
                        onAfterChange = { state.afterChange() }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GoalFocusRow(
                        minutesToday = facts.focusMinutes,
                        sessionsToday = facts.focusSessions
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
                trigger = facts.goalAchieved && !facts.reduceMotion,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
internal fun GoalDialogText(
    snapshot: DailyGoalSnapshot,
    input: String,
    error: String?,
    onInputChange: (String) -> Unit,
    onUseSuggestion: () -> Unit
) {
    Column {
        Text(sy.medpro.watani.data.tr("اختر بنفسك عدد الأسئلة الذي تريد إنجازه كل يوم. الهدف قرارك — لن يفرض التطبيق عليك أي رقم."),
            fontSize = 13.sp
        )
        if (snapshot.hasBank && snapshot.autoGoal > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(sy.medpro.watani.data.tr("اقتراح اختياري من التطبيق: ${snapshot.autoGoal} سؤالًا في اليوم (المتبقي " +
                    "${snapshot.remaining} سؤالًا على ${snapshot.daysLeft} يومًا حتى الامتحان)."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
            TextButton(onClick = onUseSuggestion) {
                Text(sy.medpro.watani.data.tr("استخدام الاقتراح"))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { onInputChange(it.filter { ch -> ch.isDigit() }.take(DAILY_GOAL_MAX_DIGITS)) },
            label = { Text(sy.medpro.watani.data.tr("هدفي اليومي (سؤال)")) },
            singleLine = true,
            isError = error != null,
            supportingText = if (error != null) {
                { Text(error) }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun GoalTargetDialog(
    snapshot: DailyGoalSnapshot,
    context: Context,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    var input by remember { mutableStateOf((snapshot.manualGoal ?: "").toString()) }
    // 1.2.82 (إصلاح 4): «حفظ الهدف» برقم فارغ أو صفر كان يغلق
    // الحوار بصمت دون حفظ ولا شرح — الآن الرقم غير الصالح
    // يُظهر خطأً داخل الحوار ويبقيه مفتوحًا حتى يُصحَّح.
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sy.medpro.watani.data.tr("هدف الأسئلة اليومي")) },
        text = {
            GoalDialogText(
                snapshot = snapshot,
                input = input,
                error = error,
                onInputChange = {
                    input = it
                    error = null
                },
                onUseSuggestion = {
                    input = snapshot.autoGoal.toString()
                    error = null
                }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val goal = DailyGoalMath.parseManualGoal(input)
                if (goal == null) {
                    error = "اكتب رقمًا بين 1 و${DailyGoalMath.MAX_MANUAL_GOAL} سؤالًا — أو ألغِ إن لم ترد هدفًا."
                } else {
                    DailyGoalStore.setManualGoal(context, goal)
                    onSaved()
                }
            }) { Text(sy.medpro.watani.data.tr("حفظ الهدف")) }
        },
        dismissButton = {
            Row {
                if (snapshot.isManual) {
                    TextButton(onClick = {
                        DailyGoalStore.setManualGoal(context, null)
                        onSaved()
                    }) { Text(sy.medpro.watani.data.tr("إزالة الهدف")) }
                }
                TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        }
    )
}

@Composable
internal fun GoalRingBox(snapshot: DailyGoalSnapshot, girl: Boolean, dark: Boolean) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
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
            label = sy.medpro.watani.data.tr("girlGoalRingFill")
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
            GoalRingRoses(fraction = fraction)
        }
        GoalRingCenterText(snapshot = snapshot)
    }
}

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.GoalRingRoses(fraction: Float) {
    GirlGoalMilestones.forEach { milestone ->
        val angleRad = Math.toRadians(
            GOAL_RING_START_DEGREES + GOAL_RING_FULL_DEGREES * milestone.toDouble()
        )
        SmallRose(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(
                    x = (28f + 25f * cos(angleRad).toFloat()).dp - 6.5.dp,
                    y = (28f + 25f * sin(angleRad).toFloat()).dp - 6.5.dp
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

@Composable
internal fun GoalRingCenterText(snapshot: DailyGoalSnapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(sy.medpro.watani.data.tr("${snapshot.doneToday}"),
            fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()
        )
        Text(sy.medpro.watani.data.tr(if (snapshot.hasStudentGoal) "من ${snapshot.goal}" else "اليوم"),
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
internal fun GoalRingHeader(
    snapshot: DailyGoalSnapshot,
    girl: Boolean,
    dark: Boolean,
    writtenCount: Int = 0,
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    onEditTarget: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GoalRingBox(snapshot = snapshot, girl = girl, dark = dark)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr("أهدافي اليوم"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr(when {
                    girl && !snapshot.hasStudentGoal ->
                        "لم تضبطي هدف أسئلة بعد — اضبطي رقمك بنفسك."
                    girl && snapshot.doneToday >= snapshot.goal ->
                        "هدفك ${snapshot.goal} — أنجزتِه كاملًا اليوم، أحسنتِ."
                    girl ->
                        "هدفك ${snapshot.goal} سؤالًا — أنجزتِ ${snapshot.doneToday} حتى الآن."
                    !snapshot.hasStudentGoal ->
                        "لم تضبط هدف أسئلة بعد — اضبط رقمك بنفسك."
                    snapshot.doneToday >= snapshot.goal ->
                        "هدفك ${snapshot.goal} — أنجزته كاملًا اليوم، أحسنت."
                    else ->
                        "هدفك ${snapshot.goal} سؤالًا — أنجزت ${snapshot.doneToday} حتى الآن."
                }),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onEditTarget,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.heightIn(min = 34.dp)
                ) {
                    Text(sy.medpro.watani.data.tr(if (snapshot.hasStudentGoal) "تعديل الهدف" else "ضبط الهدف"), fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(onClick = onToggleExpanded, modifier = Modifier.heightIn(min = 34.dp)) {
                    Text(text = sy.medpro.watani.data.tr(when {
                            expanded -> "طيّ الأهداف المكتوبة"
                            writtenCount > 0 -> "أهداف مكتوبة ($writtenCount) — توسيع"
                            else -> "اكتب هدفاً لليوم — توسيع"
                        }),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk()
                    )
                }
            }
        }
    }
}

/** Girl goal-ring geometry (1.2.67): milestone roses sit on the
 * ring starting at the top (-90°) and sweeping the full circle. */
private const val GOAL_RING_START_DEGREES = -90.0

private const val GOAL_RING_FULL_DEGREES = 360.0
