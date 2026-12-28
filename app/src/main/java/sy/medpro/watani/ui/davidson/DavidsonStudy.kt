package sy.medpro.watani.ui.davidson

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.data.DavidsonCardDto
import sy.medpro.watani.data.DavidsonCaseStepDto
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonLayerItemDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.featuredCardBackground
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.theme.brandInk

private const val CHIP_BG_ALPHA = 0.12f

/**
 * Build 1.2.57 — the study screens behind the track home and
 * the unit player: a chapter layer (its title read from the
 * layer file itself, never hardcoded), the review flashcards,
 * the branching case with per-choice feedback, and the exit
 * test under the First Aid pass rule (60%, recorded through
 * the store). Opening a layer item marks it seen, answering a
 * case step records it — both feed the journey progress.
 */
@Composable
fun DavidsonLayerScreen(
    store: DavidsonStore,
    lang: String,
    file: String,
    chapter: Int? = null,
    onBack: () -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    var layer by remember(lang, file) { mutableStateOf<DavidsonLayerDto?>(null) }
    var failed by remember(lang, file) { mutableStateOf(false) }
    var reloadTick by remember(lang, file) { mutableStateOf(0) }
    var openGlobal by remember(lang, file, chapter) { mutableStateOf(-1) }
    var seen by remember(lang, file) { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(lang, file, reloadTick) {
        failed = false; layer = null
        val loaded = withContext(Dispatchers.IO) { store.loadLayer(lang, file) }
        if (loaded == null) {
            failed = true
        } else {
            layer = loaded
            seen = store.seenLayerItems(lang, file)
            store.recordLastStop(lang, "layer|" + file + "|" + loaded.title.orEmpty())
        }
    }
    // Build 1.2.60: a chapter's layer shows only that
    // chapter's items (the file accumulates every chapter);
    // seen/open state is keyed by the GLOBAL item index, so
    // filtering never renumbers progress.
    val visible = layer?.let { DavidsonAccess.layerItemsForChapter(it, chapter) }.orEmpty()
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(title = layer?.title ?: davLayerFallback(strings, file), onBack = onBack)
        when {
            failed -> DavRetryBlock(strings.layerUnavailable, strings.retry) { reloadTick++ }
            layer == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visible) { entry ->
                    val global = entry.index
                    DavLayerItemCard(
                        item = entry.value,
                        seen = global in seen,
                        open = openGlobal == global,
                        onToggle = {
                            openGlobal = if (openGlobal == global) -1 else global
                            if (openGlobal == global) {
                                store.markLayerItemSeen(lang, file, global)
                                seen = store.seenLayerItems(lang, file)
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            }
        }
    }
}

private fun davLayerFallback(strings: DavStrings, file: String): String = when (file) {
    DavidsonAccess.PROBLEMS_FILE -> strings.problemsTitle
    DavidsonAccess.SKILLS_FILE -> strings.skillsTitle
    else -> strings.emergencyRowTitle
}

@Composable
private fun DavLayerItemCard(item: DavidsonLayerItemDto, seen: Boolean, open: Boolean, onToggle: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onToggle() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title.orEmpty(),
                    modifier = Modifier.weight(1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = davInk()
                )
                if (seen) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = successInk(),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (open && !item.text.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr(item.text), fontSize = 14.sp, color = davInk(), lineHeight = 21.sp)
            }
        }
    }
}

@Composable
fun DavidsonCardsScreen(store: DavidsonStore, lang: String, unitId: String, onBack: () -> Unit) {
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    var reloadTick by remember(lang, unitId) { mutableStateOf(0) }
    LaunchedEffect(lang, unitId, reloadTick) {
        failed = false; unit = null
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(title = strings.cardsHeading, onBack = onBack)
        // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
        val mediumWidth = isMediumWidth()
        when {
            failed -> DavRetryBlock(strings.loadFailedUnit, strings.retry) { reloadTick++ }
            unit == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Tablet 1.2.75: two flashcards per row at ≥600 dp.
                if (mediumWidth) {
                    val rows = unit!!.cards.orEmpty().withIndex().chunked(2)
                    itemsIndexed(
                        rows,
                        key = { _, row ->
                            val first = row.first()
                            "${first.value.front ?: "card"}-${first.index}"
                        }
                    ) { _, row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { indexed ->
                                // Keyed so each card's flipped state
                                // stays with its own card.
                                key(indexed.index) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        DavFlashCard(card = indexed.value, strings = strings)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(
                        unit!!.cards.orEmpty(),
                        key = { index, card -> "${card.front ?: "card"}-$index" }
                    ) { _, card -> DavFlashCard(card = card, strings = strings) }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            }
        }
    }
}

@Composable
private fun DavFlashCard(card: DavidsonCardDto, strings: DavStrings) {
    var flipped by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (flipped) featuredCardBackground() else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth().clickable { flipped = !flipped }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                if (flipped) card.back.orEmpty() else card.front.orEmpty(),
                fontSize = 15.sp,
                color = davInk(),
                lineHeight = 22.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(strings.tapToFlip, fontSize = 11.5.sp, color = davMuted())
        }
    }
}

@Composable
fun DavidsonCaseScreen(
    store: DavidsonStore,
    lang: String,
    unitId: String,
    big: Boolean = false,
    onBack: () -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    var reloadTick by remember(lang, unitId) { mutableStateOf(0) }
    var chosen by remember(lang, unitId, big) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    LaunchedEffect(lang, unitId, reloadTick) {
        failed = false; unit = null
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    val caseData = if (big) unit?.bigCase else unit?.case
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(
            title = caseData?.title ?: if (big) strings.bigCaseTile else strings.caseTile,
            onBack = onBack
        )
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
                val intro = caseData?.intro
                if (!intro.isNullOrBlank()) {
                    item {
                        Text(
                            intro,
                            fontSize = 14.5.sp,
                            color = davMuted(),
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                itemsIndexed(caseData?.steps.orEmpty()) { i, step ->
                    DavCaseStepView(
                        step = step,
                        strings = strings,
                        chosen = chosen[i],
                        onChoose = { choiceIdx ->
                            chosen = chosen + (i to choiceIdx)
                            store.recordCaseAnswer(lang, unitId, i, big)
                        }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            }
        }
    }
}

@Composable
private fun DavCaseStepView(
    step: DavidsonCaseStepDto,
    strings: DavStrings,
    chosen: Int?,
    onChoose: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(step.text.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = davInk(), lineHeight = 22.sp)
            Spacer(Modifier.height(10.dp))
            step.choices.orEmpty().forEachIndexed { ci, choice ->
                val answered = chosen != null
                val isChosen = chosen == ci
                val isCorrect = choice.correct == true
                DavCaseChoiceBox(
                    text = choice.text.orEmpty(),
                    answered = answered,
                    isChosen = isChosen,
                    isCorrect = isCorrect,
                    onClick = { onChoose(ci) }
                )
                if (isChosen && !choice.feedback.isNullOrBlank()) {
                    Text(
                        (if (isCorrect) strings.correctChoice else strings.wrongChoice) +
                            " — " + choice.feedback,
                        fontSize = 13.sp,
                        color = if (isCorrect) successInk() else errorInk(),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/** One case choice: neutral until answered, then the correct
 * choice turns green and a wrong pick turns red. */
@Composable
private fun DavCaseChoiceBox(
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

@Composable
fun DavidsonExitScreen(store: DavidsonStore, lang: String, unitId: String, onBack: () -> Unit) {
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    var reloadTick by remember(lang, unitId) { mutableStateOf(0) }
    LaunchedEffect(lang, unitId, reloadTick) {
        failed = false; unit = null
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(title = strings.exitTile, onBack = onBack)
        when {
            failed -> DavRetryBlock(strings.loadFailedUnit, strings.retry) { reloadTick++ }
            unit == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> DavExitBody(store = store, lang = lang, unit = unit!!, strings = strings)
        }
    }
}

@Composable
private fun DavExitBody(store: DavidsonStore, lang: String, unit: DavidsonUnitDto, strings: DavStrings) {
    val questions = unit.exitTest.orEmpty()
    var chosen by remember(unit.id) { mutableStateOf<List<Int?>>(List(questions.size) { null }) }
    var result by remember(unit.id) { mutableStateOf<String?>(null) }
    // Tablet 1.2.75: the exit test reads at READING_MAX (880 dp).
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                strings.exitSubLabel(questions.size),
                fontSize = 13.sp,
                color = davMuted()
            )
        }
        itemsIndexed(questions) { qi, q ->
            Column {
                Text(q.stem.orEmpty(), fontWeight = FontWeight.Medium, fontSize = 15.sp, color = davInk())
                Spacer(Modifier.height(6.dp))
                q.options.orEmpty().forEachIndexed { oi, option ->
                    Text(
                        (if (chosen[qi] == oi) "◉ " else "○ ") + option,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                chosen = chosen.toMutableList().also { it[qi] = oi }
                            }
                            .padding(vertical = 6.dp),
                        fontSize = 14.sp,
                        color = davInk()
                    )
                }
            }
        }
        item {
            Button(onClick = {
                val correct = DavidsonAccess.gradeExitTest(questions, chosen)
                val passed = store.recordExitResult(lang, unit.id.orEmpty(), correct, questions.size)
                val pct = DavidsonAccess.exitScorePercent(correct, questions.size)
                result = correct.toString() + "/" + questions.size + " (" + pct + "%) — " +
                    if (passed) strings.passedWord else strings.notPassedWord(DavidsonAccess.EXIT_PASS_PERCENT)
            }) { Text(strings.gradeButton) }
            val r = result
            if (r != null) {
                Spacer(Modifier.height(8.dp))
                Text(r, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = brandInk())
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    }
}
