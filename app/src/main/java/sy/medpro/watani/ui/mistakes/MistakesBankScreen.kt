package sy.medpro.watani.ui.mistakes

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import sy.medpro.watani.data.MistakeEntry
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.MistakesSrs
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.errorInk

/** Arabic label for the surface a mistake came from. */
internal fun bankLabel(bank: String): String = when (bank) {
    "questions" -> "البنك"
    "questions_en" -> "البنك (إنجليزي)"
    "dawrat_jami3at" -> "دورات الجامعات"
    "uworld" -> "UWorld"
    "daily" -> "التحدي اليومي"
    "simulator" -> "محاكاة الامتحان"
    "firstaid" -> "First Aid - Med Pro"
    else -> "اختبار"
}

internal fun dueLabel(entry: MistakeEntry, now: Long): String {
    val diff = entry.dueAt - now
    val days = (diff + MistakesSrs.DAY_MS - 1) / MistakesSrs.DAY_MS
    return when {
        entry.mastered -> "تم إتقانه"
        diff <= 0 -> "مستحق للمراجعة الآن"
        days <= 1L -> "يستحق غدًا"
        else -> "يستحق بعد $days أيام"
    }
}

/**
 * «بنك أخطائي» — the personal mistakes bank screen (build 1.2.5).
 * Stats header, per-subject filter chips, the active deck, the
 * mastered list, and the «درّبني الآن» spaced-review session which
 * re-asks items through the SAME shared QuestionCard as every quiz
 * (including the «إظهار الشرح» reveal rule from 1.2.3). Fully local.
 * Batch 5.6: the state holder and panes live in
 * MistakesBankScreenParts.kt; this host keeps the scaffold, the
 * auto-start effect and the clear dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MistakesBankScreen(
    onBack: () -> Unit,
    autoStartReview: Boolean = false,
    title: String = "بنك أخطائي"
) {
    val context = LocalContext.current
    val changes by MistakesBank.changes.collectAsStateWithLifecycle()
    val state = remember { MistakesBankScreenState() }
    LaunchedEffect(Unit) { state.entries = MistakesBank.entries(context) }
    LaunchedEffect(changes) { state.entries = MistakesBank.entries(context) }

    val now = System.currentTimeMillis()
    val dueCount = state.dueCount(now)

    // وصول عميق من زر «ابدأ المراجعة» بتنبيه الأخطاء المستحقة
    // (بناء 1.2.30): جلسة المراجعة تبدأ تلقائيًا مرة واحدة عند
    // وجود مستحقّات فعلًا — نفس طابور زر «درّبني الآن» تمامًا.
    // C10: auto-start the review session once, only when dues exist.
    val shouldAutoStartReview = autoStartReview && !state.autoReviewConsumed && state.sessionItems == null && dueCount > 0
    LaunchedEffect(autoStartReview, state.entries) {
        if (shouldAutoStartReview) {
            state.autoReviewConsumed = true
            state.startSession(MistakesBank.sessionQueue(context = context, subject = null))
        }
    }

    // Back-navigation fix (1.2.22): back steps ONE level — an open
    // review session ends back to the bank list (the same state the
    // in-session «إنهاء الجلسة» button produces); only from the list
    // does back leave the section. Both the system button and the
    // scaffold's top-bar back use this; previously both exited the
    // whole section mid-session.
    val stepBack: () -> Unit = {
        if (state.sessionItems != null) state.sessionItems = null else onBack()
    }
    androidx.activity.compose.BackHandler { stepBack() }

    DrawerScreenScaffold(title = title, onBack = stepBack) { padding ->
        when {
            state.sessionItems != null -> MistakesSessionPane(state, padding)
            state.entries.isEmpty() -> MistakesEmptyPane(padding, onBack)
            else -> MistakesDeckPane(state, padding, now)
        }
    }

    if (state.showClearDialog) {
        AlertDialog(
            onDismissRequest = { state.showClearDialog = false },
            title = { Text(sy.medpro.watani.data.tr("مسح بنك الأخطاء"), fontWeight = FontWeight.Bold) },
            text = { Text(sy.medpro.watani.data.tr("سيتم حذف كل الأخطاء المسجلة وجدولتها نهائياً من هذا الجهاز. لا يمكن التراجع عن هذا الإجراء.")) },
            confirmButton = {
                TextButton(onClick = {
                    MistakesBank.clear(context)
                    state.showClearDialog = false
                    state.subjectFilter = null
                    state.blockFilter = null
                }) { Text(sy.medpro.watani.data.tr("مسح الكل"), color = errorInk(), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { state.showClearDialog = false }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}

@Composable
internal fun StatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp, lineHeight = 33.sp
        )
        Text(sy.medpro.watani.data.tr(label),
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
    }
}
