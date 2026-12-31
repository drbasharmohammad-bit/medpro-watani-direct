@file:Suppress("MagicNumber") // 1.2.106 download system
package sy.medpro.watani.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.screenBackdrop

/**
 * شاشة اختيار الموضوع / الجلسة / السنة، منقولة من HomeScreen.kt
 * (1.2.77 — بوابة C1 لطول الملف). نفس الكود حرفيًا، بلا أي تغيير
 * سلوكي: TopicSelectionScreen مع TopicRowCard و yearSummaryRows.
 */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
// LongMethod + CyclomaticComplexMethod + LongParameterList: this
// screen's size, complexity and parameter count are a pre-existing
// legacy condition (the first two are baselined in
// config/detekt/baseline.xml under the pre-1.2.44 signature); the
// 1.2.44 signature extension (two optional years parameters,
// following the englishPath/onOpenEnglish pattern) re-surfaced
// them. The new years code itself is extracted (yearSummaryRows)
// and passes cleanly; the suppression is scoped to this one
// legacy function rather than editing the baseline.
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList", "ComplexCondition")
fun TopicSelectionScreen(
    subjectName: String,
    subjectEnvelope: SubjectEnvelope?,
    downloaded: Boolean,
    onDownloadClick: () -> Unit,
    onTopicClick: (String) -> Unit,
    onSessionClick: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    englishPath: String? = null,
    onOpenEnglish: (String) -> Unit = {},
    isDownloading: Boolean = false,
    downloadProgress: Float = 0f,
    // 1.2.77 (lag fix 1): lightweight topic index — topic names +
    // question counts + session names/years + counts only, no
    // question text — rendered when the full envelope has not been
    // parsed (yet). Null = no index for these bytes (the screen
    // then shows the loading state until the envelope lands).
    subjectIndex: sy.medpro.watani.data.SubjectIndexEntry? = null,
    // «حسب السنوات» لمواد الجامعات (مواصفة الدكتور 23 Nov 2026):
    // مغلف سنوات المادة من ملفها المستقل
    // (dawrat_jami3at/<uni>_years/<subject>.json)، يُغذّي وضع
    // «حسب السنوات» بالمبدّل القائم نفسه. المعاملات اختيارية
    // افتراضية: غلاف null ⇒ لا وضع سنوات من هذا المصدر إطلاقًا
    // وسلوك الشاشة كما كان حرفيًا. لا تحميل منفصل للسنوات:
    // تنزيل المادة موحّد كل-أو-لا-شيء (الملفان معًا).
    yearsEnvelope: sy.medpro.watani.data.YearsEnvelope? = null,
    onYearClick: (Int, String) -> Unit = { _, _ -> },
    // 1.2.78: years-only subject — the screen opens straight into
    // the years view (no topics exist: the subject has no shard),
    // and the topics/years toggle is hidden.
    startInYears: Boolean = false,
    // «زوادة الطالب» (1.2.51): strip inside the bank subject page —
    // opens the tips section on THIS subject. Null = no strip (every
    // non-national-bank caller keeps its exact previous behaviour).
    onOpenTips: ((String) -> Unit)? = null,
    // «دمشق هامة» (1.2.104): the third classification beside
    // «حسب المواضيع» / «حسب السنوات», inside every subject the
    // bundled Damascus pack covers. The topic rows load from the
    // pack itself; a subject with no Damascus questions never
    // sees the chip. Null topic = the whole subject.
    onDamascusTopicClick: (String?) -> Unit = {},
    // «حسب الدكاترة» (1.2.108, DOCTORS_CLASSIFICATION_1_2_108):
    // the doctors classification beside «حسب المواضيع» /
    // «حسب السنوات» / «دمشق هامة», inside a Damascus subject
    // only. [showDoctorsClassification] is the caller's path
    // verdict (TopicHost: dawrat_jami3at/damascus[/_years]/…);
    // false = the pack is not even read and the screen is
    // exactly as before. Even when true, the chip appears only
    // when the bundled doctors pack attributes doctors to this
    // subject. The click carries the doctor's name.
    showDoctorsClassification: Boolean = false,
    onDoctorClick: (String) -> Unit = {},
    downloadError: String? = null,
    isPaused: Boolean = false,
    onPauseClick: () -> Unit = {},
    onCancelClick: () -> Unit = {},
    onRetryOpen: () -> Unit = {},
    onRedownloadClick: () -> Unit = {}
) {
    // «حسب السنوات» (مواصفة الدكتور 21:51): المواد التي تحمل sessions[]
    // بالشاردة المنزّلة تعرض مبدّلًا بين عرض المواضيع (الأصلي، لا يتغير)
    // وعرض الجلسات. مادة بلا جلسات لا ترى المبدّل إطلاقًا — صفر انحدار.
    // 1.2.77 (lag fix 1): sessions render from the envelope when
    // parsed, else from the lightweight index (same rows — the
    // index sessions carry no questions, only their count, which
    // is exactly what the row shows).
    val sessions: List<sy.medpro.watani.data.SessionDto> = when {
        subjectEnvelope?.sessions != null -> subjectEnvelope.sessions
        subjectIndex?.sessions != null -> subjectIndex.sessions.map {
            sy.medpro.watani.data.SessionDto(
                id = it.id,
                name = it.name,
                year = it.year,
                term = null,
                questionCount = it.count,
                questions = null
            )
        }
        else -> emptyList()
    }
    // Back-navigation fix (1.2.22): rememberSaveable — a plain
    // `remember` reset the toggle on return from a session quiz, so
    // the student who came from «حسب السنوات» landed back on the
    // topics view (a lost step state).
    var byYears by androidx.compose.runtime.saveable.rememberSaveable(subjectName) { mutableStateOf(startInYears) }
    // مصدرا وضع «حسب السنوات» بالمبدّل نفسه: جلسات الشاردة
    // (sessions[] — مواد الوطني) أو سنوات ملف السنوات المستقل
    // (مواد الجامعات). عند توفر سنوات الملف المستقل تُعرَض هي
    // (صفّ السنة يفتح كويز أسئلتها المسطّح مباشرة — بلا مواضيع
    // داخل السنوات، تصحيح الدكتور 23 Nov 2026)، وإلا صفوف
    // الجلسات المسطّحة كما كانت. لا مصدر ⇒ لا مبدّل إطلاقًا.
    val yearSummaries = sy.medpro.watani.data.yearSummaries(yearsEnvelope)
    val hasYearsView = sessions.isNotEmpty() || yearSummaries.isNotEmpty()
    // «دمشق هامة»: topic rows of this subject from the bundled
    // pack, loaded off the main thread and process-cached after
    // the first subject; empty until loaded / when uncovered.
    val damascusContext = androidx.compose.ui.platform.LocalContext.current
    var damascusTopics by androidx.compose.runtime.remember(subjectName) {
        mutableStateOf<List<Pair<String, Int>>>(emptyList())
    }
    androidx.compose.runtime.LaunchedEffect(subjectName) {
        damascusTopics = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            sy.medpro.watani.data.importantTopicsFor(
                sy.medpro.watani.data.ImportantPacks.damascus(damascusContext),
                subjectName
            )
        }
    }
    var byDamascus by androidx.compose.runtime.saveable.rememberSaveable(subjectName) {
        mutableStateOf(false)
    }
    // «حسب الدكاترة»: doctor rows of this subject from the
    // bundled doctors pack, same loading shape as damascusTopics
    // above; not read at all outside a Damascus subject path.
    var doctors by androidx.compose.runtime.remember(subjectName) {
        mutableStateOf<List<Pair<String, Int>>>(emptyList())
    }
    androidx.compose.runtime.LaunchedEffect(subjectName, showDoctorsClassification) {
        doctors = if (!showDoctorsClassification) {
            emptyList()
        } else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                sy.medpro.watani.data.doctorsFor(
                    sy.medpro.watani.data.ImportantPacks.doctors(damascusContext),
                    subjectName
                )
            }
        }
    }
    var byDoctors by androidx.compose.runtime.saveable.rememberSaveable(subjectName) {
        mutableStateOf(false)
    }
    val showDoctors = byDoctors && doctors.isNotEmpty()
    val showDamascus = byDamascus && damascusTopics.isNotEmpty() && !showDoctors
    val showYears = byYears && hasYearsView && !showDamascus && !showDoctors
    // 1.2.115: تاريخ تصنيفات المادة (0 مواضيع، 1 سنوات،
    // 2 دمشق هامة، 3 دكاترة) — الرجوع من تصنيف يعود
    // للتصنيف السابق الذي كان فيه الطالب خطوة خطوة،
    // ولا يخرج من المادة إلا من تصنيفها الأول. محفوظ
    // مع حالة الشرائح فيبقى بعد الرجوع من اختبار.
    var classificationHistory by androidx.compose.runtime.saveable.rememberSaveable(subjectName) {
        mutableStateOf<List<Int>>(emptyList())
    }
    fun currentClassification(): Int = when {
        showDoctors -> 3
        showDamascus -> 2
        showYears -> 1
        else -> 0
    }
    fun applyClassification(target: Int) {
        byYears = target == 1
        byDamascus = target == 2
        byDoctors = target == 3
    }
    fun selectClassification(target: Int) {
        val current = currentClassification()
        if (current != target) {
            classificationHistory =
                sy.medpro.watani.ui.host.backStackPush(classificationHistory, current)
            applyClassification(target)
        }
    }
    val stepBack: () -> Unit = {
        if (classificationHistory.isNotEmpty()) {
            val previous = classificationHistory.last()
            classificationHistory = classificationHistory.dropLast(1)
            applyClassification(previous)
        } else {
            onBack()
        }
    }
    androidx.activity.compose.BackHandler(
        enabled = classificationHistory.isNotEmpty()
    ) { stepBack() }
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = stepBack, containerColor = MaterialTheme.colorScheme.primary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Same canonical resolver as SectionCard (1.2.43)
                    // + the same unified fallback — the subject title
                    // bar never renders iconless either.
                    val titleIconRes = sy.medpro.watani.ui.icons.subjectIconRes(subjectName)
                    if (titleIconRes != null) {
                        Image(
                            painter = painterResource(titleIconRes),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SlimBarTitle(
                        text = when {
                            showDoctors ->
                                "${sy.medpro.watani.data.ImportantPacks.DOCTORS_CLASSIFICATION_1_2_108}: $subjectName"
                            showDamascus -> "دمشق هامة: $subjectName"
                            showYears && yearSummaries.isNotEmpty() -> "سنوات: $subjectName"
                            showYears -> "جلسات: $subjectName"
                            else -> "مواضيع: $subjectName"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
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
            if (!downloaded) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(sy.medpro.watani.data.tr(if (isPaused) "التحميل موقوف مؤقتاً." else "جارٍ تجهيز المادة…"),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (downloadError != null && !isDownloading) {
                        Text(downloadError, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    if (isDownloading) {
                        // Fix 1.2.1: the prompt state used to show the button
                        // unchanged during an in-screen download — the tap
                        // looked dead. Show real progress instead.
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth(PROGRESS_BAR_WIDTH_FRACTION),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(sy.medpro.watani.data.tr("جاري تحميل المادة ${sy.medpro.watani.data.downloadPercent(downloadProgress)}%..."), fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onPauseClick) { Text(sy.medpro.watani.data.tr("إيقاف مؤقت")) }
                            Button(onClick = onCancelClick) { Text(sy.medpro.watani.data.tr("إلغاء")) }
                        }
                    } else {
                        Button(shape = MaterialTheme.shapes.medium,
                            onClick = onDownloadClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(sy.medpro.watani.data.tr(if (isPaused) "استئناف التحميل" else "إعادة المحاولة"))
                        }
                        if (isPaused) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onCancelClick) { Text(sy.medpro.watani.data.tr("إلغاء")) }
                        }
                    }
                }
            } else if (subjectEnvelope == null && subjectIndex == null && (!startInYears || yearsEnvelope == null)) {
                // 1.2.77 (lag fix 1): downloaded, but neither the
                // envelope nor the lightweight index is ready yet —
                // the section IS downloaded, so this is a loading
                // state, never a download prompt: the old branch
                // showed «القسم غير محمل» + a download button here
                // while the parse was still running.
                // 1.2.78: a years-only subject has no subject
                // envelope or index by construction — once its
                // years envelope lands it renders the year rows,
                // so the loading state waits on that envelope only.
                var openTimedOut by androidx.compose.runtime.remember(subjectName) {
                    mutableStateOf(false)
                }
                androidx.compose.runtime.LaunchedEffect(subjectName) {
                    openTimedOut = false
                    kotlinx.coroutines.delay(20_000L)
                    openTimedOut = true
                }
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!openTimedOut) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(sy.medpro.watani.data.tr("جارٍ فتح المادة…"), fontWeight = FontWeight.Bold)
                    } else {
                        Text(sy.medpro.watani.data.tr("تعذّر فتح المادة المحمّلة — قد تكون نسختها على الجهاز تالفة."),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { openTimedOut = false; onRetryOpen() }) {
                            Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onRedownloadClick) {
                            Text(sy.medpro.watani.data.tr("إعادة تحميل المادة"))
                        }
                    }
                }
            } else {
                // 1.2.77 (lag fix 1): topic rows render from the
                // envelope when parsed, else from the lightweight
                // index (name + count only) — the same compact
                // cards either way.
                val topicRows: List<Pair<String, Int>> = when {
                    subjectEnvelope?.topics != null -> subjectEnvelope.topics.map {
                        (it.name ?: "موضوع") to (it.questions?.size ?: 0)
                    }
                    subjectIndex?.topics != null -> subjectIndex.topics.map {
                        (it.name ?: "موضوع") to it.count
                    }
                    else -> emptyList()
                }
                // ترتيب السنوات: ترتيب البيانات نفسه، ودلو «دورات قديمة»
                // (بلا سنة) أخيرًا دائمًا — فرز مستقر يبقي بقية الجلسات
                // بترتيب الشاردة كما هي.
                val orderedSessions = sessions.sortedWith(
                    compareBy { session ->
                        if (session.year == null || session.name?.trim() == "دورات قديمة") 1 else 0
                    }
                )
                // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
                val mediumWidth = isMediumWidth()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // مدخل ثالث بمستوى مدخلي المادة (المواضيع/السنوات) — بأمر
                    // الدكتور: «باللغة الإنجليزية» يفتح شاردة المادة
                    // الإنجليزية (questions_en/) بنفس تصفح المواضيع، ولا
                    // يظهر إطلاقًا إن غابت الشاردة من الفهرس.
                    if (englishPath != null) {
                        item {
                            LibCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenEnglish(englishPath) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sy.medpro.watani.data.tr("باللغة الإنجليزية"), fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp, color = LibColors.Maroon
                                        )
                                        Text(sy.medpro.watani.data.tr("نفس أسئلة المادة بالإنجليزية (الشرح يبقى بالعربية)"),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Icon(Icons.Default.Language, contentDescription = null, tint = LibColors.Maroon)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    if (onOpenTips != null) {
                        item {
                            LibCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenTips(subjectName) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sy.medpro.watani.data.tr("زوادة الطالب"), fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp, color = LibColors.Maroon
                                        )
                                        Text(sy.medpro.watani.data.tr("نصائح زملائك في هذه المادة — وأضف زوادتك"),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = LibColors.Maroon)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    // 1.2.78: a years-only subject has no topics —
                    // its topics chip would only lead to an empty
                    // list, so it is hidden; the years view stands
                    // alone unless «دمشق هامة» covers the subject.
                    if ((hasYearsView && !startInYears) || damascusTopics.isNotEmpty() || doctors.isNotEmpty()) {
                        item {
                            // 1.2.87: FlowRow — الشرائح تلتف بدل الانضغاط.
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!startInYears) {
                                    FilterChip(
                                        selected = !showYears && !showDamascus && !showDoctors,
                                        onClick = { selectClassification(0) },
                                        label = { Text(sy.medpro.watani.data.tr("حسب المواضيع"), maxLines = 1) }
                                    )
                                }
                                if (hasYearsView) {
                                    FilterChip(
                                        selected = showYears,
                                        onClick = { selectClassification(1) },
                                        label = { Text(sy.medpro.watani.data.tr("حسب السنوات"), maxLines = 1) }
                                    )
                                }
                                if (damascusTopics.isNotEmpty()) {
                                    FilterChip(
                                        selected = showDamascus,
                                        onClick = { selectClassification(2) },
                                        label = { Text(sy.medpro.watani.data.tr("دمشق هامة"), maxLines = 1) }
                                    )
                                }
                                if (doctors.isNotEmpty()) {
                                    FilterChip(
                                        selected = showDoctors,
                                        onClick = { selectClassification(3) },
                                        label = {
                                            Text(
                                                sy.medpro.watani.data.ImportantPacks
                                                    .DOCTORS_CLASSIFICATION_1_2_108,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    item {
                        if (showDoctors) {
                            // Approved mockup heading: «دكاترة
                            // المادة» + its subtitle line.
                            Text(sy.medpro.watani.data.tr("دكاترة المادة"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(sy.medpro.watani.data.tr("اختر الطبيب لتفتح أسئلة قسمه مع الشرح"),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        } else {
                            Text(sy.medpro.watani.data.tr(when {
                                    showDamascus -> "اختر الموضوع للبدء بأسئلة دمشق الهامة:"
                                    showYears && yearSummaries.isNotEmpty() -> "اختر السنة للبدء بالأسئلة:"
                                    showYears -> "اختر الجلسة للبدء بالأسئلة:"
                                    else -> "اختر الموضوع للبدء بالأسئلة:"
                                }),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    // Topic/session rows (giant-card fix, Nov 2026):
                    // rows are COMPACT like the app's other lists
                    // (Anki subject picker): a 52dp height FLOOR, the
                    // name takes the flexible width with at most 2
                    // lines, and the count is a fixed trailing label.
                    // Previously these cards carried NO height bound
                    // of their own and the LazyColumn sat unbounded
                    // inside the fillMaxSize Box of a Scaffold nested
                    // in AnimatedContent — on the doctor's device the
                    // cards rendered as giant empty squares filling
                    // the screen (two topics per screen). The floor
                    // plus a wrap-content inner Row (fillMaxWidth,
                    // never fillMaxSize) makes that layout impossible
                    // regardless of ancestor measurement, while NO
                    // height cap remains: the old 76dp ceiling
                    // clipped the two-line name at large font scales.
                    if (showDoctors) {
                        // «حسب الدكاترة»: doctor cards in pack
                        // order with their real counts, then the
                        // mockup's attribution note.
                        items(doctors, key = { it.first }) { (name, count) ->
                            DoctorRowCard(name, count) { onDoctorClick(name) }
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(LibColors.GoldTint)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(sy.medpro.watani.data.tr("كل سؤال منسوب لطبيبه كما هو مذكور في ملف الدورة"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LibColors.Maroon,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else if (showDamascus) {
                        // «دمشق هامة»: كل أسئلة المادة أولاً ثم
                        // مواضيعها — نفس صفوف المواضيع تمامًا.
                        item {
                            TopicRowCard(
                                "كل أسئلة دمشق الهامة بالمادة",
                                damascusTopics.sumOf { it.second }
                            ) { onDamascusTopicClick(null) }
                        }
                        items(damascusTopics, key = { it.first }) { (name, count) ->
                            TopicRowCard(name, count) { onDamascusTopicClick(name) }
                        }
                    } else if (showYears && yearSummaries.isNotEmpty()) {
                        // سنوات ملف السنوات المستقل (مواد الجامعات) —
                        // الصفوف مستخرجة بـyearSummaryRows تحت.
                        yearSummaryRows(yearSummaries, onYearClick)
                    } else if (showYears) {
                        items(orderedSessions) { session ->
                            val sessionName = session.name ?: "جلسة"
                            val yearText = when (val y = session.year) {
                                is Double -> if (y % 1.0 == 0.0) y.toInt().toString() else y.toString()
                                null -> ""
                                else -> y.toString()
                            }
                            LibCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                                onClick = { onSessionClick(session.id ?: sessionName, sessionName) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sy.medpro.watani.data.tr(sessionName),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        if (yearText.isNotEmpty()) {
                                            Text(sy.medpro.watani.data.tr(yearText),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(sy.medpro.watani.data.tr("(${session.questions?.size ?: session.questionCount ?: 0} سؤال)"),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    } else if (mediumWidth) {
                    // Tablet 1.2.75: two topic cards per row at ≥600 dp.
                    items(topicRows.chunked(2), key = { it.first().first }) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { (name, count) ->
                                Box(modifier = Modifier.weight(1f)) {
                                    TopicRowCard(name, count) { onTopicClick(name) }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    } else {
                    items(topicRows) { (name, count) ->
                        TopicRowCard(name, count) { onTopicClick(name) }
                    }
                    }
                }
            }
        }
    }
}

/** One doctor row card of «حسب الدكاترة» (1.2.108, approved
 * mockup): medallion, name + «أسئلة قسمه في دورات دمشق», real-count
 * badge; TopicRowCard's compact rules (52dp floor, no cap). */
@Composable
private fun DoctorRowCard(name: String, questionCount: Int, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(LibColors.GoldTint),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    doctorInitial(name),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = LibColors.Maroon
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr(name),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(sy.medpro.watani.data.tr("أسئلة قسمه في دورات دمشق"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            DoctorCountBadge(questionCount)
        }
    }
}

/** The trailing real-count badge of a [DoctorRowCard]. */
@Composable
private fun DoctorCountBadge(questionCount: Int) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LibColors.GoldTint)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                questionCount.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = LibColors.Maroon
            )
            Text(sy.medpro.watani.data.tr("سؤال"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

/** Medallion letter: first letter of the name, title prefixes
 * («أ.د.» / «د.») set aside — «أ.د. حسام البردان» → «ح». */
private fun doctorInitial(name: String): String {
    val bare = name.trim()
        .removePrefix("أ.د.").removePrefix("أ. د.")
        .removePrefix("د.").trim()
    return bare.firstOrNull()?.toString() ?: "؟"
}

/** One compact topic row card of [TopicSelectionScreen] (same card in both layouts). */
@Composable
private fun TopicRowCard(name: String, questionCount: Int, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr(name),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("($questionCount سؤال)"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

/** صفوف سنوات ملف السنوات المستقل (مواد الجامعات — 1.2.44): تنازليًا،
 * الاسم كما بالملف («دمشق 2026») وعدد الأسئلة، وتفتح كويز السنة كاملة
 * مباشرة — بصفوف الجلسات نفسها (52dp حد أدنى، بلا سقف). */
private fun LazyListScope.yearSummaryRows(
    summaries: List<sy.medpro.watani.data.YearSummary>,
    onYearClick: (Int, String) -> Unit
) {
    items(summaries.sortedByDescending { it.year }) { summary ->
        LibCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            onClick = { onYearClick(summary.year, summary.name) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(sy.medpro.watani.data.tr(summary.name),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("(${summary.count} سؤال)"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}
