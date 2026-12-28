@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.firstaid

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidBanksDto
import sy.medpro.watani.data.FirstAidBookletDto
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.Step1BankIndexDto
import sy.medpro.watani.ui.theme.FaHeroCream
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** The bundled data of FaHome (batch 5.4 §3.1(P)). */
internal data class FaHomeData(
    val index1: FirstAidIndexDto?,
    val index2: FirstAidIndexDto?,
    val integration: FirstAidIntegrationDto?,
    val banks: FirstAidBanksDto?,
    val step1BankIndex: Step1BankIndexDto? = null
)

/** The bundled flags of FaHome (batch 5.4 §3.1(P)). */
internal data class FaHomeFlags(
    val dueToday: Int,
    val activated: Boolean
)

/** The navigation callbacks of FaHome (batch 5.4 §3.1(P)). */
internal data class FaHomeNavCallbacks(
    val onOpenPath: (Int) -> Unit,
    val onOpenUnit: (Int, String, Boolean) -> Unit,
    val onOpenIntegration: () -> Unit,
    val onOpenBooklet: (Int, FirstAidBookletDto) -> Unit
)

/** The bank/review callbacks of FaHome (batch 5.4 §3.1(P)). */
internal data class FaHomeBankCallbacks(
    val onOpenBanks: () -> Unit,
    val onOpenDueReview: () -> Unit,
    val onOpenStep1Bank: () -> Unit = {}
)

/** The home's derived stats (batch 5.4): package totals per step,
 * the resume target and the integration link count — computed by
 * [faHomeStats] from the student's own progress trail. */
internal data class FaHomeStats(
    val done1: Int,
    val total1: Int,
    val done2: Int,
    val total2: Int,
    val resumeStep: Int?,
    val resumeUnitId: String?,
    val resumeTitle: String?,
    val linkCount: Int
)

internal fun faHomeStats(
    context: Context,
    data: FaHomeData
): FaHomeStats {
    fun packageStats(step: Int, index: FirstAidIndexDto?): Pair<Int, Int> {
        val units = index?.units.orEmpty()
        val done = units.count { u ->
            u.id != null &&
                FirstAidProgress.isUnitDone(context, step, u.id!!, u.kind == "integration")
        }
        return done to units.size
    }
    fun pathState(step: Int, index: FirstAidIndexDto?): FirstAidAccessRules.PathState {
        val pathIds = index?.units.orEmpty()
            .sortedBy { it.order ?: Int.MAX_VALUE }
            .filter { it.kind != "integration" }
            .mapNotNull { it.id }
        val done = pathIds.filterTo(HashSet()) {
            FirstAidProgress.isUnitDone(context, step, it)
        }
        return FirstAidAccessRules.PathState(pathIds, done)
    }
    val (done1, total1) = packageStats(1, data.index1)
    val (done2, total2) = packageStats(2, data.index2)
    // Resume (1.2.38, item أ): derived from the student's OWN trail —
    // the last unit they actually opened (FirstAidProgress) plus
    // their done sets, via FirstAidAccessRules.resumeTarget.
    val lastOpened = FirstAidProgress.lastOpened(context)
    val resume = FirstAidAccessRules.resumeTarget(
        lastOpened?.first, lastOpened?.second,
        pathState(1, data.index1), pathState(2, data.index2)
    )
    val resumeTitle = resume?.let { r ->
        (if (r.step == 1) data.index1 else data.index2)?.units.orEmpty()
            .firstOrNull { it.id == r.unitId }?.titleAr ?: r.unitId
    }
    return FaHomeStats(
        done1 = done1, total1 = total1,
        done2 = done2, total2 = total2,
        resumeStep = resume?.step,
        resumeUnitId = resume?.unitId,
        resumeTitle = resumeTitle,
        linkCount = data.integration?.count ?: data.integration?.links?.size ?: 0
    )
}

/** The home hero (.hero): maroon gradient, section progress + stats,
 * extracted verbatim from FaHome in batch 5.4. */
@Composable
internal fun FaHomeHero(totalDone: Int, totalUnits: Int, dueToday: Int, linkCount: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(26.dp), clip = false)
            .clip(RoundedCornerShape(26.dp))
            .background(FaColors.MaroonBrush)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Text(sy.medpro.watani.data.tr("قسم التعلّم التفاعلي"),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp, color = FaColors.Gold
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(sy.medpro.watani.data.tr("First Aid"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp, lineHeight = 40.sp, color = FaHeroCream
            )
            Text(sy.medpro.watani.data.tr(" - Med Pro"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp, color = FaColors.GoldSoft,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Text(sy.medpro.watani.data.tr("كورس First Aid بمسارين مترابطين — أساسيات Step 1 وتطبيق Step 2، بترتيب الكتابين وطبقة تكامل بينهما."),
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 12.sp, lineHeight = 19.sp, color = FaColors.HeroTextSoft,
            modifier = Modifier.padding(top = 4.dp)
        )
        FaHomeHeroProgress(totalDone, totalUnits)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            FaHeroStat("$totalDone", "وحدة منجزة", Modifier.weight(1f))
            FaHeroStat("$dueToday", "بطاقة مستحقة اليوم", Modifier.weight(1f))
            FaHeroStat("$linkCount", "رابط تكامل", Modifier.weight(1f))
        }
    }
}

/** The resume/start card shape of the home (.resume and the 1.2.38
 * start card share this layout), extracted from FaHome in batch 5.4. */
@Composable
internal fun FaHomeStartCard(sub: String, title: String, onClick: () -> Unit) {
    FaCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(41.dp)
                    .shadow(6.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(FaColors.Maroon),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.PlayArrow, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    sub,
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.3.sp, color = faMuted()
                )
                Text(sy.medpro.watani.data.tr(title),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp, color = faHeading()
                )
            }
        }
    }
}

/** The integration strip (.integ) of the home, extracted verbatim
 * from FaHome in batch 5.4. */
@Composable
internal fun FaIntegrationStrip(integration: FirstAidIntegrationDto, linkCount: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) listOf(faGoldTint(), faGoldTint())
                    else listOf(sy.medpro.watani.ui.theme.IvoryGradientWarm, faGoldTint())
                )
            )
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr("طبقة التكامل بين الكتابين"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp, color = faGoldDeepText()
            )
            Text(sy.medpro.watani.data.tr("$linkCount رابط مواضيع موثّقًا + " +
                    "${integration.integrationSessions?.step1.orEmpty().size} جلسة Step 1 و" +
                    "${integration.integrationSessions?.step2.orEmpty().size} جلسات Step 2 — جلسات التكامل للمفعّلين بالكود."),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.3.sp, lineHeight = 18.sp,
                color = if (sy.medpro.watani.ui.theme.wataniDarkTheme()) faGoldDeepText() else sy.medpro.watani.ui.theme.FaHeroGoldText
            )
        }
        FaChip("افتح", Color.White, faGoldText())
    }
}

/** The due-flashcards entry card of the home, extracted verbatim
 * from FaHome in batch 5.4. */
@Composable
internal fun FaDueEntryCard(dueToday: Int, onClick: () -> Unit) {
    FaCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("مراجعة البطاقات المستحقة"),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp, color = faHeading()
                )
                Text(sy.medpro.watani.data.tr("$dueToday بطاقة مستحقة اليوم على سلّم تكرار الكورس"),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.3.sp, color = faMuted()
                )
            }
            FaChip("ابدأ المراجعة", faGoldTint(), faGoldText())
        }
    }
}

/** The Step 1 practice bank entry card of the home (1.2.63),
 * extracted verbatim from FaHome in batch 5.4. */
@Composable
internal fun FaStep1BankEntryCard(index: Step1BankIndexDto, onClick: () -> Unit) {
    FaCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
            Text(sy.medpro.watani.data.tr("بنك الأسئلة الأصلي — Step 1"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp, color = faHeading()
            )
            Text(sy.medpro.watani.data.tr("${index.total ?: 0} سؤالًا بالعربية والإنجليزية — تدريب مرتبط بوحدات " +
                    "مسار Step 1 وبنوك مستقلة حسب المواد، بإحصائيات المجاوبين وصور الشرح"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.8.sp, lineHeight = 18.sp, color = faMuted()
            )
        }
    }
}

/** The printed-banks entry card of the home, extracted verbatim
 * from FaHome in batch 5.4. */
@Composable
internal fun FaPrintedBanksEntryCard(banks: FirstAidBanksDto, onClick: () -> Unit) {
    FaCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
            Text(sy.medpro.watani.data.tr("بنوك الكتاب المطبوعة — Step 2"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp, color = faHeading()
            )
            Text(sy.medpro.watani.data.tr("${banks.count ?: BANK_TOTAL_FALLBACK_COUNT} سؤالًا كما هي مطبوعة في خمسة اختبارات (${banks.keyed ?: KEYED_FALLBACK_COUNT} " +
                    "بمفتاح مطبوع، ${banks.unkeyed ?: UNKEYED_FALLBACK_COUNT} بلا مفتاح تُعرض بلا تصحيح آلي)"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.8.sp, lineHeight = 18.sp, color = faMuted()
            )
        }
    }
}

/** The booklet catalog items of the home (header + one row per
 * booklet), extracted verbatim from FaHome in batch 5.4. */
internal fun LazyListScope.faBookletCatalogItems(
    index1: FirstAidIndexDto?,
    index2: FirstAidIndexDto?,
    onOpenBooklet: (Int, FirstAidBookletDto) -> Unit
) {
    val booklets = (index1?.booklets.orEmpty().map { 1 to it } +
        index2?.booklets.orEmpty().map { 2 to it })
    if (booklets.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("الكتيّبات (PDF — تُفتح حسب بوابة وحدتها)"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp, color = faHeading(),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        items(booklets.size) { i ->
            val (bStep, booklet) = booklets[i]
            BookletRow(
                step = bStep,
                booklet = booklet,
                title = bookletDisplayTitle(
                    booklet,
                    (if (bStep == 1) index1 else index2)?.systems.orEmpty()
                )
            ) { onOpenBooklet(bStep, booklet) }
        }
    }
}


internal data class FaHomeItemsData(
    val index1: FirstAidIndexDto?,
    val index2: FirstAidIndexDto?,
    val integration: FirstAidIntegrationDto?,
    val banks: FirstAidBanksDto?,
    val step1BankIndex: Step1BankIndexDto?,
    val dueToday: Int,
    val activated: Boolean,
    val stats: FaHomeStats
)

internal fun LazyListScope.faHomePathAndEntryItems(
    items: FaHomeItemsData,
    nav: FaHomeNavCallbacks,
    bank: FaHomeBankCallbacks
) {
    val stats = items.stats
    // The two paths (.paths / .path).
    item {
        Text(sy.medpro.watani.data.tr("المساران"),
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp, color = faHeading(),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
    if (items.index1 != null) {
        item {
            FaPathCard(
                state = FaPathCardState(badge = "S1", step = 1, done = stats.done1, total = stats.total1),
                detail = FaPathCardDetail(
                    index = items.index1,
                    sub = "الأساسيات: كيمياء حيوية ومناعة وأحياء دقيقة وباثولوجيا وأدوية…",
                    gateNote = if (!items.activated) "أول 3 وحدات بالمسار مجانية — كل ما عداها بالتفعيل" else null
                ),
                onClick = { nav.onOpenPath(1) }
            )
        }
    }
    if (items.index2 != null) {
        item {
            FaPathCard(
                state = FaPathCardState(badge = "S2", step = 2, done = stats.done2, total = stats.total2),
                detail = FaPathCardDetail(
                    index = items.index2,
                    sub = "التطبيق السريري: مدخل ومرجع وتدريب وخروج لكل وحدة",
                    gateNote = if (!items.activated) "أول 3 وحدات بالمسار مجانية — كل ما عداها بالتفعيل" else null
                ),
                onClick = { nav.onOpenPath(2) }
            )
        }
    }

    // Integration strip (.integ).
    if (items.integration != null) {
        item { FaIntegrationStrip(items.integration, stats.linkCount) { nav.onOpenIntegration() } }
    }

    // Due flashcards entry.
    if (items.dueToday > 0) {
        item { FaDueEntryCard(items.dueToday) { bank.onOpenDueReview() } }
    }

    // Step 1 practice bank entry (1.2.63).
    if (items.step1BankIndex != null) {
        item { FaStep1BankEntryCard(items.step1BankIndex) { bank.onOpenStep1Bank() } }
    }

    // Printed banks entry.
    if (items.banks != null) {
        item { FaPrintedBanksEntryCard(items.banks) { bank.onOpenBanks() } }
    }
}

internal fun LazyListScope.faIntegrationSessionItems(
    sessions1: List<String>,
    sessions2: List<String>,
    unitTitleOf: (Int, String) -> String?,
    onOpenUnit: (Int, String) -> Unit
) {
    if (sessions1.isNotEmpty() || sessions2.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("جلسات التكامل (اختبار 25 سؤالًا — للمفعّلين بالكود)"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp, color = faHeading(),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        items(sessions1.size) { i ->
            val id = sessions1[i]
            FaSessionRow("Step 1", id, unitTitleOf(1, id)) { onOpenUnit(1, id) }
        }
        items(sessions2.size) { i ->
            val id = sessions2[i]
            FaSessionRow("Step 2", id, unitTitleOf(2, id)) { onOpenUnit(2, id) }
        }
    }
}

