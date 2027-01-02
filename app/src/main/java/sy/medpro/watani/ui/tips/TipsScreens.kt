package sy.medpro.watani.ui.tips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.TipItem
import sy.medpro.watani.data.TipsContract
import sy.medpro.watani.data.TipsRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.isOnline
import sy.medpro.watani.data.tipAuthorDisplay
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.library.libGoldText

@Suppress("LongMethod", "CyclomaticComplexMethod")
/** طول بادئة التاريخ المعروضة (yyyy-MM-dd من طابع ISO). */
private const val DATE_PREFIX_LENGTH: Int = 10

@Composable
fun TipsRootScreen(
    onBack: () -> Unit,
    initialSubject: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Sequential back navigation (build 1.2.54, doctor's report):
    // the section keeps a TRUE visit stack — every forward tap
    // pushes the screen it lands on, and EVERY back step (the
    // top-bar arrow and the system back button/gesture alike)
    // pops exactly one visited screen. Only at the stack's root
    // does back hand over to the caller (the destination the
    // student was on before entering the section). Before this
    // fix the internal route was wired only to the scaffold's
    // visual arrow through a static parent map, and no
    // BackHandler existed here at all — so the system back fell
    // through to MainActivity's handler, which nulls the whole
    // drawer screen and threw the student back to the main tabs
    // from ANY depth inside the section (Subjects → Subject →
    // Section → one press → out). A deep entry (initialSubject)
    // starts the stack at that subject, so back from it exits
    // the section — it never invents a visit to the subjects
    // list the student never saw.
    var backStack by remember {
        mutableStateOf(
            listOf(
                if (initialSubject != null && TipsContract.isTipsSubject(initialSubject)) {
                    TipsRoute.Subject(initialSubject)
                } else {
                    TipsRoute.Subjects
                }
            )
        )
    }
    val route = backStack.last()
    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
        } else {
            onBack()
        }
    }
    androidx.activity.compose.BackHandler { goBack() }

    // Open triggers: flush the outbox + refresh «mine» + learn the
    // writing gate — all silent, all best-effort.
    LaunchedEffect(Unit) {
        TipsRepository.syncInBackground(context)
        TipsRepository.refreshWritingMode(context)
    }

    DrawerScreenScaffold(title = TipsRouting.title(route), onBack = goBack) { padding ->
        Box(modifier = modifier.fillMaxSize().padding(padding)) {
            TipsRouteContent(
                route = route,
                onRoute = { next ->
                    if (next != route) backStack = backStack + next
                },
                onPop = goBack
            )
        }
    }
}

// ---------------------------------------------------------------
// Subjects list
// ---------------------------------------------------------------

@Composable
internal fun TipsSubjectsContent(
    onOpenSubject: (String) -> Unit,
    onOpenMine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var counts by remember { mutableStateOf(TipsRepository.cachedCounts(context)) }
    var downloaded by remember { mutableStateOf(TipsRepository.downloadedPackCount(context)) }
    LaunchedEffect(Unit) {
        // 1.2.121 offline-first: one silent pass downloads every
        // published pack and refreshes the ones we updated
        // server-side; the list itself paints from the device and
        // keeps working with no connection at all.
        withContext(Dispatchers.IO) {
            TipsRepository.syncAllPacks(context)
        }
        counts = TipsRepository.cachedCounts(context)
        downloaded = TipsRepository.downloadedPackCount(context)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "tips_intro") {
            Column {
                TipsIntroHeader(onOpenMine = onOpenMine)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    sy.medpro.watani.data.tr(
                        if (downloaded > 0) {
                            "زوادتك محمّلة على جهازك ($downloaded مادة) وتعمل دون إنترنت، وتتحدث تلقائياً عند توفر جديد."
                        } else {
                            "اتصل بالإنترنت مرة واحدة لتحميل الزوادة على جهازك، وبعدها تعمل دون إنترنت."
                        }
                    ),
                    fontSize = 12.sp,
                    color = libGoldText(),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        items(TipsContract.SUBJECTS, key = { it }) { subject ->
            LibCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenSubject(subject) }) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = LibColors.Gold)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(subject, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    val count = counts[subject]
                    if (count != null && count > 0) {
                        Text(sy.medpro.watani.data.tr("$count نصيحة"),
                            fontSize = 12.sp,
                            color = libGoldText(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------
// Subject: the six sections
// ---------------------------------------------------------------

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun TipsSubjectContent(
    subject: String,
    onOpenSection: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pack by remember(subject) { mutableStateOf(TipsRepository.cachedPack(context, subject)) }
    var settled by remember(subject) { mutableStateOf(pack != null) }
    LaunchedEffect(subject) {
        // Cache first (already painted); then: download when missing,
        // silent refresh when the manifest hash moved.
        val entry = TipsRepository.freshPackEntry(context, subject)
        val fresh = TipsRepository.ensurePack(context, subject, entry)
        if (fresh != null) pack = fresh
        settled = true
    }
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (pack == null && settled) {
                item(key = "tips_empty_subject") {
                    Text(sy.medpro.watani.data.tr(
                        if (WorkerActivationApi.isOnline(context)) {
                            "لا نصائح منشورة في هذه المادة بعد — كن أول من يضيف زوادة لزملائه."
                        } else {
                            "هذه المادة لم تُحمَّل على جهازك بعد — اتصل بالإنترنت مرة واحدة وستبقى عندك دون إنترنت."
                        }
                    ),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
            items(TipsContract.SECTIONS, key = { it.first }) { (sectionId, sectionTitle) ->
                val count = pack?.countFor(sectionId) ?: 0
                LibCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenSection(sectionId) }) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sy.medpro.watani.data.tr(sectionTitle), fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(sy.medpro.watani.data.tr(if (count > 0) "$count" else "—"),
                            fontSize = 13.sp,
                            color = libGoldText(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onAdd,
            containerColor = MaroonPrimary,
            contentColor = LibColors.Bg,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = sy.medpro.watani.data.tr("أضف نصيحة"))
        }
    }
}

// ---------------------------------------------------------------
// Section: the tip list
// ---------------------------------------------------------------

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun TipsSectionContent(
    subject: String,
    sectionId: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pack by remember(subject, sectionId) { mutableStateOf(TipsRepository.cachedPack(context, subject)) }
    var settled by remember(subject, sectionId) { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(subject) {
        val entry = TipsRepository.freshPackEntry(context, subject)
        val fresh = TipsRepository.ensurePack(context, subject, entry)
        if (fresh != null) pack = fresh
        settled = true
    }
    val tips: List<TipItem> = pack?.tipsFor(sectionId) ?: emptyList()
    Box(modifier = modifier.fillMaxSize()) {
        when {
            tips.isNotEmpty() -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tips, key = { it.id.ifEmpty { it.text.hashCode().toString() } }) { tip ->
                    TipCard(
                        tip = tip,
                        onReport = {
                            scope.launch {
                                val engine = TipsRepository.engine(context)
                                val ok = if (engine != null && tip.id.isNotEmpty()) {
                                    engine.report(tip.id)
                                } else {
                                    false
                                }
                                message = if (ok) "تم إرسال البلاغ — شكرًا لك."
                                    else "تعذر إرسال البلاغ الآن — حاول مجددًا عند عودة الاتصال."
                            }
                        }
                    )
                }
            }
            settled -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(sy.medpro.watani.data.tr("لا نصائح في هذا القسم بعد."),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("أضف أول نصيحة هنا وستظهر لزملائك بعد المراجعة."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(sy.medpro.watani.data.tr("جارٍ جلب النصائح…"), fontSize = 14.sp)
            }
        }
        if (message != null) {
            AlertDialog(
                onDismissRequest = { message = null },
                confirmButton = {
                    TextButton(onClick = { message = null }) { Text(sy.medpro.watani.data.tr("حسنًا")) }
                },
                text = { Text(message ?: "") }
            )
        }
        FloatingActionButton(
            onClick = onAdd,
            containerColor = MaroonPrimary,
            contentColor = LibColors.Bg,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = sy.medpro.watani.data.tr("أضف نصيحة"))
        }
    }
}

@Composable
private fun TipCard(tip: TipItem, onReport: () -> Unit, modifier: Modifier = Modifier) {
    LibCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(tip.text), fontSize = 15.sp, lineHeight = 24.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    // The author's name — soft and small under the tip
                    // (the doctor's spec), «بدون اسم» when the pack
                    // carries none.
                    Text(
                        tipAuthorDisplay(tip.author),
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (tip.createdAt.isNotEmpty()) {
                        Text(
                            tip.createdAt.take(DATE_PREFIX_LENGTH),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (tip.id.isNotEmpty()) {
                    IconButton(onClick = onReport) {
                        Icon(
                            Icons.Default.Flag,
                            contentDescription = sy.medpro.watani.data.tr("إبلاغ عن النصيحة"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
