package sy.medpro.watani.ui.logbook

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.auth.GoogleSignInHelper
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000
internal const val DAY_MILLIS = 86400000L
private const val MAX_DRAFT_BYTES = 20480

internal fun formatDay(millis: Long): String =
    SimpleDateFormat("yyyy/MM/dd", Locale("ar")).format(Date(millis))

/**
 * شاشة «سجلّ حالاتي السريرية» — قائمة منظمة + محرّر كتابة سريعة.
 * السجل بيانات الطالب الشخصية: متاح لكل مسجّل دخول Google (لا علاقة له
 * بالتفعيل)، ومحفوظ محليًا فورًا ومزامَن سحابيًا على حسابه.
 */
@Composable
fun LogbookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var user by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> user = auth.currentUser }
        FirebaseAuth.getInstance().addAuthStateListener(listener)
        onDispose { FirebaseAuth.getInstance().removeAuthStateListener(listener) }
    }

    // 1.2.115: زر رجوع الشاشة العلوي أثناء تحرير إدخال
    // يغلق المحرّر لقائمة السجل (بنفس إغلاقه الحافظ) —
    // كان يخرج من السجل كله متجاوزاً القائمة.
    val editorClose = remember { mutableStateOf<(() -> Unit)?>(null) }
    DrawerScreenScaffold(
        title = sy.medpro.watani.data.tr("سجلّ حالاتي السريرية"),
        onBack = { editorClose.value?.invoke() ?: onBack() }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            val currentUser = user
            if (currentUser == null) {
                LogbookSignedOutState()
            } else {
                LogbookMain(
                    context = context,
                    user = currentUser,
                    onEditorCloseChange = { editorClose.value = it }
                )
            }
        }
    }
}

@Composable
private fun LogbookSignedOutState() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(shape = CircleShape, color = GoldAccent.copy(alpha = 0.18f), modifier = Modifier.size(96.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.NoteAlt, contentDescription = null, tint = brandInk(), modifier = Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(sy.medpro.watani.data.tr("سجلّك مربوط بحسابك"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(sy.medpro.watani.data.tr("سجلّ الحالات بياناتك الشخصية: تُحفظ على جهازك فورًا وتُزامَن سحابيًا مع حساب Google الخاص بك، فتصلها من " +
                "أي جهاز تدخل منه بنفس الحساب ولا تضيع بحذف التطبيق. سجّل دخولك لبدء التوثيق."),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                busy = true
                scope.launch {
                    GoogleSignInHelper.signInWithGoogle(context)
                    busy = false
                }
            },
            enabled = !busy,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text(sy.medpro.watani.data.tr(if (busy) "جارٍ تسجيل الدخول…" else "تسجيل الدخول بـ Google")) }
    }
}

@Composable
private fun LogbookMain(
    context: Context,
    user: FirebaseUser,
    onEditorCloseChange: ((() -> Unit)?) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val entries by LogbookRepository.entriesFlow.collectAsStateWithLifecycle()
    val syncInfo by LogbookRepository.syncInfo.collectAsStateWithLifecycle()
    val state = remember { LogbookMainState() }

    LaunchedEffect(user.uid) {
        LogbookRepository.switchAccount(context, user.uid)
        // بوابة جاهزية: لا تُعرض القائمة قبل تبديل المخزن فعليًا — بلا هذا
        // قد يلمح إطارٌ أول إدخالات الحساب السابق (مراجعة مستقلة).
        state.readyUid = user.uid
        LogbookRepository.syncNow(context)
    }

    val filtered = remember(entries, state.query, state.specialtyFilter) {
        entries.filter { e ->
            (state.specialtyFilter == null || e.specialty == state.specialtyFilter) &&
                (state.query.isBlank() || listOf(
                    e.chiefComplaint, e.diagnosis, e.keyFindings, e.investigations,
                    e.management, e.lessons, e.ward, e.specialty
                ).any { it.contains(state.query, ignoreCase = true) } || e.tags.any { it.contains(state.query, ignoreCase = true) })
        }
    }
    val weekCount = remember(entries) {
        val weekAgo = System.currentTimeMillis() - WEEK_MILLIS
        entries.count { it.seenDate >= weekAgo }
    }
    val presentSpecialties = remember(entries) { entries.map { it.specialty }.filter { it.isNotBlank() }.distinct() }

    // فرع المحرّر بعد كل نداءات remember أعلاه عمدًا: عودة مبكرة قبلها كانت
    // ستغيّر ترتيب الخطافات بين إعادة تركيب وأخرى (خطر فساد حالة Compose).
    val editing = state.editingId?.let { id -> entries.firstOrNull { it.id == id } }
    // خطّاف غير مشروط (نُقل خارج الفرع بمراجعة مستقلة): إدخال مفتوح حُذف أو
    // استُبدل من مزامنة/تبديل حساب — عودة هادئة للقائمة.
    LaunchedEffect(state.editingId, editing) {
        if (state.editingId != null && editing == null) state.editingId = null
    }
    if (state.readyUid != user.uid) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(sy.medpro.watani.data.tr("جارٍ تحميل سجلّك…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (editing != null) {
        LogbookEditor(
            context = context,
            uid = user.uid,
            entry = editing,
            onRegisterClose = onEditorCloseChange,
            onClose = {
                state.editingId = null
                scope.launch { LogbookRepository.syncNow(context) }
            }
        )
        return
    }

    LogbookListColumn(state, LogbookListData(entries, filtered, presentSpecialties, weekCount), syncInfo)

    if (state.showTemplates) {
        TemplatePickerDialog(
            onDismiss = { state.showTemplates = false },
            onPick = { specialty ->
                state.showTemplates = false
                val created = LogbookRepository.createEntry(context, user.uid, specialty)
                state.editingId = created.id
            }
        )
    }
}

/** The logbook list screen's snapshot state (batch 5.7 extraction:
 * the screen's remembered values, grouped so the list child stays
 * within the parameter budget; initial values are the screen's
 * own, verbatim). */
internal class LogbookMainState {
    var query by mutableStateOf("")
    var specialtyFilter by mutableStateOf<String?>(null)
    var showTemplates by mutableStateOf(false)
    var editingId by mutableStateOf<String?>(null)
    var readyUid by mutableStateOf<String?>(null)
}

/** The logbook list's derived data bundle (batch 5.7 extraction). */
internal data class LogbookListData(
    val entries: List<LogbookEntry>,
    val filtered: List<LogbookEntry>,
    val presentSpecialties: List<String>,
    val weekCount: Int
)

/** The logbook list column (batch 5.7 extraction, verbatim). */
@Composable
private fun LogbookListColumn(state: LogbookMainState, data: LogbookListData, syncInfo: LogbookSyncInfo) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LogbookListHeaderCard(data, syncInfo)

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { state.showTemplates = true },
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(sy.medpro.watani.data.tr("  حالة جديدة — اختر الاختصاص وابدأ"))
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it },
            label = { Text(sy.medpro.watani.data.tr("ابحث بشكاية أو تشخيص أو وسم…")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        LogbookSpecialtyFilterRow(state, data)

        if (data.filtered.isEmpty()) {
            LogbookEmptyState(hasEntries = data.entries.isNotEmpty(), onAdd = { state.showTemplates = true })
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 10.dp, bottom = 16.dp)
            ) {
                items(data.filtered, key = { it.id }) { entry ->
                    LogbookEntryCard(entry = entry, onClick = { state.editingId = entry.id })
                }
            }
        }
    }
}


@Composable
private fun LogbookEmptyState(hasEntries: Boolean, onAdd: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(shape = CircleShape, color = GoldAccent.copy(alpha = 0.18f), modifier = Modifier.size(96.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MedicalServices, contentDescription = null, tint = brandInk(), modifier = Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(sy.medpro.watani.data.tr(if (hasEntries) "لا نتائج مطابقة" else "لا حالات موثّقة بعد"),
            fontWeight = FontWeight.Bold, fontSize = 17.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(sy.medpro.watani.data.tr(if (hasEntries) "جرّب كلمة بحث أخرى أو ألغِ فلتر الاختصاص."
            else "وثّق أول حالة تشاهدها بمناوبتك — القالب جاهز وتُحفظ كتابتك تلقائيًا على جهازك وتُزامَن مع حسابك."),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
        if (!hasEntries) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAdd,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text(sy.medpro.watani.data.tr("أضف أول حالة")) }
        }
    }
}

@Composable
private fun LogbookEntryCard(entry: LogbookEntry, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MedicalServices, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
                Text(sy.medpro.watani.data.tr(" ${entry.specialty.ifBlank { "حالة" }}"),
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk()
                )
                Spacer(Modifier.weight(1f))
                Text(formatDay(entry.seenDate), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val headline = entry.chiefComplaint.ifBlank { entry.diagnosis }
            if (headline.isNotBlank()) {
                Text(headline, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            }
            if (entry.diagnosis.isNotBlank() && entry.diagnosis != headline) {
                Text(sy.medpro.watani.data.tr("التشخيص: ${entry.diagnosis}"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (entry.tags.isNotEmpty()) {
                Text(
                    entry.tags.joinToString("  ") { "#$it" },
                    fontSize = 11.sp, color = brandInk(), modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TemplatePickerDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(sy.medpro.watani.data.tr("اختر اختصاص الحالة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sy.medpro.watani.data.tr("لمسة واحدة تنشئ الحالة وتفتح المحرّر — الكتابة تُحفظ تلقائيًا."),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                )
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(LOGBOOK_SPECIALTIES) { sp ->
                        TextButton(
                            onClick = { onPick(sp) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MedicalServices, contentDescription = null, tint = brandInk(), modifier = Modifier.size(18.dp))
                                Text(sy.medpro.watani.data.tr("  $sp"), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        }
    }
}

/**
 * محرّر الكتابة السريعة: كل تغيير يُحفظ محليًا فورًا عبر المستودع
 * (لا زر حفظ)، وupdatedAt يرتفع رتيبًا مع كل تغيير (الأكبر بين الآن
 * والطابع السابق +1) — خنقٌ زمني سابق كان يبتلع تحريرَ إعادةِ فتحٍ فورية
 * بصمت فأزالته المراجعة المستقلة: كل تحرير يجب أن يصير «معلّقًا» حتمًا.
 */
@Composable
private fun LogbookEditor(
    context: Context,
    uid: String,
    entry: LogbookEntry,
    onClose: () -> Unit,
    onRegisterClose: ((() -> Unit)?) -> Unit = {}
) {
    val state = remember(entry.id) { LogbookEditorState(entry) }
    var confirmDelete by remember { mutableStateOf(false) }

    // 1.2.115: تسجيل إغلاق المحرّر الحافظ لزر رجوع الشاشة.
    androidx.compose.runtime.SideEffect {
        onRegisterClose { logbookEditorClose(state, context, uid, onClose) }
    }
    DisposableEffect(Unit) {
        onDispose { onRegisterClose(null) }
    }

    // زر الرجوع النظامي يمر بـclose() نفسها (رمي المسودة الفارغة والتفريغ
    // الأخير) بدل تجاوزها لإغلاق الشاشة كلها.
    BackHandler { logbookEditorClose(state, context, uid, onClose) }

    // تنبيه حجم حي: حدّ المزامنة السحابية 20KB بايتات — فوقه يبقى الإدخال
    // محفوظًا محليًا فقط، فيُقال للمستخدم هنا لا يُترك معلّقًا بصمت.
    val draftOversized = remember(state.draft) {
        state.draft.toDataJson().toString().toByteArray(Charsets.UTF_8).size > MAX_DRAFT_BYTES
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LogbookEditorHeader(
            onBack = { logbookEditorClose(state, context, uid, onClose) },
            onDeleteClick = { confirmDelete = true }
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(sy.medpro.watani.data.tr("وثّق بصورة مجهّلة تعليمية — دون أسماء مرضى أو أرقام ملفات أو أي ما يدلّ عليهم."),
                fontSize = 12.sp, modifier = Modifier.padding(12.dp)
            )
        }
        if (draftOversized) {
            Text(sy.medpro.watani.data.tr("هذا الإدخال تجاوز حدّ المزامنة السحابية (20KB) — محفوظ بجهازك، ولن يُرفع لحسابك حتى تقلّص نصّه."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            logbookEditorMainItems(state) { t -> logbookEditorUpdate(state, context, uid, t) }
            if (state.expanded) {
                logbookEditorDetailItems(state) { t -> logbookEditorUpdate(state, context, uid, t) }
            }
            logbookEditorTagsItem(state) { t -> logbookEditorUpdate(state, context, uid, t) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(sy.medpro.watani.data.tr("حذف هذه الحالة؟")) },
            text = { Text(sy.medpro.watani.data.tr("سيُحذف التوثيق من جهازك ومن حسابك عند المزامنة، ولا يمكن التراجع.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    LogbookRepository.deleteEntry(context, uid, state.draft.id)
                    onClose()
                }) { Text(sy.medpro.watani.data.tr("حذف"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}






