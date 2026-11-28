package sy.medpro.watani.ui.davidson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonBlockDto
import sy.medpro.watani.data.DavidsonIndexDto
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.ui.library.PdfViewerScreen
import java.io.File

/**
 * Build 1.2.56 — Davidson section (phase 0). Deliberately built
 * on the First Aid section's patterns, not new engines: a track
 * home per language, a unit player rendering the unit's blocks,
 * an exit-test player with the same ≥60% pass rule
 * ([DavidsonAccess.EXIT_PASS_PERCENT], recorded through
 * [DavidsonStore] under the davidson_en / davidson_ar progress
 * keys), flashcards and terms as simple lists, the chapter
 * layers (problems / emergency / skills) as inspectable
 * self-check lists, and the chapter booklet in the app's unified
 * PDF reader ([PdfViewerScreen]). A block's internal `source`
 * anchor is never rendered.
 */
private sealed interface DavDest {
    data object Tracks : DavDest
    data class Track(val lang: String) : DavDest
    data class Unit(val lang: String, val unitId: String) : DavDest
    data class Layer(val lang: String, val file: String, val title: String) : DavDest
    data class Pdf(val file: File, val title: String) : DavDest
}

private val LAYER_FILES = listOf(
    "problems.json" to "Presenting problems",
    "emergency.json" to "Emergencies",
    "skills.json" to "Skills"
)

@Composable
fun DavidsonSectionScreen(onReaderFullscreenChange: ((Boolean) -> Unit)? = null) {
    val context = LocalContext.current
    val store = remember { DavidsonStore(context) }
    var stack by remember { mutableStateOf<List<DavDest>>(listOf(DavDest.Tracks)) }
    val dest = stack.last()
    fun push(d: DavDest) { stack = stack + d }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }

    when (val d = dest) {
        DavDest.Tracks -> DavidsonTracksHome(
            onOpenTrack = { push(DavDest.Track(it)) }
        )
        is DavDest.Track -> DavidsonTrackScreen(
            store = store,
            lang = d.lang,
            onOpenUnit = { push(DavDest.Unit(d.lang, it)) },
            onOpenLayer = { file, title -> push(DavDest.Layer(d.lang, file, title)) },
            onOpenPdf = { file, title -> push(DavDest.Pdf(file, title)) }
        )
        is DavDest.Unit -> DavidsonUnitScreen(
            store = store,
            lang = d.lang,
            unitId = d.unitId,
            onBack = { pop() }
        )
        is DavDest.Layer -> DavidsonLayerScreen(store = store, lang = d.lang, file = d.file, title = d.title)
        is DavDest.Pdf -> PdfViewerScreen(
            pdfFile = d.file,
            title = d.title,
            onBack = { pop() },
            onFullscreenChange = onReaderFullscreenChange
        )
    }
}

@Composable
private fun DavidsonTracksHome(onOpenTrack: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Davidson", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("كورس دافيدسون التفاعلي — مساران كاملان مستقلان، إنجليزي وعربي.")
        DavidsonTrackCard("Davidson — English", "The book's own English text, chapter by chapter.") {
            onOpenTrack(DavidsonAccess.LANG_EN)
        }
        DavidsonTrackCard("دافيدسون — العربية", "ترجمة محتوى الكتاب، فصلًا فصلًا.") {
            onOpenTrack(DavidsonAccess.LANG_AR)
        }
    }
}

@Composable
private fun DavidsonTrackCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 14.sp)
        }
    }
}

@Composable
private fun DavidsonTrackScreen(
    store: DavidsonStore,
    lang: String,
    onOpenUnit: (String) -> Unit,
    onOpenLayer: (String, String) -> Unit,
    onOpenPdf: (File, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var index by remember(lang) { mutableStateOf<DavidsonIndexDto?>(null) }
    var failed by remember(lang) { mutableStateOf(false) }
    var downloading by remember(lang) { mutableStateOf(false) }
    var downloaded by remember(lang) { mutableStateOf(false) }
    val done = remember(lang) { store.doneUnits(lang) }

    LaunchedEffect(lang) {
        val loaded = withContext(Dispatchers.IO) { store.loadIndex(lang) }
        if (loaded == null) failed = true else index = loaded
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            if (lang == DavidsonAccess.LANG_AR) "دافيدسون — العربية" else "Davidson — English",
            fontWeight = FontWeight.Bold, fontSize = 20.sp
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !downloading,
                onClick = {
                    downloading = true
                    scope.launch {
                        downloaded = withContext(Dispatchers.IO) { store.downloadTrack(lang) }
                        downloading = false
                    }
                }
            ) { Text(if (downloaded) "تم التحميل ✓" else "تحميل المسار كاملًا (أوف لاين)") }
            if (downloading) CircularProgressIndicator()
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((file, title) in LAYER_FILES) {
                Button(onClick = { onOpenLayer(file, title) }) { Text(title) }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            failed -> Text("تعذّر تحميل فهرس المسار — تحقق من الاتصال وحاول مجددًا.")
            index == null -> CircularProgressIndicator()
            else -> DavidsonUnitList(
                index = index!!,
                done = done,
                onOpenUnit = onOpenUnit,
                onOpenBooklet = { chapter ->
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { store.loadBooklet(chapter) }
                        if (file != null) onOpenPdf(file, "Chapter " + chapter + " booklet")
                    }
                }
            )
        }
    }
}

@Composable
private fun DavidsonUnitList(
    index: DavidsonIndexDto,
    done: Set<String>,
    onOpenUnit: (String) -> Unit,
    onOpenBooklet: (Int) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(index.units.orEmpty()) { summary ->
            val id = summary.id.orEmpty()
            Card(modifier = Modifier.fillMaxWidth().clickable { if (id.isNotBlank()) onOpenUnit(id) }) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        (summary.chapterTitle ?: id) + if (id in done) " ✓" else "",
                        fontWeight = FontWeight.Bold, fontSize = 16.sp
                    )
                    val pages = summary.bookPages
                    if (!pages.isNullOrBlank()) Text("Pages: " + pages, fontSize = 13.sp)
                    val chapter = summary.chapter
                    if (chapter != null) {
                        Button(onClick = { onOpenBooklet(chapter) }) { Text("كتيّب الفصل PDF") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DavidsonLayerScreen(store: DavidsonStore, lang: String, file: String, title: String) {
    var layer by remember(lang, file) { mutableStateOf<DavidsonLayerDto?>(null) }
    var failed by remember(lang, file) { mutableStateOf(false) }
    LaunchedEffect(lang, file) {
        val loaded = withContext(Dispatchers.IO) { store.loadLayer(lang, file) }
        if (loaded == null) failed = true else layer = loaded
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Spacer(Modifier.height(12.dp))
        when {
            failed -> Text("هذه الطبقة غير متاحة بعد.")
            layer == null -> CircularProgressIndicator()
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(layer!!.items.orEmpty()) { item ->
                    var open by remember { mutableStateOf(false) }
                    Card(modifier = Modifier.fillMaxWidth().clickable { open = !open }) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(item.title.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            if (open && !item.text.isNullOrBlank()) Text(item.text, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DavidsonUnitScreen(store: DavidsonStore, lang: String, unitId: String, onBack: () -> Unit) {
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    LaunchedEffect(lang, unitId) {
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("رجوع") }
        Spacer(Modifier.height(8.dp))
        when {
            failed -> Text("تعذّر تحميل هذه الوحدة.")
            unit == null -> CircularProgressIndicator()
            else -> DavidsonUnitBody(store = store, lang = lang, unit = unit!!)
        }
    }
}

@Composable
private fun DavidsonUnitBody(store: DavidsonStore, lang: String, unit: DavidsonUnitDto) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(unit.chapterTitle ?: unit.id.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            val pages = unit.bookPages
            if (!pages.isNullOrBlank()) Text("Pages: " + pages, fontSize = 13.sp)
        }
        items(unit.blocks.orEmpty()) { block -> DavidsonBlockView(block) }
        val case = unit.case
        if (case != null && !case.steps.isNullOrEmpty()) {
            item { Text("Clinical case", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            items(case.steps.orEmpty()) { step -> DavidsonCaseStepView(step) }
        }
        val cards = unit.cards.orEmpty()
        if (cards.isNotEmpty()) {
            item { Text("Flashcards", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            items(cards) { card -> DavidsonCardView(card) }
        }
        val terms = unit.terms.orEmpty()
        if (terms.isNotEmpty()) {
            item { Text("Terms", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            items(terms) { term ->
                Text(
                    term.en.orEmpty() + " — " + term.ar.orEmpty() +
                        (term.note?.let { " (" + it + ")" } ?: ""),
                    fontSize = 14.sp
                )
            }
        }
        val exit = unit.exitTest.orEmpty()
        if (exit.isNotEmpty()) {
            item {
                DavidsonExitTest(
                    store = store,
                    lang = lang,
                    unitId = unit.id.orEmpty(),
                    questions = exit
                )
            }
        }
    }
}

@Composable
private fun DavidsonCaseStepView(step: sy.medpro.watani.data.DavidsonCaseStepDto) {
    Column {
        Text(step.text.orEmpty(), fontSize = 15.sp)
        for (choice in step.choices.orEmpty()) {
            var shown by remember { mutableStateOf(false) }
            Text(
                "• " + choice.text.orEmpty(),
                modifier = Modifier.clickable { shown = !shown },
                fontSize = 14.sp
            )
            if (shown && !choice.feedback.isNullOrBlank()) {
                Text(choice.feedback, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DavidsonCardView(card: sy.medpro.watani.data.DavidsonCardDto) {
    var flipped by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth().clickable { flipped = !flipped }) {
        Text(
            if (flipped) card.back.orEmpty() else card.front.orEmpty(),
            modifier = Modifier.padding(12.dp), fontSize = 15.sp
        )
    }
}

@Composable
private fun DavidsonBlockView(block: DavidsonBlockDto) {
    Column {
        val title = block.title
        if (!title.isNullOrBlank()) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        val kind = block.boxKind
        if (!kind.isNullOrBlank()) Text(kind, fontSize = 12.sp)
        val text = block.text
        if (!text.isNullOrBlank()) Text(text, fontSize = 15.sp)
        for (row in block.rows.orEmpty()) {
            Text(row.joinToString(" | "), fontSize = 14.sp)
        }
    }
}

@Composable
private fun DavidsonExitTest(
    store: DavidsonStore,
    lang: String,
    unitId: String,
    questions: List<sy.medpro.watani.data.DavidsonExitQuestionDto>
) {
    var chosen by remember(unitId) { mutableStateOf<List<Int?>>(List(questions.size) { null }) }
    var result by remember(unitId) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Exit test — pass at " + DavidsonAccess.EXIT_PASS_PERCENT + "%", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        questions.forEachIndexed { qi, q ->
            Column {
                Text(q.stem.orEmpty(), fontWeight = FontWeight.Medium, fontSize = 15.sp)
                q.options.orEmpty().forEachIndexed { oi, option ->
                    Text(
                        (if (chosen[qi] == oi) "◉ " else "○ ") + option,
                        modifier = Modifier.clickable {
                            chosen = chosen.toMutableList().also { it[qi] = oi }
                        },
                        fontSize = 14.sp
                    )
                }
            }
        }
        Button(onClick = {
            val correct = DavidsonAccess.gradeExitTest(questions, chosen)
            val passed = store.recordExitResult(lang, unitId, correct, questions.size)
            val pct = DavidsonAccess.exitScorePercent(correct, questions.size)
            result = correct.toString() + "/" + questions.size + " (" + pct + "%) — " +
                if (passed) "ناجح ✓" else "لم يصل إلى 60% بعد"
        }) { Text("تصحيح اختبار الخروج") }
        val r = result
        if (r != null) Text(r, fontSize = 14.sp)
    }
}
