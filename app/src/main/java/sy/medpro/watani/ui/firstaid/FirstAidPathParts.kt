package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidUnitSummaryDto
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** The path screen's overall progress card (.overall), extracted
 * verbatim from FirstAidPathScreen in batch 5.4. */
@Composable
internal fun FaPathProgressCard(doneCount: Int, total: Int, currentSystemAr: String?) {
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("تقدّم المسار"),
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, color = faHeading()
                )
                Text(sy.medpro.watani.data.tr(if (doneCount >= total && total > 0) {
                        "أكملت المسار كاملًا — أحسنت"
                    } else {
                        "أكملت $doneCount من $total وحدة" +
                            (currentSystemAr?.let { " · الآن: $it" } ?: "")
                    }),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.sp, color = faMuted()
                )
                FaProgressBar(
                    fraction = if (total == 0) 0f else doneCount.toFloat() / total,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }
            Text(sy.medpro.watani.data.tr("${if (total == 0) 0 else (doneCount * PERCENT_FACTOR) / total}%"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp, color = faAccentText()
            )
        }
    }
}

/** The systems list of the path screen (wide = two columns, narrow =
 * one), extracted verbatim from FirstAidPathScreen in batch 5.4. */
/** Three columns at >=840 dp (see the comment below). */
private const val PATH_COLUMNS_EXPANDED: Int = 3

// 1.2.75: the 6 params ARE the section (the systems + the two
// layout flags + the path context, flags and callbacks); it is
// one LazyListScope extension extracted verbatim from the
// screen, and its params are its contract.
@Suppress("LongParameterList")
internal fun LazyListScope.faSystemItems(
    systems: List<sy.medpro.watani.data.FirstAidSystemDto>,
    wide: Boolean,
    expanded: Boolean,
    context: FaPathContext,
    flags: FaPathFlags,
    callbacks: FaPathCallbacks
) {
    // Tablet 1.2.75: three columns at ≥840 dp, two at ≥600 dp,
    // one on phones — the Path destination already runs under
    // the wider CONTENT_MAX cap, so the third column has room.
    val columns = when {
        expanded -> PATH_COLUMNS_EXPANDED
        wide -> 2
        else -> 1
    }
    if (columns > 1) {
        val rows = systems.chunked(columns)
        items(rows.size) { rowIndex ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                rows[rowIndex].forEach { system ->
                    Box(modifier = Modifier.weight(1f)) {
                        FaSystemBlock(context, flags, system, callbacks)
                    }
                }
                repeat(columns - rows[rowIndex].size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        items(systems.size) { i ->
            FaSystemBlock(context, flags, systems[i], callbacks)
        }
    }
}

/** A system block's header row, extracted verbatim from FaSystemBlock
 * in batch 5.4. */
@Composable
internal fun FaSystemHeader(
    system: sy.medpro.watani.data.FirstAidSystemDto,
    unitCount: Int,
    doneInSystem: Int,
    hasBooklet: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            system.sectionAr ?: system.sectionEn ?: system.code ?: "",
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp, color = faHeading(),
            modifier = Modifier.weight(1f)
        )
        Text(sy.medpro.watani.data.tr("$unitCount وحدات" + if (doneInSystem > 0) " · أكملت $doneInSystem" else ""),
            fontFamily = NotoSansArabicFontFamily, fontSize = 11.sp, color = faMuted()
        )
        if (hasBooklet) {
            FaChip("كتيّب PDF", faGoldTint(), faGoldText())
        }
    }
}

/** A level row's number/check disc, extracted verbatim from
 * FaLevelRow in batch 5.4. */
@Composable
internal fun FaLevelDisc(status: FirstAidProgressRules.UnitStatus, isNow: Boolean, position: Int) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                when (status) {
                    FirstAidProgressRules.UnitStatus.DONE -> FaColors.Maroon
                    else ->
                        if (isNow) Color.White
                        else if (sy.medpro.watani.ui.theme.wataniDarkTheme()) sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
                        else sy.medpro.watani.ui.theme.RoseSurfaceVariant
                }
            )
            .then(
                // .lvl.now .st in the design: white disc with a
                // 2dp gold ring.
                if (isNow) {
                    Modifier.border(2.dp, FaColors.Gold, CircleShape)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            FirstAidProgressRules.UnitStatus.DONE -> Icon(
                Icons.Filled.Check, contentDescription = null,
                tint = Color.White, modifier = Modifier.size(19.dp)
            )
            else -> Text(sy.medpro.watani.data.tr("$position"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                fontSize = 13.5.sp, color = if (isNow) FaColors.Maroon else faAccentText()
            )
        }
    }
}

/** A level row's trailing status chip, extracted verbatim from
 * FaLevelRow in batch 5.4. */
@Composable
internal fun FaLevelChip(
    status: FirstAidProgressRules.UnitStatus,
    needsActivation: Boolean,
    isNow: Boolean,
    isSuggestedNext: Boolean
) {
    when {
        status == FirstAidProgressRules.UnitStatus.DONE ->
            FaChip("مكتمل", faGreenTint(), faGreenText())
        needsActivation ->
            FaChip("بالتفعيل", faGoldTint(), faGoldText())
        isNow ->
            FaChip("جارٍ الآن", faGoldTint(), faGoldText())
        isSuggestedNext ->
            FaChip("التالي المقترح", faGoldTint(), faGoldText())
    }
}

internal data class FaPathDerived(
    val units: List<FirstAidUnitSummaryDto>,
    val byId: Map<String?, FirstAidUnitSummaryDto>,
    val sessionIds: Set<String>,
    val pathIds: List<String>,
    val doneCount: Int,
    val suggestedNextId: String?,
    val currentSystemAr: String?
)

@Composable
internal fun rememberFaPathDerived(
    step: Int,
    index: FirstAidIndexDto,
    context: android.content.Context
): FaPathDerived {
    val units = remember(index) { index.units.orEmpty().sortedBy { it.order ?: Int.MAX_VALUE } }
    val byId = remember(units) { units.associateBy { it.id } }
    val sessionIds = remember(units) {
        units.filter { it.kind == "integration" }.mapNotNull { it.id }.toSet()
    }
    val pathIds = remember(units) {
        units.filter { it.kind != "integration" }.mapNotNull { it.id }
    }
    val doneCount = remember(units) {
        pathIds.count { FirstAidProgress.isUnitDone(context, step, it) }
    }
    // Advisory only (1.2.38): the first undone path unit is the
    // SUGGESTED next — it never gates anything.
    val suggestedNextId = remember(units, doneCount) {
        pathIds.firstOrNull { !FirstAidProgress.isUnitDone(context, step, it) }
    }
    val currentSystemAr = remember(units, doneCount) {
        val nextId = pathIds.firstOrNull { !FirstAidProgress.isUnitDone(context, step, it) }
        nextId?.let { byId[it]?.sectionAr }
    }
    return FaPathDerived(units, byId, sessionIds, pathIds, doneCount, suggestedNextId, currentSystemAr)
}
