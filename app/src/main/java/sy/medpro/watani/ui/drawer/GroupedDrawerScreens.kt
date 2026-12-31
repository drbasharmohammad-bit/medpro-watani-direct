package sy.medpro.watani.ui.drawer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.anki.AnkiFlashcardScreen
import sy.medpro.watani.ui.clinical.AuscultationTrainerScreen
import sy.medpro.watani.ui.clinical.BedsideClinicalTab
import sy.medpro.watani.ui.clinical.BedsideDosingAndIcuSuiteScreen
import sy.medpro.watani.ui.features.AbgLabScreen
import sy.medpro.watani.ui.features.ClinicalCalculatorsExpandedScreen
import sy.medpro.watani.ui.features.EcgTrainerScreen
import sy.medpro.watani.ui.features.LabValuesLabScreen
import sy.medpro.watani.ui.mistakes.MistakesBankScreen
import sy.medpro.watani.ui.offline.OfflineEcgAtlasScreen
import sy.medpro.watani.ui.theme.MaroonPrimary

/**
 * تجميع التبويبات المكررة (28 أكتوبر 2026، بأمر الدكتور):
 * كل فكرة واحدة تحت تبويب واحد باللوحة الجانبية، بلا حذف أي محتوى.
 * الشاشات الداخلية تُستدعى كما هي (بـ Scaffold الخاص بها) فلا يُعاد كتابة
 * محتواها ولا يُحذف منه شيء؛ التبويب العلوي هو فقط بوابة التنقل بينها.
 * الأسماء القديمة ما زالت تعمل كأسماء مستعارة من MainActivity (تفتح المجموعة
 * على التبويب المقابل)، فلا تنكسر روابط الرئيسية.
 */

@Composable
private fun GroupedTabs(
    titles: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onBack: () -> Unit,
    content: @Composable (onBack: () -> Unit) -> Unit
) {
    // 1.2.115: تاريخ تبويبات المجموعة — الرجوع يعود
    // للتبويب السابق الذي كان فيه الطالب قبل الخروج.
    var tabHistory by remember { mutableStateOf<List<Int>>(emptyList()) }
    val stepBack: () -> Unit = {
        if (tabHistory.isNotEmpty()) {
            onSelect(tabHistory.last())
            tabHistory = tabHistory.dropLast(1)
        } else {
            onBack()
        }
    }
    androidx.activity.compose.BackHandler(enabled = tabHistory.isNotEmpty()) {
        stepBack()
    }
    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selected,
            containerColor = MaroonPrimary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            titles.forEachIndexed { index, title ->
                Tab(
                    selected = selected == index,
                    onClick = {
                        if (index != selected) {
                            tabHistory = sy.medpro.watani.ui.host
                                .backStackPush(tabHistory, selected)
                            onSelect(index)
                        }
                    },
                    text = {
                        Text(sy.medpro.watani.data.tr(title),
                            fontWeight = if (selected == index) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) { content(stepBack) }
    }
}

@Composable
fun HeartAuscultationScreen(onBack: () -> Unit, initialTab: Int = 0) {
    var selected by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    GroupedTabs(
        titles = listOf("مدرب تخطيط القلب", "أطلس تخطيط القلب", "مدرب الإصغاء"),
        selected = selected,
        onSelect = { selected = it },
        onBack = onBack
    ) { stepBack ->
        when (selected) {
            0 -> EcgTrainerScreen(onBack = stepBack)
            1 -> OfflineEcgAtlasScreen(onBack = stepBack)
            else -> AuscultationTrainerScreen(onBack = stepBack)
        }
    }
}

/**
 * المختبرات وغازات الدم (إعادة تنظيم لوحة الأدوات، نوفمبر 2026):
 * القيم المرجعية ومفسّر غازات الدم فقط — أجزاء الحاسبات التي كانت هنا
 * انتقلت إلى شاشة «الحاسبات الطبية» الموحّدة، فلا تكرار بين اللوحتين.
 */
@Composable
fun LabsAndAbgScreen(
    onBack: () -> Unit,
    initialTab: Int = 0
) {
    var selected by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    GroupedTabs(
        titles = listOf(
            "مختبر غازات الدم",
            "مختبر القيم المخبرية"
        ),
        selected = selected,
        onSelect = { selected = it },
        onBack = onBack
    ) { stepBack ->
        when (selected) {
            0 -> AbgLabScreen(onBack = stepBack)
            else -> LabValuesLabScreen(onBack = stepBack)
        }
    }
}

/**
 * الحاسبات الطبية الموحّدة (إعادة التنظيم حسب الاختصاص، نوفمبر 2026):
 * شاشة دليل واحدة بلا تبويبات — كل الحاسبات الـ66 مرتبة في 10 فئات
 * حسب الاختصاص الطبي (calcCatalog.kt)، وكل حاسبة تظهر مرة واحدة
 * باسمها ووصف قصير، وتفاصيلها الكاملة داخل شاشتها عند النقر عليها.
 * التوقيع باقٍ للتوافق الخلفي مع روابط MainActivity المستعارة:
 * التبويب 0 يفتح الدليل على أول فئة، والتبويب 1 يفتح الدليل على فئة
 * «صدرية وتنفسية» (فئة CURB-65 ومفسّر غازات الدم)، والتبويب 2 يفتح
 * مباشرة شاشة الألواح السريرية على لوح initialBedsideTab كما كان.
 */
@Composable
fun MedicalCalculatorsScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    initialBedsideTab: BedsideClinicalTab = BedsideClinicalTab.ICU_INFUSIONS
) {
    when (initialTab.coerceIn(0, 2)) {
        2 -> BedsideDosingAndIcuSuiteScreen(
            initialTab = initialBedsideTab,
            onBack = onBack
        )
        1 -> ClinicalCalculatorsExpandedScreen(
            onBack = onBack,
            initialCategory = "صدرية وتنفسية"
        )
        else -> ClinicalCalculatorsExpandedScreen(onBack = onBack)
    }
}

/**
 * 1.2.87 (أمر المالك بالصورة): فُكّ جمع 1.2.82 نهائياً. بطاقات
 * Anki/FSRS الذكية مستقلة تماماً، و«أخطائي» و«المراجعة المتباعدة»
 * و«سجل الاختبارات» كلٌّ بندٌ لحاله بالدرج يفتح شاشته مباشرة —
 * لا شاشة واحدة بتبويبات تجمعها، ولا تبويب بطاقات داخل أخطائي.
 * العناوين القديمة أسماء مستعارة تفتح الشاشة نفسها مباشرة فلا
 * تنكسر روابط الرئيسية والودجت والتنبيهات.
 */
enum class DrawerStudyDestination { FSRS_CARDS, MY_MISTAKES, SPACED_REVIEW, EXAM_HISTORY }

/** Pure resolver — which standalone screen a drawer/title opens. */
fun drawerStudyDestinationForTitle(title: String): DrawerStudyDestination? = when (title) {
    "بطاقات FSRS", "المراجعة الذكية Anki", "المراجعة الذكية Anki - الخاطئة" ->
        DrawerStudyDestination.FSRS_CARDS
    "أخطائي", "بنك أخطائي" -> DrawerStudyDestination.MY_MISTAKES
    "المراجعة المتباعدة" -> DrawerStudyDestination.SPACED_REVIEW
    "سجل الاختبارات", "سجل أخطائي والاختبارات" -> DrawerStudyDestination.EXAM_HISTORY
    else -> null
}

/** Only the «- الخاطئة» alias opens the FSRS cards in wrong-only mode. */
fun fsrsWrongOnlyForTitle(title: String): Boolean =
    title == "المراجعة الذكية Anki - الخاطئة"

/**
 * One standalone destination, rendered directly — no tab bar, no
 * grouping: FSRS cards alone, mistakes bank alone, spaced review
 * (the bank's due session, started at once) alone, exam history
 * alone. The history card for wrong flashcards navigates to the
 * standalone FSRS screen in wrong-only mode.
 */
@Composable
fun DrawerStudyScreen(
    title: String,
    autoStartReview: Boolean,
    onBack: () -> Unit,
    onOpenFsrsWrong: () -> Unit
) {
    when (drawerStudyDestinationForTitle(title)) {
        DrawerStudyDestination.FSRS_CARDS -> key(fsrsWrongOnlyForTitle(title)) {
            AnkiFlashcardScreen(onBack = onBack, wrongOnly = fsrsWrongOnlyForTitle(title))
        }
        DrawerStudyDestination.MY_MISTAKES -> MistakesBankScreen(
            autoStartReview = autoStartReview,
            onBack = onBack,
            title = sy.medpro.watani.data.tr("أخطائي")
        )
        DrawerStudyDestination.SPACED_REVIEW -> MistakesBankScreen(
            autoStartReview = true,
            onBack = onBack,
            title = sy.medpro.watani.data.tr("المراجعة المتباعدة")
        )
        DrawerStudyDestination.EXAM_HISTORY -> WrongAnswersScreen(
            onBack = onBack,
            onOpenAnkiWrong = onOpenFsrsWrong
        )
        null -> Unit
    }
}
