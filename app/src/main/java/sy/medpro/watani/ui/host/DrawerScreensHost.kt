package sy.medpro.watani.ui.host

import androidx.compose.runtime.Composable
import sy.medpro.watani.ui.drawer.ActivationScreen
import sy.medpro.watani.ui.drawer.BadgesScreen
import sy.medpro.watani.ui.drawer.DailyChallengeScreen
import sy.medpro.watani.ui.drawer.FavoritesScreen
import sy.medpro.watani.ui.drawer.FocusTimerScreen
import sy.medpro.watani.ui.drawer.MyMistakesScreen
import sy.medpro.watani.ui.drawer.MyMistakesTab
import sy.medpro.watani.ui.drawer.MyNotesScreen
import sy.medpro.watani.ui.drawer.ProfileScreen
import sy.medpro.watani.ui.drawer.StudyGuideScreen
import sy.medpro.watani.ui.drawer.TelegramLinkScreen
import sy.medpro.watani.ui.drawer.WeakPointsScreen
import sy.medpro.watani.ui.drawer.myMistakesTabForTitle
import sy.medpro.watani.ui.drawer.myMistakesWrongOnlyForTitle
import sy.medpro.watani.ui.logbook.LogbookScreen
import sy.medpro.watani.ui.saved.SavedQuestionsScreen
import sy.medpro.watani.ui.viewmodel.MainViewModel

/** Drawer-screen dispatch host: tries each screen family in
 * the original order; the unknown-title fallback is last. */
@Composable
internal fun DrawerScreensHost(
    title: String,
    viewModel: MainViewModel,
    state: DrawerScreensState,
    actions: DrawerScreensActions
) {
    when {
        AccountScreensHost(title, viewModel, actions) -> Unit
        StudyScreensHost(title, state, actions) -> Unit
        StudyRecordsHost(title, actions) -> Unit
        TipsScreensHost(title, state, actions) -> Unit
        ClinicalScreensHost(title, actions) -> Unit
        CalculatorsScreensHost(title, actions) -> Unit
        else -> {
            UnknownDrawerScreen(title, actions)
        }
    }
}

@Composable
internal fun AccountScreensHost(title: String, viewModel: MainViewModel, actions: DrawerScreensActions): Boolean {
    when (title) {
            "الملف الشخصي" -> ProfileScreen(onBack = { actions.onDrawerScreenChange(null) })
            "ربط التليجرام" -> TelegramLinkScreen(onBack = { actions.onDrawerScreenChange(null) })
            "ادعُ أصدقاءك" -> sy.medpro.watani.ui.referral.ReferralRoute(onBack = { actions.onDrawerScreenChange(null) })
            "الاشتراك وتفعيل الحساب" -> ActivationScreen(
                onBack = { actions.onDrawerScreenChange(null) },
                onActivationChanged = { viewModel.refreshDownloadedSections() }
            )
        else -> return false
    }
    return true
}

@Composable
internal fun StudyScreensHost(title: String, state: DrawerScreensState, actions: DrawerScreensActions): Boolean {
    when (title) {
            "دليل الدراسة" -> StudyGuideScreen(onBack = { actions.onDrawerScreenChange(null) })
            // 1.2.85 — شاشتا التحديث الكبير المعزولتان.
            "بحث طبي عالمي" -> sy.medpro.watani.ui.medsearch.MedSearchScreen(
                onBack = { actions.onDrawerScreenChange(null) }
            )
            "الكلمات المتقاطعة" -> sy.medpro.watani.ui.crossword.CrosswordScreen(
                onBack = { actions.onDrawerScreenChange(null) }
            )
            // 1.2.82: the merged «أخطائي» — the canonical title
            // and the three pre-merge aliases all land on the same
            // tabbed screen, on the tab the title names (the
            // notification/widget deep link keeps auto-starting
            // the spaced-review session on the review tab).
            "أخطائي", "بنك أخطائي", "سجل أخطائي والاختبارات",
            "المراجعة الذكية Anki", "المراجعة الذكية Anki - الخاطئة",
            "بطاقات FSRS" -> MyMistakesScreen(
                initialTab = myMistakesTabForTitle(title) ?: MyMistakesTab.REVIEW,
                ankiWrongOnly = myMistakesWrongOnlyForTitle(title),
                autoStartReview = state.mistakesAutoReview,
                onBack = {
                    actions.onDrawerScreenChange(null)
                    actions.onMistakesAutoReviewChange(false)
                }
            )
            "التحدي اليومي" -> DailyChallengeScreen(onBack = { actions.onDrawerScreenChange(null) })
            "نقاط الضعف" -> WeakPointsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "مؤقت التركيز" -> FocusTimerScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الإنجازات والأوسمة" -> BadgesScreen(onBack = { actions.onDrawerScreenChange(null) })
        else -> return false
    }
    return true
}

/** 1.2.76: the student's saved records (favorites, saved
 * questions, notes, case logbook) — split out of
 * StudyScreensHost so that host stays under detekt's
 * CyclomaticComplexMethod cap. Same dispatch, same order —
 * only the host changed. */
@Composable
internal fun StudyRecordsHost(title: String, actions: DrawerScreensActions): Boolean {
    when (title) {
            "المفضلة" -> FavoritesScreen(onBack = { actions.onDrawerScreenChange(null) })
            "أسئلتي المحفوظة" -> SavedQuestionsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "ملاحظاتي" -> MyNotesScreen(onBack = { actions.onDrawerScreenChange(null) })
            "سجلّ حالاتي" -> LogbookScreen(onBack = { actions.onDrawerScreenChange(null) })
        else -> return false
    }
    return true
}
