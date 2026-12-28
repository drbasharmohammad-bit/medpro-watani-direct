package sy.medpro.watani.ui.logbook

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.foundation.lazy.LazyListScope

internal fun logbookEditorUpdate(
    state: LogbookEditorState,
    context: Context,
    uid: String,
    transform: (LogbookEntry) -> LogbookEntry
) {
    val next = transform(state.draft).copy(
        updatedAt = maxOf(System.currentTimeMillis(), state.draft.updatedAt + 1),
        syncBlocked = false
    )
    state.draft = next
    state.dirty = true
    LogbookRepository.saveEntry(context, uid, next)
}

internal fun logbookEditorClose(state: LogbookEditorState, context: Context, uid: String, onClose: () -> Unit) {
    // تفريغ أخير عند وجود تحرير فعلي فقط: يضمن أن محتوى المسودة
    // المحرَّر هو المخزَّن حتى لو استبدل جلبٌ نسخةَ المستودع أثناءه.
    if (state.dirty) LogbookRepository.flushDraft(context, uid, state.draft)
    // إدخال أُنشئ من قالب ثم تُرك فارغًا تمامًا ولم يُزامَن قط: يُرمى
    // محليًا بلا قبر (لا وجود له بأي مكان آخر أصلًا).
    if (!state.draft.hasContent() && state.draft.syncedUpdatedAt == 0L) {
        LogbookRepository.discardLocal(context, uid, state.draft.id)
    }
    onClose()
}

/** The editor's header row (batch 5.7 extraction, verbatim). */
@Composable
internal fun LogbookEditorHeader(onBack: () -> Unit, onDeleteClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = sy.medpro.watani.data.tr("رجوع"))
        }
        Text(sy.medpro.watani.data.tr("توثيق حالة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.weight(1f))
        Text(sy.medpro.watani.data.tr("يُحفظ تلقائيًا"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onDeleteClick) {
            Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف"), tint = MaterialTheme.colorScheme.error)
        }
    }
}

/** The editor form's main lazy items (batch 5.7 extraction,
 * verbatim). */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.logbookEditorMainItems(
    state: LogbookEditorState,
    update: ((LogbookEntry) -> LogbookEntry) -> Unit
) {
    item {
        Text(sy.medpro.watani.data.tr("الاختصاص"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            items(LOGBOOK_SPECIALTIES) { sp ->
                FilterChip(
                    selected = state.draft.specialty == sp,
                    onClick = { update { it.copy(specialty = sp) } },
                    label = { Text(sp) }
                )
            }
        }
    }
    item {
        // 1.2.87: FlowRow — التاريخ وشريحتا اليوم/أمس يلتفان بدل الانضغاط.
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(sy.medpro.watani.data.tr("تاريخ المشاهدة: ${formatDay(state.draft.seenDate)}"), fontSize = 12.sp)
            FilterChip(
                selected = formatDay(state.draft.seenDate) == formatDay(System.currentTimeMillis()),
                onClick = { update { it.copy(seenDate = System.currentTimeMillis()) } },
                label = { Text(sy.medpro.watani.data.tr("اليوم"), maxLines = 1) }
            )
            FilterChip(
                selected = formatDay(state.draft.seenDate) == formatDay(System.currentTimeMillis() - DAY_MILLIS),
                onClick = { update { it.copy(seenDate = System.currentTimeMillis() - DAY_MILLIS) } },
                label = { Text(sy.medpro.watani.data.tr("أمس"), maxLines = 1) }
            )
        }
    }
    item {
        OutlinedTextField(
            value = state.draft.chiefComplaint,
            onValueChange = { v -> update { it.copy(chiefComplaint = v) } },
            label = { Text(sy.medpro.watani.data.tr("الشكاية الرئيسية")) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        OutlinedTextField(
            value = state.draft.diagnosis,
            onValueChange = { v -> update { it.copy(diagnosis = v) } },
            label = { Text(sy.medpro.watani.data.tr("التشخيص")) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        TextButton(onClick = { state.expanded = !state.expanded }) {
            Icon(if (state.expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            Text(sy.medpro.watani.data.tr(if (state.expanded) "إخفاء التفاصيل الإضافية" else "تفاصيل إضافية: القسم، الفحص، التحاليل، التدبير، الدروس"))
        }
    }
}

/** The editor form's expanded-detail lazy items (batch 5.7
 * extraction, verbatim). */
internal fun LazyListScope.logbookEditorDetailItems(
    state: LogbookEditorState,
    update: ((LogbookEntry) -> LogbookEntry) -> Unit
) {
    item {
        OutlinedTextField(
            value = state.draft.ward,
            onValueChange = { v -> update { it.copy(ward = v) } },
            label = { Text(sy.medpro.watani.data.tr("القسم / مكان المشاهدة")) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        OutlinedTextField(
            value = state.draft.keyFindings,
            onValueChange = { v -> update { it.copy(keyFindings = v) } },
            label = { Text(sy.medpro.watani.data.tr("أهم موجودات الفحص")) },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        OutlinedTextField(
            value = state.draft.investigations,
            onValueChange = { v -> update { it.copy(investigations = v) } },
            label = { Text(sy.medpro.watani.data.tr("التحاليل والاستقصاءات")) },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        OutlinedTextField(
            value = state.draft.management,
            onValueChange = { v -> update { it.copy(management = v) } },
            label = { Text(sy.medpro.watani.data.tr("التدبير")) },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
    }
    item {
        OutlinedTextField(
            value = state.draft.lessons,
            onValueChange = { v -> update { it.copy(lessons = v) } },
            label = { Text(sy.medpro.watani.data.tr("الدروس المستفادة")) },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
    }
}

/** The editor form's tags lazy item (batch 5.7 extraction,
 * verbatim). */
internal fun LazyListScope.logbookEditorTagsItem(
    state: LogbookEditorState,
    update: ((LogbookEntry) -> LogbookEntry) -> Unit
) {
    item {
        Text(sy.medpro.watani.data.tr("الوسوم"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (state.draft.tags.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                items(state.draft.tags) { tag ->
                    FilterChip(
                        selected = false,
                        onClick = { update { e -> e.copy(tags = e.tags - tag) } },
                        label = { Text(sy.medpro.watani.data.tr("#$tag ✕")) }
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            OutlinedTextField(
                value = state.tagInput,
                onValueChange = { state.tagInput = it },
                label = { Text(sy.medpro.watani.data.tr("وسم جديد")) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val t = state.tagInput.trim()
                    if (t.isNotEmpty() && t !in state.draft.tags) {
                        update { e -> e.copy(tags = e.tags + t) }
                    }
                    state.tagInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) { Text(sy.medpro.watani.data.tr("إضافة")) }
        }
        Spacer(Modifier.height(24.dp))
    }
}
