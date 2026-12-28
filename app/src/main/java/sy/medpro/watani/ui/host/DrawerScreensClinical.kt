package sy.medpro.watani.ui.host
import sy.medpro.watani.data.tr

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import sy.medpro.watani.ui.clinical.BedsideClinicalTab
import sy.medpro.watani.ui.ddx.DdxTrainerScreen
import sy.medpro.watani.ui.dosing.DosingDrillsScreen
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.drawer.HeartAuscultationScreen
import sy.medpro.watani.ui.drawer.LabsAndAbgScreen
import sy.medpro.watani.ui.drawer.MedicalCalculatorsScreen
import sy.medpro.watani.ui.ecg.EcgCourseScreen
import sy.medpro.watani.ui.features.EmergencyRoomScreen
import sy.medpro.watani.ui.features.NightShiftSimulatorScreen
import sy.medpro.watani.ui.girls.GirlsCardsScreen
import sy.medpro.watani.ui.girls.GirlsModeUnavailable
import sy.medpro.watani.ui.girls.SelfCareScreen
import sy.medpro.watani.ui.theme.wataniGirlTheme
import sy.medpro.watani.ui.offline.EponymsAtlasScreen
import sy.medpro.watani.ui.offline.SmartStudyPlannerScreen
import sy.medpro.watani.ui.osce.OsceStationsScreen
import sy.medpro.watani.ui.reference.ClinicalAlgorithmsScreen
import sy.medpro.watani.ui.reference.FirstLineDrugsScreen
import sy.medpro.watani.ui.reverse.ReverseTrainerScreen
import sy.medpro.watani.ui.cases.GermanCasesScreen
import sy.medpro.watani.ui.drawer.ContactScreen
import sy.medpro.watani.ui.drawer.ExamSimulationScreen
import sy.medpro.watani.ui.drawer.PrivacyPolicyScreen
import sy.medpro.watani.ui.home.SupportScreen
import sy.medpro.watani.ui.newtools.ForensicToolScreen
import sy.medpro.watani.ui.newtools.OutbreakToolScreen
import sy.medpro.watani.ui.newtools.PoisonToolScreen
import sy.medpro.watani.ui.newtools.AudioCasesToolScreen
import sy.medpro.watani.ui.newtools.RadiologyToolScreen
import sy.medpro.watani.ui.ratecalc.RateCalcScreen
import sy.medpro.watani.ui.tips.TipsRootScreen

@Composable
internal fun TipsScreensHost(
    title: String,
    state: DrawerScreensState,
    actions: DrawerScreensActions
): Boolean {
    when (title) {
            "زوادة الطالب" -> TipsStudentBranch(state, actions)
            // مركز الإعلانات (1.2.70، A2): مدخله من
            // الدرج الجانبي (مجموعة «الأدوات») حصرًا —
            // الدرج قائمة تنقّل قائمة بذاتها، فلا
            // تتكرر بطاقة على الرئيسية ولا بتبويب
            // الأدوات، وتبقى «الإشعارات والتذكير»
            // (إعدادات تنبيهات الجهاز) وجهة منفصلة.
            "مركز الإعلانات" -> sy.medpro.watani.ui.announce.AnnouncementCenterScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الإشعارات والتذكير" -> sy.medpro.watani.ui.notify.NotificationSettingsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "إعدادات الويدجت" -> sy.medpro.watani.ui.widget.WidgetSettingsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الحالات الألمانية" -> GermanCasesScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الدعم النفسي" -> SupportScreen(onBack = { actions.onDrawerScreenChange(null) })
            // Girls section (1.2.75): motivational share cards +
            // self-care corner — Girl mode only (the home cards
            // that open them are hidden unless the Girl theme
            // is on); both screens are local-only, no server.
            // 1.2.77: the route itself is gated here, same
            // render-point pattern as TipsStudentBranch below —
            // outside Girl mode the route shows the unavailable
            // screen instead of the Girls screen.
            "بطاقات تحفيزية" -> GirlsScreensBranch(girlsCards = true, actions)
            "ركن العناية" -> GirlsScreensBranch(girlsCards = false, actions)
            "سياسة الخصوصية والشروط" -> PrivacyPolicyScreen(onBack = { actions.onDrawerScreenChange(null) })
            "التواصل" -> ContactScreen(onBack = { actions.onDrawerScreenChange(null) })
            "التواصل مع الإدارة" -> ContactScreen(onBack = { actions.onDrawerScreenChange(null) })
            "روابط التواصل" -> ContactScreen(onBack = { actions.onDrawerScreenChange(null) })
        else -> return false
    }
    return true
}

/** The Girls branch (1.2.77): the drawer route itself is gated
 * on Girl mode (same render-point pattern as
 * [TipsStudentBranch]) — outside Girl mode the route shows the
 * unavailable screen instead of the Girls screen; both screens
 * self-guard too, so a stale route can never show them. */
@Composable
private fun GirlsScreensBranch(girlsCards: Boolean, actions: DrawerScreensActions) {
    if (wataniGirlTheme()) {
        if (girlsCards) {
            GirlsCardsScreen(onBack = { actions.onDrawerScreenChange(null) })
        } else {
            SelfCareScreen(onBack = { actions.onDrawerScreenChange(null) })
        }
    } else {
        GirlsModeUnavailable(
            title = if (girlsCards) "بطاقات تحفيزية" else "ركن العناية",
            onBack = { actions.onDrawerScreenChange(null) }
        )
    }
}

/** The «student's provisions» branch: the tips section switch
 * gates the drawer screen itself (build 1.2.53), so every entry
 * point (drawer, home card, subject strip, widget) is covered
 * by this one render-point check. */
@Composable
private fun TipsStudentBranch(state: DrawerScreensState, actions: DrawerScreensActions) {
    val context = LocalContext.current
    val tipsDecision = sy.medpro.watani.data.SectionSwitchStore.decision(
        context,
        sy.medpro.watani.data.SectionKey.TIPS,
        sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
    )
    when (tipsDecision) {
        sy.medpro.watani.data.SectionSwitches.EntryDecision.ALLOW ->
            TipsRootScreen(
                onBack = { actions.onDrawerScreenChange(null); actions.onTipsSubjectChange(null) },
                initialSubject = state.tipsInitialSubject
            )
        else -> sy.medpro.watani.ui.tips.TipsLockedScreen(
            needsActivation = tipsDecision ==
                sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION,
            onBack = { actions.onDrawerScreenChange(null); actions.onTipsSubjectChange(null) },
            onActivate = {
                actions.onDrawerScreenChange(null)
                actions.onShowActivationPrompt()
            }
        )
    }
}

@Composable
internal fun ClinicalScreensHost(title: String, actions: DrawerScreensActions): Boolean {
    when (title) {
            "خوارزميات التدبير" -> ClinicalAlgorithmsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الخطوط العلاجية الأولى" -> FirstLineDrugsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "موسوعة المتلازمات" -> EponymsAtlasScreen(onBack = { actions.onDrawerScreenChange(null) })
            "مخطط جدول الدراسة" -> SmartStudyPlannerScreen(onBack = { actions.onDrawerScreenChange(null) })
            // مجموعات 28 أكتوبر: الأسماء القديمة أسماء مستعارة تفتح
            // المجموعة على التبويب المقابل، فلا تنكسر روابط الرئيسية.
            // بناء 1.2.4: مدخل «القلب والإصغاء» صار كورس
            // القلب المصغّر التفاعلي (ECG + إصغاء). الأسماء
            // المستعارة القديمة تحتها تبقى على شاشة التبويبات.
            "القلب والإصغاء" -> EcgCourseScreen(onBack = { actions.onDrawerScreenChange(null) })
            "مدرب تخطيط القلب" -> HeartAuscultationScreen(initialTab = 0, onBack = { actions.onDrawerScreenChange(null) })
            "أطلس تخطيط القلب" -> HeartAuscultationScreen(initialTab = 1, onBack = { actions.onDrawerScreenChange(null) })
            "مدرب الإصغاء" -> HeartAuscultationScreen(initialTab = 2, onBack = { actions.onDrawerScreenChange(null) })
            // إعادة تنظيم لوحة الأدوات (نوفمبر 2026): مجموعتان
            // منفصلتان — «المختبرات وغازات الدم» (غازات + قيم
            // مرجعية) و«الحاسبات الطبية» الموحّدة (موسّعة +
            // سريرية + عناية وجرعات). الأسماء القديمة أسماء
            // مستعارة تفتح المجموعة على التبويب المقابل.
            "المختبرات وغازات الدم" -> LabsAndAbgScreen(onBack = { actions.onDrawerScreenChange(null) })
            "المختبرات والحاسبات" -> LabsAndAbgScreen(onBack = { actions.onDrawerScreenChange(null) })
            "مختبر غازات الدم" -> LabsAndAbgScreen(initialTab = 0, onBack = { actions.onDrawerScreenChange(null) })
            "مختبر القيم المخبرية" -> LabsAndAbgScreen(initialTab = 1, onBack = { actions.onDrawerScreenChange(null) })
        else -> return false
    }
    return true
}

@Composable
internal fun CalculatorsScreensHost(title: String, actions: DrawerScreensActions): Boolean =
    newToolsScreensHost(title, actions) || calculatorsScreensHost(title, actions)

/** The clinical calculators and trainers (no 1.2.83 tools). Split out
 * of [CalculatorsScreensHost] so both hosts stay under the complexity
 * and return-count gates. */
@Composable
private fun calculatorsScreensHost(title: String, actions: DrawerScreensActions): Boolean {
    return when (title) {
        "الحاسبات الطبية", "الحاسبات السريرية الموسعة", "الحاسبات السريرية",
        "حاسبات العناية والسوائل", "الصادات والكلية والأطفال" ->
            medicalCalculatorsScreensHost(title, actions)
        "محطات OSCE" -> { OsceStationsScreen(onBack = { actions.onDrawerScreenChange(null) }); true }
        "مدرب الجرعات" -> { DosingDrillsScreen(onBack = { actions.onDrawerScreenChange(null) }); true }
        "مدرّب التشخيص التفريقي" -> { DdxTrainerScreen(onBack = { actions.onDrawerScreenChange(null) }); true }
        "اقلبها" -> { ReverseTrainerScreen(onBack = { actions.onDrawerScreenChange(null) }); true }
        "غرفة الطوارئ" -> {
            EmergencyRoomScreen(
                onBack = { actions.onDrawerScreenChange(null) },
                onOpenNightShift = { actions.onDrawerScreenChange("محاكاة المناوبة الليلية") }
            )
            true
        }
        "محاكاة المناوبة الليلية" -> {
            NightShiftSimulatorScreen(onBack = { actions.onDrawerScreenChange("غرفة الطوارئ") })
            true
        }
        "محاكاة الامتحان" -> { ExamSimulationScreen(onBack = { actions.onDrawerScreenChange(null) }); true }
        "حاسبة المعدل والمفاضلة" -> { RateCalcScreen(onBack = { actions.onDrawerScreenChange("الملف الشخصي") }); true }
        else -> false
    }
}

/** The five MedicalCalculatorsScreen variants (tab + bedside tab). */
@Composable
private fun medicalCalculatorsScreensHost(title: String, actions: DrawerScreensActions): Boolean {
    when (title) {
            "الحاسبات الطبية" -> MedicalCalculatorsScreen(onBack = { actions.onDrawerScreenChange(null) })
            "الحاسبات السريرية الموسعة" -> MedicalCalculatorsScreen(initialTab = 0, onBack = { actions.onDrawerScreenChange(null) })
            "الحاسبات السريرية" -> MedicalCalculatorsScreen(initialTab = 1, onBack = { actions.onDrawerScreenChange(null) })
            "حاسبات العناية والسوائل" -> MedicalCalculatorsScreen(
                initialTab = 2,
                initialBedsideTab = BedsideClinicalTab.ICU_INFUSIONS,
                onBack = { actions.onDrawerScreenChange(null) }
            )
            "الصادات والكلية والأطفال" -> MedicalCalculatorsScreen(
                initialTab = 2,
                initialBedsideTab = BedsideClinicalTab.RENAL_ANTIBIOTICS,
                onBack = { actions.onDrawerScreenChange(null) }
            )
        else -> return false
    }
    return true
}

/** 1.2.83 — the four server-driven investigation tools
 * (content lives as JSON on the gateway). Split out of
 * [CalculatorsScreensHost] so its branch count stays under
 * the complexity gate. */
@Composable
private fun newToolsScreensHost(title: String, actions: DrawerScreensActions): Boolean {
    val onBack = { actions.onDrawerScreenChange(null) }
    // «راجع أخطائي» on a case reveal opens the real mistakes
    // screen (owner order 2026-12-11) — never a dead exit.
    val onOpenMistakes = { actions.onDrawerScreenChange("أخطائي") }
    when (title) {
        "المحقّق الشرعيّ" -> ForensicToolScreen(onBack = onBack, onOpenMistakes = onOpenMistakes)
        "محقّق الأوبئة" -> OutbreakToolScreen(onBack = onBack, onOpenMistakes = onOpenMistakes)
        "كاشف السموم" -> PoisonToolScreen(onBack = onBack, onOpenMistakes = onOpenMistakes)
        "اعثر على الآفة" -> RadiologyToolScreen(onBack = onBack, onOpenMistakes = onOpenMistakes)
        "حالات سريرية صوتية" -> AudioCasesToolScreen(onBack = onBack, onOpenMistakes = onOpenMistakes)
        else -> return false
    }
    return true
}

/** The unknown-drawer-title fallback (sweep fix M-2). */
@Composable
internal fun UnknownDrawerScreen(title: String, actions: DrawerScreensActions) {
            // Sweep fix M-2: an unknown drawer title
            // used to fall through to the Profile
            // screen, silently masking any mistyped
            // or stale route from a tile, shortcut,
            // widget or notification. Now it logs
            // the offending title and shows an
            // explicit unavailable screen instead.
            android.util.Log.w("WataniDrawer", "Unknown drawer route title: $title")
            DrawerScreenScaffold(title = title, onBack = { actions.onDrawerScreenChange(null) }) { scaffoldPadding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(scaffoldPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("هذه الصفحة غير متاحة حاليًا"))
                }
            }
}
