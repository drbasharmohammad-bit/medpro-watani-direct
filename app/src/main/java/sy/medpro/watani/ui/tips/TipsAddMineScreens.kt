@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.tips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import sy.medpro.watani.data.OutboxTip
import sy.medpro.watani.data.ProfileNameStore
import sy.medpro.watani.data.TipLocalStatus
import sy.medpro.watani.data.TipsContract
import sy.medpro.watani.data.TipsOutboxLogic
import sy.medpro.watani.data.TipsRepository
import sy.medpro.watani.data.TipsValidation
import sy.medpro.watani.data.tipAuthorDisplay
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.library.libGoldText

// ---------------------------------------------------------------
// Add form
// ---------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
private fun TipsAddContent(
    subject: String,
    initialSectionId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid }
    var sectionId by remember { mutableStateOf(initialSectionId ?: TipsContract.SECTION_IDS.first()) }
    var text by remember { mutableStateOf("") }
    var name by remember {
        mutableStateOf(
            ProfileNameStore.savedName(context, uid)
                ?: FirebaseAuth.getInstance().currentUser?.displayName
                ?: ""
        )
    }
    var anonymous by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf(false) }
    val canWrite = TipsRepository.canWrite(context)
    val validationError = TipsValidation.errorFor(text)
    val counter = text.trim().length

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(sy.medpro.watani.data.tr("المادة: $subject"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(sy.medpro.watani.data.tr("القسم"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        // 1.2.87: FlowRow بدل صفوف chunked(2) — الأقسام تلتف بعرضها الطبيعي.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TipsContract.SECTIONS.forEach { (id, title) ->
                FilterChip(
                    selected = sectionId == id,
                    onClick = { sectionId = id },
                    label = { Text(sy.medpro.watani.data.tr(title), fontSize = 12.sp, maxLines = 1) }
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(sy.medpro.watani.data.tr("نص النصيحة")) },
            placeholder = { Text(sy.medpro.watani.data.tr("اكتب نصيحة قصيرة ومفيدة لزملائك…")) },
            minLines = 4,
            maxLines = 8,
            isError = text.isNotEmpty() && validationError != null,
            supportingText = {
                Text(sy.medpro.watani.data.tr(when {
                        text.isNotEmpty() && validationError != null -> validationError
                        else -> "$counter / ${TipsValidation.MAX_LENGTH} حرف (الحد الأدنى ${TipsValidation.MIN_LENGTH})"
                    }))
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(sy.medpro.watani.data.tr("الاسم الذي سيظهر مع النصيحة")) },
            singleLine = true,
            enabled = !anonymous,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = anonymous,
                onCheckedChange = { anonymous = it },
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("بدون اسم"), fontSize = 14.sp)
        }
        if (!canWrite) {
            Text(sy.medpro.watani.data.tr("إضافة النصائح متاحة حاليًا للمفعّلين فقط — يمكنك تصفّح كل النصائح المنشورة بحرية."),
                fontSize = 13.sp,
                color = libGoldText(),
                fontWeight = FontWeight.Bold
            )
        }
        Button(
            onClick = {
                val engine = TipsRepository.engine(context)
                if (engine != null) {
                    engine.add(
                        subject = subject,
                        sectionId = sectionId,
                        text = text,
                        authorName = if (anonymous) null else name
                    )
                    // Best-effort immediate flush; failure leaves the
                    // tip in the outbox (بانتظار الإرسال) — the local
                    // save above is the success the student sees.
                    scope.launch { engine.flush() }
                }
                savedMessage = true
            },
            enabled = canWrite && validationError == null,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(sy.medpro.watani.data.tr("إرسال النصيحة"))
        }
        Text(sy.medpro.watani.data.tr("تُحفظ نصيحتك على جهازك فورًا وتُرسل عند توفر الاتصال، ثم تظهر لزملائك بعد المراجعة."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (savedMessage) {
        AlertDialog(
            onDismissRequest = { savedMessage = false; onDone() },
            confirmButton = {
                TextButton(onClick = { savedMessage = false; onDone() }) { Text(sy.medpro.watani.data.tr("حسنًا")) }
            },
            title = { Text(sy.medpro.watani.data.tr("تم الحفظ")) },
            text = { Text(sy.medpro.watani.data.tr("حُفظت نصيحتك وستُرسل للمراجعة — تابع حالتها من «إضافاتي».")) }
        )
    }
}

// ---------------------------------------------------------------
// Mine
// ---------------------------------------------------------------

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
private fun TipsMineContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { TipsRepository.engine(context) }
    val mine by (engine?.mine?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList<OutboxTip>()) })
    var editing by remember { mutableStateOf<OutboxTip?>(null) }
    var editText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<OutboxTip?>(null) }
    var confirmEditPublished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        engine?.let { scope.launch { it.syncNow() } }
    }

    if (engine == null) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(sy.medpro.watani.data.tr("سجّل الدخول أولًا لترى إضافاتك."), fontWeight = FontWeight.Bold)
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr("حالة نصائحك كما هي الآن — المحلية أولًا، وحالة الخادم تُحدَّث عند كل مزامنة."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { scope.launch { engine.syncNow() } }) {
                Icon(Icons.Default.Refresh, contentDescription = sy.medpro.watani.data.tr("تحديث الحالة"), tint = brandInk())
            }
        }
        if (mine.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(sy.medpro.watani.data.tr("لا إضافات بعد."), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("أضف أول نصيحة من صفحة أي مادة وستظهر هنا مع حالتها."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(mine, key = { it.localId }) { tip ->
                    MineTipCard(
                        tip = tip,
                        onEdit = {
                            editing = tip
                            editText = tip.text
                            confirmEditPublished = false
                        },
                        onDelete = { confirmDelete = tip }
                    )
                }
            }
        }
    }

    val editTarget = editing
    if (editTarget != null) {
        val editError = TipsValidation.errorFor(editText)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(sy.medpro.watani.data.tr("تعديل النصيحة")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editTarget.status == TipLocalStatus.PUBLISHED && !confirmEditPublished) {
                        Text(sy.medpro.watani.data.tr("هذه النصيحة منشورة — تعديلها يعيدها إلى المراجعة قبل أن تظهر مجددًا."),
                            fontSize = 13.sp,
                            color = libGoldText(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        minLines = 3,
                        maxLines = 6,
                        isError = editError != null,
                        supportingText = { Text(editError ?: "${editText.trim().length} / ${TipsValidation.MAX_LENGTH}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editError == null,
                    onClick = {
                        if (editTarget.status == TipLocalStatus.PUBLISHED && !confirmEditPublished) {
                            confirmEditPublished = true
                        } else {
                            engine.edit(editTarget.localId, editText)
                            scope.launch { engine.flush() }
                            editing = null
                        }
                    }
                ) { Text(sy.medpro.watani.data.tr(if (editTarget.status == TipLocalStatus.PUBLISHED && !confirmEditPublished) "أفهم، متابعة" else "حفظ التعديل")) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }

    val deleteTarget = confirmDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(sy.medpro.watani.data.tr("حذف النصيحة")) },
            text = { Text(sy.medpro.watani.data.tr("سيتم حذف هذه النصيحة نهائيًا. متابعة؟")) },
            confirmButton = {
                TextButton(onClick = {
                    engine.delete(deleteTarget.localId)
                    scope.launch { engine.flush() }
                    confirmDelete = null
                }) { Text(sy.medpro.watani.data.tr("حذف")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}

@Composable
private fun MineTipCard(
    tip: OutboxTip,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    LibCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sy.medpro.watani.data.tr("${tip.subject} • ${TipsContract.sectionTitle(tip.sectionId) ?: tip.sectionId}"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    TipsOutboxLogic.statusLabel(tip.status),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (tip.status) {
                        TipLocalStatus.PUBLISHED -> libGoldText()
                        TipLocalStatus.REJECTED -> MaterialTheme.colorScheme.error
                        else -> brandInk()
                    }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(tip.text), fontSize = 14.sp, lineHeight = 22.sp)
            if (tip.status == TipLocalStatus.REJECTED && !tip.rejectReason.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(sy.medpro.watani.data.tr("سبب الرفض: ${tip.rejectReason}"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                tipAuthorDisplay(tip.authorName),
                fontSize = 11.sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = sy.medpro.watani.data.tr("تعديل"), tint = brandInk())
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف"), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** ترويسة قائمة المواد: شرح القسم + بطاقة «إضافاتي». */
@Composable
internal fun TipsIntroHeader(onOpenMine: () -> Unit) {
    Column {
        Text(sy.medpro.watani.data.tr("نصائح من زملائك الطلاب، مرتّبة حسب المادة والقسم — وما تضيفه يصل بعد مراجعة سريعة."),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        LibCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenMine) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = brandInk())
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(sy.medpro.watani.data.tr("إضافاتي"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(sy.medpro.watani.data.tr("نصائحك وحالتها: بانتظار الإرسال، قيد المراجعة، منشورة، أو مرفوضة مع السبب."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** منطق توجيه الزوادة النقي: عناوين الشاشات. (مسارات الرجوع لم
 * تعد خريطة آباء ثابتة — صارت مكدّس الزيارة الحقيقي داخل
 * TipsRootScreen منذ بناء 1.2.54.) */
internal object TipsRouting {

    /** عنوان شاشة مسار الزوادة الحالي. */
    fun title(route: TipsRoute): String = when (route) {
        TipsRoute.Subjects -> "زوادة الطالب"
        is TipsRoute.Subject -> route.subject
        is TipsRoute.Section -> TipsContract.sectionTitle(route.sectionId) ?: "زوادة الطالب"
        is TipsRoute.Add -> "أضف نصيحة"
        TipsRoute.Mine -> "إضافاتي"
    }
}

/** محتوى المسار الحالي (شاشات الزوادة الخمس). [onRoute] تنقّل
 * أمامي يدفع على مكدّس الزيارة، و[onPop] عودة خطوة واحدة —
 * شاشة الإضافة عند إتمامها ترجع لما قبلها لا تدفع وجهة جديدة. */
@Composable
internal fun TipsRouteContent(
    route: TipsRoute,
    onRoute: (TipsRoute) -> Unit,
    onPop: () -> Unit
) {
    when (route) {
        TipsRoute.Subjects -> TipsSubjectsContent(
            onOpenSubject = { onRoute(TipsRoute.Subject(it)) },
            onOpenMine = { onRoute(TipsRoute.Mine) }
        )
        is TipsRoute.Subject -> TipsSubjectContent(
            subject = route.subject,
            onOpenSection = { onRoute(TipsRoute.Section(route.subject, it)) },
            onAdd = { onRoute(TipsRoute.Add(route.subject, null)) }
        )
        is TipsRoute.Section -> TipsSectionContent(
            subject = route.subject,
            sectionId = route.sectionId,
            onAdd = { onRoute(TipsRoute.Add(route.subject, route.sectionId)) }
        )
        is TipsRoute.Add -> TipsAddContent(
            subject = route.subject,
            initialSectionId = route.sectionId,
            onDone = onPop
        )
        TipsRoute.Mine -> TipsMineContent()
    }
}
