@file:Suppress("MagicNumber", "LongMethod", "CyclomaticComplexMethod") // 1.2.110
package sy.medpro.watani.ui.medboss

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.MedBossBook
import sy.medpro.watani.data.MedBossBookEntry
import sy.medpro.watani.data.MedBossIndex
import sy.medpro.watani.data.MedBossRef
import sy.medpro.watani.data.MedBossTopic
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.downloadMedBossBookOffline
import sy.medpro.watani.ui.viewmodel.loadMedBossBook
import sy.medpro.watani.ui.viewmodel.loadMedBossIndex
import sy.medpro.watani.ui.viewmodel.openMedBossQuiz

/**
 * «ادرس مع MEDBOSS» (1.2.109): two series (MedBoss / MiniBoss),
 * subjects under each, topics inside a subject in its book index
 * order, and inside every topic the top bar in order: national,
 * Damascus, the other universities grouped by university, board
 * original only. All data comes from the server pack; missing
 * books show their place ready, with no invented topics. The
 * last series/book/topic/tab is restored on re-entry.
 */

@Composable
fun MedBossEntryCard(onClick: () -> Unit) {
    LibCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.MenuBook,
                    contentDescription = null,
                    tint = LibColors.Maroon,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("ادرس مع MEDBOSS"),
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = libHeading()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("أسئلتك منظمة ومرتبة حسب أقسام الكتاب — لن تضيع بالبحث عنها وأنت تدرس"),
                    fontSize = 13.sp,
                    color = libMuted()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(LibColors.Gold)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = LibColors.Chevron,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private const val PREFS = "medboss_position"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedBossScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }
    var index by remember { mutableStateOf<MedBossIndex?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var seriesKey by rememberSaveable {
        mutableStateOf(prefs.getString("series", "medboss") ?: "medboss")
    }
    var bookSubject by rememberSaveable {
        mutableStateOf(prefs.getString("book", null))
    }
    var book by remember { mutableStateOf<MedBossBook?>(null) }
    var topicTitle by rememberSaveable {
        mutableStateOf(prefs.getString("topic", null))
    }
    var tab by rememberSaveable { mutableStateOf(prefs.getInt("tab", 0)) }
    val scope = rememberCoroutineScope()
    var offlineProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var loadPercent by remember { mutableStateOf<Int?>(null) }

    fun savePosition() {
        prefs.edit()
            .putString("series", seriesKey)
            .putString("book", bookSubject)
            .putString("topic", topicTitle)
            .putInt("tab", tab)
            .apply()
    }

    LaunchedEffect(Unit) {
        index = viewModel.loadMedBossIndex { p ->
            loadPercent = (p * 100).toInt().coerceIn(0, 100)
        }
        loadFailed = index == null
    }
    val series = index?.series?.firstOrNull { it.key == seriesKey }
        ?: index?.series?.firstOrNull()
    val bookEntry = series?.books?.firstOrNull { it.subject == bookSubject }
    LaunchedEffect(bookEntry?.file) {
        book = bookEntry?.file?.let { viewModel.loadMedBossBook(it) }
    }
    val topic = book?.topics?.firstOrNull { it.title == topicTitle }
    // 1.2.115: تاريخ السلسلة (MedBoss/MiniBoss) — الرجوع
    // من سلسلة يعود للسلسلة السابقة قبل الخروج من القسم.
    var seriesHistory by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    // خطوة رجوع واحدة مشتركة بين زر الواجهة ورجوع النظام:
    // موضوع ← كتاب ← سلسلة سابقة ← خروج. كان رجوع النظام
    // يقفز خارج القسم كله من أي عمق.
    val stepBack: () -> Unit = {
        when {
            topic != null -> { topicTitle = null; savePosition() }
            bookEntry != null -> {
                bookSubject = null; topicTitle = null; savePosition()
            }
            seriesHistory.isNotEmpty() -> {
                seriesKey = seriesHistory.last()
                seriesHistory = seriesHistory.dropLast(1)
                bookSubject = null; topicTitle = null; savePosition()
            }
            else -> onBack()
        }
    }
    androidx.activity.compose.BackHandler(
        enabled = topic != null || bookEntry != null || seriesHistory.isNotEmpty()
    ) { stepBack() }

    Scaffold(
        topBar = {
            SlimSubBar(
                onBack = stepBack,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                SlimBarTitle(
                    when {
                        topic != null -> topic.title
                        bookEntry != null -> bookEntry.subject
                        else -> "ادرس مع MEDBOSS"
                    }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(screenBackdrop())
                .padding(16.dp)
        ) {
            when {
                index == null && !loadFailed -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        loadPercent?.let { "جارٍ تجهيز القسم… $it٪" }
                            ?: "جارٍ تجهيز القسم…",
                        fontWeight = FontWeight.Bold
                    )
                }
                index == null -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(sy.medpro.watani.data.tr("تعذّر تحميل القسم — تأكد من الاتصال وحاول مجدداً."),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = {
                        loadFailed = false
                        scope.launch {
                            loadPercent = null
                            index = viewModel.loadMedBossIndex { p ->
                                loadPercent = (p * 100).toInt().coerceIn(0, 100)
                            }
                            loadFailed = index == null
                        }
                    }) { Text(sy.medpro.watani.data.tr("إعادة المحاولة")) }
                }
                topic != null && bookEntry != null -> MedBossTopicContent(
                    topic = topic,
                    tab = tab,
                    onTab = { tab = it; savePosition() },
                    onOpenQuiz = { title, refs ->
                        viewModel.openMedBossQuiz(title, bookEntry.subject, refs)
                    }
                )
                bookEntry != null -> MedBossBookContent(
                    entry = bookEntry,
                    book = book,
                    offlineProgress = offlineProgress,
                    onDownloadOffline = {
                        val file = bookEntry.file ?: return@MedBossBookContent
                        scope.launch {
                            viewModel.downloadMedBossBookOffline(file) { done, total ->
                                offlineProgress = done to total
                            }
                            offlineProgress = null
                        }
                    },
                    onTopic = { topicTitle = it.title; tab = 0; savePosition() }
                )
                series != null -> MedBossSeriesContent(
                    index = index!!,
                    seriesKey = series.key,
                    onSeries = {
                        if (it != seriesKey) {
                            seriesHistory = sy.medpro.watani.ui.host
                                .backStackPush(seriesHistory, seriesKey)
                        }
                        seriesKey = it; bookSubject = null; topicTitle = null
                        savePosition()
                    },
                    onBook = { bookSubject = it.subject; topicTitle = null; savePosition() }
                )
            }
        }
    }
}

@Composable
private fun MedBossSeriesContent(
    index: MedBossIndex,
    seriesKey: String,
    onSeries: (String) -> Unit,
    onBook: (MedBossBookEntry) -> Unit
) {
    val series = index.series.firstOrNull { it.key == seriesKey }
        ?: index.series.firstOrNull() ?: return
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                index.series.forEach { item ->
                    FilterChip(
                        selected = item.key == series.key,
                        onClick = { onSeries(item.key) },
                        label = { Text(sy.medpro.watani.data.tr(item.label), maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("اختر المادة، وأقسامها مرتبة حسب فهرس كتابها:"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(series.books, key = { it.subject }) { entry ->
            LibCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { if (!entry.placeholder) onBook(entry) }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        entry.subject,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = libHeading()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(sy.medpro.watani.data.tr(if (entry.placeholder) {
                            "مكانها جاهز — فهرسها قيد التحضير"
                        } else {
                            "${entry.topicsCount} قسماً • ${entry.counts.total} سؤالاً"
                        }),
                        fontSize = 13.sp,
                        color = libMuted()
                    )
                }
            }
        }
    }
}

@Composable
private fun MedBossBookContent(
    entry: MedBossBookEntry,
    book: MedBossBook?,
    offlineProgress: Pair<Int, Int>?,
    onDownloadOffline: () -> Unit,
    onTopic: (MedBossTopic) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(
                entry.subject,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(onClick = onDownloadOffline, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr(when {
                        offlineProgress != null ->
                            "جارٍ التحميل للأوفلاين ${offlineProgress.first}/${offlineProgress.second}"
                        else -> "تحميل المادة للأوفلاين"
                    }))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("الأقسام بترتيب فهرس الكتاب:"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (book == null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            }
        } else {
            items(book.topics, key = { it.order.toString() + it.title }) { topic ->
                LibCard(modifier = Modifier.fillMaxWidth(), onClick = { onTopic(topic) }) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(sy.medpro.watani.data.tr(topic.title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = libHeading()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(sy.medpro.watani.data.tr("وطني ${topic.counts.national} • دمشق ${topic.counts.damascus} • " +
                                "جامعات ${topic.counts.others} • بورد ${topic.counts.board}"),
                            fontSize = 13.sp,
                            color = libMuted()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MedBossTopicContent(
    topic: MedBossTopic,
    tab: Int,
    onTab: (Int) -> Unit,
    onOpenQuiz: (String, List<MedBossRef>) -> Unit
) {
    val tabs = listOf(
        "الوطني" to topic.counts.national,
        "دمشق" to topic.counts.damascus,
        "الجامعات" to topic.counts.others,
        "البورد" to topic.counts.board
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { i, (label, count) ->
                    FilterChip(
                        selected = tab == i,
                        onClick = { onTab(i) },
                        label = { Text(sy.medpro.watani.data.tr("$label $count"), maxLines = 1) }
                    )
                }
            }
        }
        when (tab) {
            0 -> item {
                MedBossStartCard("أسئلة دورات الوطني", topic.refs.national) {
                    onOpenQuiz(topic.title, topic.refs.national)
                }
            }
            1 -> item {
                MedBossStartCard("أسئلة جامعة دمشق", topic.refs.damascus) {
                    onOpenQuiz(topic.title, topic.refs.damascus)
                }
            }
            2 -> {
                // Universities grouped inside, never mixed.
                topic.refs.others.forEach { (university, refs) ->
                    item(key = university) {
                        MedBossStartCard(university, refs) {
                            onOpenQuiz("$university — ${topic.title}", refs)
                        }
                    }
                }
                if (topic.refs.others.isEmpty()) {
                    item { MedBossEmptyCard() }
                }
            }
            else -> item {
                MedBossStartCard("أسئلة البورد", topic.refs.board) {
                    onOpenQuiz(topic.title, topic.refs.board)
                }
            }
        }
    }
}

@Composable
private fun MedBossStartCard(
    label: String,
    refs: List<MedBossRef>,
    onClick: () -> Unit
) {
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { if (refs.isNotEmpty()) onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(label), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = libHeading())
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr(if (refs.isEmpty()) "لا أسئلة مرتبطة بعد" else "${refs.size} سؤالاً — اضغط للبدء"),
                fontSize = 13.sp,
                color = libMuted()
            )
        }
    }
}

@Composable
private fun MedBossEmptyCard() {
    LibCard(modifier = Modifier.fillMaxWidth(), onClick = {}) {
        Text(sy.medpro.watani.data.tr("لا أسئلة جامعات مرتبطة بهذا القسم بعد"),
            modifier = Modifier.padding(16.dp),
            fontSize = 13.sp,
            color = libMuted()
        )
    }
}
