package sy.medpro.watani.ui.host

import androidx.compose.runtime.Composable
import sy.medpro.watani.ui.drawer.ActivationScreen
import sy.medpro.watani.ui.drawer.BadgesScreen
import sy.medpro.watani.ui.drawer.DailyChallengeScreen
import sy.medpro.watani.ui.drawer.FavoritesScreen
import sy.medpro.watani.ui.drawer.FocusTimerScreen
import sy.medpro.watani.ui.drawer.DrawerStudyScreen
import sy.medpro.watani.ui.drawer.MyNotesScreen
import sy.medpro.watani.ui.drawer.ProfileScreen
import sy.medpro.watani.ui.drawer.StudyGuideScreen
import sy.medpro.watani.ui.drawer.TelegramLinkScreen
import sy.medpro.watani.ui.drawer.WeakPointsScreen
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
        StudyScreensHost(title, viewModel, state, actions) -> Unit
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
            "الملف الشخصي" -> ProfileScreen(
                onBack = { actions.onDrawerScreenChange(null) },
                onOpenRateCalc = { actions.onDrawerScreenChange("حاسبة المعدل والمفاضلة") }
            )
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
internal fun StudyScreensHost(title: String, viewModel: MainViewModel, state: DrawerScreensState, actions: DrawerScreensActions): Boolean {
    when (title) {
            "دليل الدراسة" -> StudyGuideScreen(onBack = { actions.onDrawerScreenChange(null) })
            // 1.2.85 — شاشتا التحديث الكبير المعزولتان.
            "بحث طبي عالمي" -> sy.medpro.watani.ui.medsearch.MedSearchScreen(
                onBack = { actions.onDrawerScreenChange(null) }
            )
            "الكلمات المتقاطعة" -> sy.medpro.watani.ui.crossword.CrosswordScreen(
                onBack = { actions.onDrawerScreenChange(null) }
            )
            // 1.2.87 (أمر المالك): لا جمع ولا تبويبات — كل عنوان
            // يفتح شاشته المستقلة مباشرة (FSRS وحده، أخطائي وحدها،
            // المراجعة المتباعدة وحدها، سجل الاختبارات وحده)،
            // والعناوين القديمة تصل للشاشة نفسها بلا وسيط.
            "بطاقات FSRS", "المراجعة الذكية Anki", "المراجعة الذكية Anki - الخاطئة",
            "أخطائي", "بنك أخطائي", "المراجعة المتباعدة",
            "سجل الاختبارات", "سجل أخطائي والاختبارات" -> DrawerStudyScreen(
                title = title,
                autoStartReview = state.mistakesAutoReview,
                onBack = {
                    actions.onDrawerScreenChange(null)
                    actions.onMistakesAutoReviewChange(false)
                },
                onOpenFsrsWrong = {
                    actions.onDrawerScreenChange("المراجعة الذكية Anki - الخاطئة")
                }
            )
            "التحدي اليومي" -> DailyChallengeScreen(onBack = { actions.onDrawerScreenChange(null) })
            // 1.2.103: «الأسئلة الصعبة» — ليست أداة بعدّاد؛ بوابتها
            // بوابة الوطني نفسها داخل محمّلها (مفتوحة للموقّعين
            // بنافذة الوطني المجانية، وللمفعّلين بعدها).
            "الأسئلة الصعبة" -> sy.medpro.watani.ui.hard.HardQuestionsScreen(
                viewModel = viewModel,
                onBack = { actions.onDrawerScreenChange(null) },
                onOpenActivation = { actions.onDrawerScreenChange("الاشتراك وتفعيل الحساب") }
            )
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
            "ملفاتي المفتوحة" -> sy.medpro.watani.ui.library.PersonalFilesScreen(
                onBack = { actions.onDrawerScreenChange(null) },
                onReaderFullscreenChange = actions.onReaderFullscreenChange
            )
            "سجلّ حالاتي" -> LogbookScreen(onBack = { actions.onDrawerScreenChange(null) })
        else -> return false
    }
    return true
}
