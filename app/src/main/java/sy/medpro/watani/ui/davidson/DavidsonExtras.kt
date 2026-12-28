package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonCheckDto
import sy.medpro.watani.data.DavidsonRelatedDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonTermDto
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.theme.successInk

private const val CHIP_BG_ALPHA = 0.12f
private const val PILL_BG_ALPHA = 0.10f

/**
 * Build 1.2.58 — the unit finale the doctor approved: an
 * in-reading «check yourself» card that sits in the reading
 * flow right after the block that taught its idea, the big
 * chapter case as the unit's finale card, the «related
 * chapters» the book itself cross-references (unproduced ones
 * shown as upcoming course-map destinations, never as links),
 * and the chapter zubda screen — the chapter's own numbers,
 * thresholds and red flags as one quick-review sheet.
 */
@Composable
fun DavCheckCard(
    check: DavidsonCheckDto,
    strings: DavStrings,
    chosen: Int?,
    onChoose: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, GoldAccent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            DavPill(
                strings.checkLabel,
                brandInk().copy(alpha = PILL_BG_ALPHA),
                brandInk()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                check.stem.orEmpty(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = davInk(),
                lineHeight = 22.sp
            )
            Spacer(Modifier.height(8.dp))
            check.options.orEmpty().forEachIndexed { oi, option ->
                DavCheckOption(
                    text = option,
                    answered = chosen != null,
                    isChosen = chosen == oi,
                    isCorrect = check.key == oi,
                    onClick = { onChoose(oi) }
                )
            }
            val picked = chosen
            if (picked != null && !check.explain.isNullOrBlank()) {
                val right = DavidsonAccess.gradeCheck(check, picked)
                Spacer(Modifier.height(6.dp))
                Text(
                    (if (right) strings.correctChoice else strings.wrongChoice) +
                        " — " + check.explain,
                    fontSize = 13.sp,
                    color = if (right) successInk() else errorInk(),
                    lineHeight = 19.sp
                )
            }
        }
    }
}

/** One check option: neutral until answered, then the key
 * turns green and a wrong pick turns red (the case rule). */
@Composable
private fun DavCheckOption(
    text: String,
    answered: Boolean,
    isChosen: Boolean,
    isCorrect: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        answered && isCorrect -> SuccessGreen
        answered && isChosen -> ErrorRed
        else -> null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    answered && isCorrect -> SuccessGreen.copy(alpha = CHIP_BG_ALPHA)
                    answered && isChosen -> ErrorRed.copy(alpha = CHIP_BG_ALPHA)
                    else -> MaterialTheme.colorScheme.background
                }
            )
            .then(
                if (borderColor != null) {
                    Modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .clickable(enabled = !answered) { onClick() }
            .padding(12.dp)
    ) {
        Text(sy.medpro.watani.data.tr(text), fontSize = 14.sp, color = davInk())
    }
}

/** The finale card that opens the big chapter case. */
@Composable
fun DavFinaleCaseCard(strings: DavStrings, stepsCount: Int, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(strings.finaleTitle),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent
            )
            Spacer(Modifier.height(6.dp))
            Text(
                strings.bigCaseTile,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextOnDark
            )
            Spacer(Modifier.height(4.dp))
            Text(
                strings.stepsLabel(stepsCount),
                fontSize = 12.5.sp,
                color = TextOnDark
            )
        }
    }
}

/** The chapters the book itself cross-references from this
 * one. A produced chapter navigates to its unit; an
 * unproduced one is an upcoming course-map destination —
 * shown, never linked. */
@Composable
fun DavRelatedSection(
    related: List<DavidsonRelatedDto>,
    strings: DavStrings,
    onOpenUnit: (String) -> Unit
) {
    Column {
        Text(sy.medpro.watani.data.tr(strings.relatedTitle),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = brandInk()
        )
        Spacer(Modifier.height(2.dp))
        Text(strings.relatedSub, fontSize = 12.5.sp, color = davMuted())
        Spacer(Modifier.height(10.dp))
        for (entry in related) {
            DavRelatedCard(entry = entry, strings = strings, onOpenUnit = onOpenUnit)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DavRelatedCard(
    entry: DavidsonRelatedDto,
    strings: DavStrings,
    onOpenUnit: (String) -> Unit
) {
    val unitId = entry.unitId?.takeIf { it.isNotBlank() }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (unitId != null) Modifier.clickable { onOpenUnit(unitId) } else Modifier)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    strings.chapterLabel(entry.chapter ?: 0),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = goldInk()
                )
                Spacer(Modifier.weight(1f))
                if (unitId == null) {
                    DavPill(
                        strings.relatedUpcoming,
                        GoldAccent.copy(alpha = PILL_BG_ALPHA),
                        goldInk()
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                entry.title.orEmpty(),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = davInk()
            )
            val note = entry.note
            if (!note.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(note, fontSize = 13.sp, color = davMuted(), lineHeight = 19.sp)
            }
        }
    }
}

/** The chapter zubda: one quick-review sheet of the chapter's
 * own numbers, thresholds, time windows and red flags. */
@Composable
fun DavidsonZubdaScreen(store: DavidsonStore, lang: String, unitId: String, onBack: () -> Unit) {
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    var reloadTick by remember(lang, unitId) { mutableStateOf(0) }
    var term by remember { mutableStateOf<DavidsonTermDto?>(null) }
    LaunchedEffect(lang, unitId, reloadTick) {
        failed = false; unit = null
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(title = strings.zubdaHeading, onBack = onBack)
        when {
            failed -> DavRetryBlock(strings.loadFailedUnit, strings.retry) { reloadTick++ }
            unit == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(unit!!.zubda.orEmpty()) { section ->
                    DavZubdaSectionCard(
                        heading = section.heading.orEmpty(),
                        points = section.points.orEmpty(),
                        terms = unit!!.terms.orEmpty()
                    ) { term = it }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            }
        }
    }
    term?.let { DavTermDialog(it, strings) { term = null } }
}

@Composable
private fun DavZubdaSectionCard(
    heading: String,
    points: List<String>,
    terms: List<DavidsonTermDto>,
    onTerm: (DavidsonTermDto) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(heading),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = goldInk()
            )
            Spacer(Modifier.height(8.dp))
            for (point in points) {
                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(GoldAccent)
                    )
                    Spacer(Modifier.width(10.dp))
                    DavTermText(point, terms, 14.sp, davInk(), onTerm)
                }
            }
        }
    }
}
