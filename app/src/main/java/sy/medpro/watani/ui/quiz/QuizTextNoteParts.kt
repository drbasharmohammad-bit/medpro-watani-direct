package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.TEXT_NOTE_MAX_CHARS
import sy.medpro.watani.data.TextNoteStore
import sy.medpro.watani.data.TextNoteTarget
import sy.medpro.watani.data.buildTextNote

/**
 * «ملاحظة كتابية» على السؤال (1.2.76): the written companion
 * to the voice note — same 32dp button next to the mic, same
 * dot when a note exists, same local-only rule (the note lives
 * on this device only and is never uploaded or reviewed).
 *
 * The student types a short note (max 500 characters — the
 * same cap as a report comment), saves it, edits it later, or
 * deletes it. A blank note cannot be saved; deleting is the
 * explicit «حذف الملاحظة» button shown only when a note exists.
 */
@Composable
internal fun QuestionTextNoteDialog(
    feedback: QuestionFeedbackContext,
    onDismiss: () -> Unit,
    onNoteChanged: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { TextNoteStore(context) }
    val existing = remember(feedback.questionKey) { store.get(feedback.questionKey) }
    var text by remember(feedback.questionKey) { mutableStateOf(existing?.text ?: "") }
    val canSave = text.isNotBlank() && text != (existing?.text ?: "")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sy.medpro.watani.data.tr("ملاحظة كتابية على هذا السؤال"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column {
                Text(sy.medpro.watani.data.tr("اكتب تذكيرًا قصيرًا لنفسك — فكرة، فخ، سطر يلخّص السؤال. الملاحظة على جهازك فقط ولا يراها أحد."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                QuestionTextNoteField(
                    text = text,
                    hasExisting = existing != null,
                    onTextChange = { text = it },
                    onDelete = {
                        store.delete(feedback.questionKey)
                        onNoteChanged()
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val note = buildTextNote(
                        target = TextNoteTarget(
                            questionKey = feedback.questionKey,
                            questionId = feedback.questionId,
                            sourcePath = feedback.sourcePath,
                            subject = feedback.subject,
                            title = feedback.title
                        ),
                        text = text
                    ) ?: return@Button
                    store.save(note)
                    onNoteChanged()
                    onDismiss()
                },
                enabled = canSave
            ) { Text(sy.medpro.watani.data.tr("حفظ")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إلغاء")) }
        }
    )
}

/** The note's text field + character counter + delete button
 * (shown only when a note exists). Extracted so the dialog
 * stays under detekt's LongMethod cap. */
@Composable
private fun QuestionTextNoteField(
    text: String,
    hasExisting: Boolean,
    onTextChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    OutlinedTextField(
        value = text,
        onValueChange = { if (it.length <= TEXT_NOTE_MAX_CHARS) onTextChange(it) },
        label = { Text(sy.medpro.watani.data.tr("ملاحظتك")) },
        placeholder = { Text(sy.medpro.watani.data.tr("اكتب هنا…")) },
        maxLines = 6,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(text = sy.medpro.watani.data.tr("${text.length}/$TEXT_NOTE_MAX_CHARS"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.weight(1f))
        if (hasExisting) {
            TextButton(onClick = onDelete) {
                Text(sy.medpro.watani.data.tr("حذف الملاحظة"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
