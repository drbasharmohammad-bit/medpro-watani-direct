package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.FirstAidBookletDto
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.FirstAidUnitLinkDto
import sy.medpro.watani.data.FirstAidUnitPackageDto
import sy.medpro.watani.ui.theme.FaColors
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/**
 * Unit-home family of the FirstAid unit player (Wave 5 cluster
 * 5 batch 5.3: extracted from FirstAidUnitPlayer.kt for its
 * Cyclomatic/LongMethod/LongParameterList cures). 03-unit home:
 * header + the step timeline + booklet button + flashcards card
 * + integration links. The home is a slim LazyColumn host; each
 * item is a LazyListScope child below, bodies verbatim.
 */

/** Home inputs of the unit player (§3.1 (P) cure). */
data class FaUnitHomeState(
    val step: Int,
    val isSession: Boolean,
    val pack: FirstAidUnitPackageDto,
    val title: String,
    val progressTick: Int
)

/** Index/integration inputs of the unit home. */
data class FaUnitHomeLinks(
    val index: FirstAidIndexDto,
    val integration: FirstAidIntegrationDto?
)

/** Navigation callbacks of the unit home. */
data class FaUnitHomeNav(
    val unitTitleOf: (Int, String) -> String?,
    val onBack: () -> Unit,
    val onOpenUnit: (Int, String, Boolean) -> Unit
)

/** Action callbacks of the unit home. */
data class FaUnitHomeActions(
    val onStage: (FaStage) -> Unit,
    val onOpenBooklet: (FirstAidBookletDto) -> Unit,
    val onBankAction: () -> Unit
)

/** Progress snapshot the step list is built from. */
data class FaProgressSnapshot(
    val preDone: Boolean,
    val trainDone: Boolean,
    val exitFraction: Double?,
    val exitDone: Boolean
)

@Composable
internal fun FaUnitHome(
    state: FaUnitHomeState,
    links: FaUnitHomeLinks,
    bankActionLabel: String?,
    nav: FaUnitHomeNav,
    actions: FaUnitHomeActions
) {
    val context = LocalContext.current
    val pack = state.pack
    val meta = pack.unit
    val unitId = meta?.id ?: ""
    val srsChanges by FirstAidSrs.changes.collectAsStateWithLifecycle()
    val unitDue = remember(srsChanges, state.progressTick, unitId) {
        val keys = pack.flashcards.orEmpty().indices.map { FirstAidSrs.cardKey(unitId, it) }
        FirstAidSrs.dueCount(context, keys)
    }

    // Stage states from the account-bound progress store.
    val preDone = remember(state.progressTick) { FirstAidProgress.isPrecheckDone(context, unitId) }
    val trainDone = remember(state.progressTick) { FirstAidProgress.isTrainingDone(context, unitId) }
    val exitFraction = remember(state.progressTick) { FirstAidProgress.exitBestFraction(context, unitId) }
    val exitDone = exitFraction != null && exitFraction >= FirstAidProgressRules.EXIT_PASS_THRESHOLD

    val steps = faUnitSteps(
        step = state.step,
        isSession = state.isSession,
        pack = pack,
        progress = FaProgressSnapshot(preDone, trainDone, exitFraction, exitDone)
    )
    val systemBooklet = remember(links.index, meta?.section) {
        bookletForSystem(links.index, meta?.section, meta?.sectionEn)
    }
    val unitLinks = links.integration?.byUnit?.get(unitId).orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(faReadingBackground()),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        faUnitHeaderItem(state, unitId, nav)
        faUnitFlowItem(steps, actions.onStage)
        faUnitBankItem(bankActionLabel, actions.onBankAction)
        faUnitBookletItem(systemBooklet, actions.onOpenBooklet)
        faUnitFlashcardsItem(pack, unitDue, actions.onStage)
        faUnitLinksItem(unitLinks, nav)
        faUnitTopicsItem(pack)
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

/** The step timeline rows of the unit home, verbatim builder
 * from FaUnitHome. */
internal fun faUnitSteps(
    step: Int,
    isSession: Boolean,
    pack: FirstAidUnitPackageDto,
    progress: FaProgressSnapshot
): List<FaStepRowData> {
    val preDone = progress.preDone
    val trainDone = progress.trainDone
    val exitFraction = progress.exitFraction
    val exitDone = progress.exitDone
val steps = mutableListOf<FaStepRowData>()
if (isSession) {
    steps += FaStepRowData(
        FaStage.TRAINING, "اختبار الجلسة",
        "${pack.quiz.orEmpty().size} سؤالًا — جلسة تكامل للمفعّلين بالكود",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجزة" else "ابدأ"
    )
} else if (step == 2) {
    steps += FaStepRowData(
        FaStage.PRECHECK, "اختبار المدخل",
        "${pack.precheck.orEmpty().size} أسئلة تقيس جاهزيتك قبل بدء الوحدة",
        if (preDone) FaStepState.DONE else FaStepState.NOW,
        if (preDone) "منجز" else "ابدأ"
    )
    steps += FaStepRowData(
        FaStage.REFERENCE, "المرجع",
        "نص الدروس كاملًا مع صناديق «اشرحها ببساطة» وجداول المقارنة",
        FaStepState.NOW, "اقرأ"
    )
    steps += FaStepRowData(
        FaStage.TRAINING, "التدريب",
        "${pack.quiz.orEmpty().size} سؤالًا سريريًا بتغذية راجعة فورية",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجز" else "ابدأ"
    )
    steps += FaStepRowData(
        FaStage.EXIT, "اختبار الخروج",
        // 1.2.38: the exit check is openable directly like every
        // stage (no hard locks); ≥60% stays the DEFINITION of
        // completing the unit, not an opening gate.
        "${pack.exitcheck.orEmpty().size} أسئلة · موقوت ${FA_EXIT_TIME_SECONDS / SECONDS_PER_MINUTE} دقائق · النجاح بـ60% فأكثر يُحسب إتمامًا للوحدة",
        when {
            exitDone -> FaStepState.DONE
            else -> FaStepState.NOW
        },
        when {
            exitDone -> "ناجح ${((exitFraction ?: 0.0) * PERCENT_FACTOR).toInt()}%"
            else -> "ابدأ"
        }
    )
} else {
    steps += FaStepRowData(
        FaStage.REFERENCE, "المرجع",
        "نص الدروس كاملًا مع صناديق «اشرحها ببساطة» والأشكال بأماكنها",
        FaStepState.NOW, "اقرأ"
    )
    steps += FaStepRowData(
        FaStage.TRAINING, "التدريب",
        "${pack.quiz.orEmpty().size} سؤالًا بتغذية راجعة فورية — إتمام التدريب يُحسب إتمامًا للوحدة، وكل المراحل قابلة للفتح مباشرة",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجز" else "ابدأ"
    )
}
if (pack.interactive != null) {
    steps += FaStepRowData(
        FaStage.INTERACTIVE, "التفاعليات",
        "حالة متفرعة وتمارين ترتيب وجداول مقارنة",
        FaStepState.NOW, "العب"
    )
}
if (pack.glossary.orEmpty().isNotEmpty()) {
    steps += FaStepRowData(
        FaStage.GLOSSARY, "القاموس",
        "${pack.glossary.orEmpty().size} مصطلحًا بمقابله الإنجليزي وشرحه",
        FaStepState.NOW, "تصفح"
    )
}
    return steps
}

/** The header item of the unit home, verbatim. */
internal fun LazyListScope.faUnitHeaderItem(
    state: FaUnitHomeState,
    unitId: String,
    nav: FaUnitHomeNav
) {
    val pack = state.pack
    val meta = pack.unit
    val step = state.step
    val title = state.title
item {
    FaScreenHeader(
        title = meta?.sectionAr ?: "Step $step",
        subtitle = "Step $step" + (meta?.sourceSpan?.let { " · $it" } ?: ""),
        onBack = nav.onBack
    )
    Text(
        meta?.sectionEn ?: "",
        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp, color = FaColors.Gold
    )
    Text(
        title,
        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 19.5.sp, lineHeight = 29.sp, color = faHeading(),
        modifier = Modifier.padding(top = 4.dp)
    )
    Row(
        modifier = Modifier.padding(top = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        FaChip(meta?.code ?: unitId, faChipCodeBg(), faCodeText())
        if (pack.flashcards.orEmpty().isNotEmpty()) {
            FaChip("${pack.flashcards.orEmpty().size} بطاقة", faGoldTint(), faGoldText())
        }
        FaChip("تعمل دون اتصال", faGreenTint(), faGreenText())
    }
}
}

/** The flow timeline item of the unit home, verbatim. */
internal fun LazyListScope.faUnitFlowItem(
    steps: List<FaStepRowData>,
    onStage: (FaStage) -> Unit
) {
item {
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 16.dp)) {
            steps.forEachIndexed { i, row ->
                FaFlowStep(
                    number = i + 1,
                    r = row,
                    last = i == steps.lastIndex,
                    onClick = { onStage(row.stage) }
                )
            }
        }
    }
}
}

/** The UWorld bank-practice item of the unit home (1.2.63),
 * verbatim. */
internal fun LazyListScope.faUnitBankItem(
    bankActionLabel: String?,
    onBankAction: () -> Unit
) {
if (bankActionLabel != null) {
    item {
        FaCard(modifier = Modifier.fillMaxWidth(), onClick = onBankAction) {
            Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
                Text(
                    bankActionLabel,
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp, color = faHeading()
                )
                Text(
                    "أسئلة من بنك UWorld — بإحصائيات المجاوبين وصور الشرح الأصلية",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.8.sp, color = faMuted()
                )
            }
        }
    }
}
}

/** The booklet item of the unit home, verbatim. */
internal fun LazyListScope.faUnitBookletItem(
    systemBooklet: FirstAidBookletDto?,
    onOpenBooklet: (FirstAidBookletDto) -> Unit
) {
if (systemBooklet != null) {
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, androidx.compose.foundation.shape.RoundedCornerShape(20.dp), clip = false)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                .background(FaColors.MaroonMidBrush)
                .clickable { onOpenBooklet(systemBooklet) }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.MenuBook, contentDescription = null,
                    tint = FaColors.GoldSoft, modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "كتيّب هذا النظام (PDF)",
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp, color = Color.White
                )
                Text(
                    "متاح دائمًا بجانب المسار — يُنزَّل عند أول فتح ويُقرأ بقارئ التطبيق",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.3.sp, color = FaColors.HeroTextSoft
                )
            }
            Icon(
                Icons.Filled.Download, contentDescription = null,
                tint = FaColors.GoldSoft, modifier = Modifier.size(20.dp)
            )
        }
    }
}
}

/** The flashcards item of the unit home, verbatim. */
internal fun LazyListScope.faUnitFlashcardsItem(
    pack: FirstAidUnitPackageDto,
    unitDue: Int,
    onStage: (FaStage) -> Unit
) {
if (pack.flashcards.orEmpty().isNotEmpty()) {
    item {
        FaCard(modifier = Modifier.fillMaxWidth(), onClick = { onStage(FaStage.FLASHCARDS) }) {
            Row(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(13.dp))
                        .background(faGoldTint()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Style, contentDescription = null,
                        tint = faGoldText(), modifier = Modifier.size(21.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "بطاقات الوحدة",
                        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp, color = faHeading()
                    )
                    Text(
                        if (unitDue > 0) "$unitDue بطاقة مستحقة اليوم من هذه الوحدة"
                        else "مراجعة متباعدة بسلّم الكورس نفسه",
                        fontFamily = NotoSansArabicFontFamily,
                        fontSize = 11.3.sp, color = faMuted()
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp))
                        .background(FaColors.Maroon)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "ابدأ", fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                        fontSize = 12.3.sp, color = Color.White
                    )
                }
            }
        }
    }
}
}

/** The integration-links item of the unit home, verbatim. */
internal fun LazyListScope.faUnitLinksItem(
    links: List<FirstAidUnitLinkDto>,
    nav: FaUnitHomeNav
) {
if (links.isNotEmpty()) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                "روابط التكامل — وحدات مرتبطة في الكتاب الآخر",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp, color = faHeading()
            )
            links.forEach { link ->
                val targetId = link.targetUnit ?: return@forEach
                val targetStep = link.targetStep ?: return@forEach
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(13.dp))
                        .background(faGoldTint())
                        .clickable { nav.onOpenUnit(targetStep, targetId, false) }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.PlayArrow, contentDescription = null,
                        tint = FaColors.Gold, modifier = Modifier.size(17.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            link.topicAr ?: link.topicEn ?: targetId,
                            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                            fontSize = 12.3.sp, color = faAccentText()
                        )
                        Text(
                            "Step $targetStep — ${nav.unitTitleOf(targetStep, targetId) ?: targetId}",
                            fontFamily = NotoSansArabicFontFamily,
                            fontSize = 11.3.sp, color = faMuted()
                        )
                    }
                }
            }
        }
    }
}
}

/** The Watani-topics item of the unit home, verbatim. */
internal fun LazyListScope.faUnitTopicsItem(pack: FirstAidUnitPackageDto) {
val topics = pack.wataniTopics.orEmpty()
if (topics.isNotEmpty()) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                "مواضيع البنك المرتبطة",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp, color = faHeading()
            )
            topics.forEach { topic ->
                Text(
                    "• ${topic.subject ?: ""} — ${topic.topic ?: ""}",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = faMuted()
                )
            }
        }
    }
}
}

internal fun FaFlowStep(
    number: Int,
    r: FaStepRowData,
    last: Boolean,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            FaFlowStepDisc(number = number, r = r)
            Column(modifier = Modifier.weight(1f).padding(top = 1.dp)) {
                Text(
                    r.label,
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = faHeading()
                )
                Text(
                    r.desc,
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.8.sp, lineHeight = 18.5.sp, color = faMuted()
                )
                if (r.barFraction != null) {
                    FaProgressBar(
                        fraction = r.barFraction,
                        modifier = Modifier.width(130.dp).padding(top = 7.dp)
                    )
                }
            }
            FaFlowStepStateChip(r)
                fg = when (r.state) {
                    FaStepState.DONE -> faGreenText()
                    FaStepState.NOW -> faCodeText()
                    FaStepState.NEXT -> faCodeText()
                },
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (!last) {
            Box(
                modifier = Modifier
                    .padding(start = 18.dp, top = 2.dp, bottom = 2.dp)
                    .width(2.dp).height(13.dp)
                    .background(if (sy.medpro.watani.ui.theme.wataniDarkTheme()) sy.medpro.watani.ui.theme.DarkMaroonOutline
                        else sy.medpro.watani.ui.theme.UnitDividerWarm)
            )
        }
    }
}
