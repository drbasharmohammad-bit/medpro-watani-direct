package sy.medpro.watani.ui.quiz

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.medpro.watani.data.QUESTION_REPORT_MAX_COMMENT_CHARS
import sy.medpro.watani.data.QuestionReportReason
import sy.medpro.watani.data.QuestionReportsStore
import sy.medpro.watani.data.QuestionReportsSync
import sy.medpro.watani.data.VoiceNotePlayer
import sy.medpro.watani.data.VoiceNoteRecorder
import sy.medpro.watani.data.VoiceNoteStore
import sy.medpro.watani.data.VoiceNoteTimer
import sy.medpro.watani.data.VoiceNoteTimer.format
import sy.medpro.watani.data.buildQuestionReport
import sy.medpro.watani.data.buildVoiceNote
import sy.medpro.watani.ui.theme.brandInk
import java.io.File

/**
 * «إبلاغ» + «ملاحظة صوتية» + «ملاحظة كتابية» على السؤال
 * (1.2.74 + 1.2.76): three small header buttons next to
 * Share/Favorite — deliberately unobtrusive (same 32dp icon
 * buttons), they never disturb answering the question.
 *
 * - Report: a dialog with the five reasons + an optional short
 *   comment. The report is stored on the server (never
 *   Telegram), one row per (question, device), so the owner sees
 *   HOW MANY students reported the same question.
 * - Voice note: LOCAL-ONLY, for the student himself (owner
 *   correction 15:06, 5 Dec 2026 — the owner does NOT review
 *   voice notes). Record up to 2:00 (the owner's cap — not
 *   1:00), review it, save it on this device. On a question
 *   that already has a note the mic shows a dot, and the
 *   student can play it, re-record it, or delete it. The audio
 *   is AAC mono ~480 KB for a full 2 minutes and NEVER leaves
 *   the device — no upload, no server row.
 * - Written note (1.2.76): LOCAL-ONLY, same rule — the student
 *   types a short note (max 500 characters) on the question.
 *   The note icon shows the same dot when a note exists.
 */

/**
 * 1.2.80-fix: buttons only — the three dialogs' state used to
 * live here, but this composable's only call site is INSIDE the
 * question card's DropdownMenu, so closing the menu destroyed
 * the dialog state (the dialog never opened) and composing an
 * AlertDialog inside a Popup that closes in the same frame
 * crashed the app (BadTokenException). The state now lives in
 * [QuestionCardOverflowButton] and the dialogs render at card
 * level in [QuestionFeedbackDialogs]; these buttons only report
 * taps through their callbacks. The saved-note dots arrive as
 * plain values, refreshed by the owner when a dialog closes or
 * a note is saved/deleted.
 */
@Composable
internal fun QuestionFeedbackButtons(
    hasNote: Boolean,
    hasTextNote: Boolean,
    onReportClick: () -> Unit,
    onVoiceNoteClick: () -> Unit,
    onTextNoteClick: () -> Unit
) {
    IconButton(
        onClick = onReportClick,
        modifier = Modifier.size(48.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Flag,
            contentDescription = sy.medpro.watani.data.tr("إبلاغ عن هذا السؤال"),
            tint = brandInk(),
            modifier = Modifier.size(20.dp)
        )
    }
    Spacer(modifier = Modifier.width(4.dp))
    FeedbackDotButton(
        icon = Icons.Default.Mic,
        contentDescription = if (hasNote) "ملاحظة صوتية محفوظة على هذا السؤال" else "ملاحظة صوتية على هذا السؤال",
        hasDot = hasNote,
        onClick = onVoiceNoteClick
    )
    Spacer(modifier = Modifier.width(4.dp))
    FeedbackDotButton(
        icon = Icons.Default.NoteAlt,
        contentDescription = if (hasTextNote) "ملاحظة كتابية محفوظة على هذا السؤال" else "ملاحظة كتابية على هذا السؤال",
        hasDot = hasTextNote,
        onClick = onTextNoteClick
    )
}

/** One 48dp feedback button (minimum touch target) with a dot when something is saved
 * on this question (voice note, written note). Extracted so
 * QuestionFeedbackButtons stays under detekt's LongMethod cap —
 * the mic and the note buttons are the same shape. */
@Composable
private fun FeedbackDotButton(
    icon: ImageVector,
    contentDescription: String,
    hasDot: Boolean,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.size(48.dp)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = brandInk(),
                modifier = Modifier.size(20.dp)
            )
        }
        if (hasDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .align(Alignment.TopEnd)
                    .background(brandInk(), shape = CircleShape)
            )
        }
    }
}

// ─── Report dialog ────────────────────────────────────────────

private enum class ReportSendState { IDLE, SENDING, SENT, SAVED_PENDING }

@Composable
// 1.2.74: the dialog's branches ARE the dialog (five reasons +
// the comment field + the send states); splitting it would
// scatter one dialog across several composables for no gain.
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun QuestionReportDialog(feedback: QuestionFeedbackContext, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf(QuestionReportReason.WRONG_ANSWER) }
    var comment by remember { mutableStateOf("") }
    var sendState by remember { mutableStateOf(ReportSendState.IDLE) }
    AlertDialog(
        onDismissRequest = { if (sendState != ReportSendState.SENDING) onDismiss() },
        title = { Text(sy.medpro.watani.data.tr("إبلاغ عن هذا السؤال"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column {
                Text(sy.medpro.watani.data.tr("اختر سبب البلاغ — بتساعدنا نصحّح السؤال. البلاغ مجهول تمامًا."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(modifier = Modifier.selectableGroup()) {
                    QuestionReportReason.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = reason == option,
                                    onClick = { reason = option },
                                    role = Role.RadioButton
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = reason == option, onClick = { reason = option })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = sy.medpro.watani.data.tr(option.arabicLabel), fontSize = 14.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = comment,
                    onValueChange = { if (it.length <= QUESTION_REPORT_MAX_COMMENT_CHARS) comment = it },
                    label = { Text(sy.medpro.watani.data.tr("ملاحظة إضافية (اختياري)")) },
                    placeholder = { Text(sy.medpro.watani.data.tr("اكتب باختصار شو المشكلة…")) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (sendState == ReportSendState.SENT) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(sy.medpro.watani.data.tr("تم إرسال البلاغ — شكرًا لمساعدتك في تحسين البنك."),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk()
                    )
                }
                if (sendState == ReportSendState.SAVED_PENDING) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(sy.medpro.watani.data.tr("حُفظ البلاغ على جهازك وسيُرسل تلقائيًا عند توفر الاتصال."),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk()
                    )
                }
            }
        },
        confirmButton = {
            if (sendState == ReportSendState.SENT || sendState == ReportSendState.SAVED_PENDING) {
                TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إغلاق")) }
            } else {
                Button(
                    onClick = {
                        if (sendState == ReportSendState.SENDING) return@Button
                        sendState = ReportSendState.SENDING
                        scope.launch {
                            val report = buildQuestionReport(
                                questionKey = feedback.questionKey,
                                questionId = feedback.questionId,
                                sourcePath = feedback.sourcePath,
                                subject = feedback.subject,
                                title = feedback.title,
                                questionTextSnippet = feedback.questionTextSnippet,
                                reason = reason,
                                comment = comment,
                                context = context
                            )
                            if (report == null) {
                                sendState = ReportSendState.IDLE
                                return@launch
                            }
                            val store = QuestionReportsStore(context)
                            val entries = sy.medpro.watani.data.QuestionReportsOutboxLogic.enqueue(store.load(), report)
                            store.save(entries)
                            QuestionReportsSync.flushPending(context)
                            val stillPending = QuestionReportsStore(context).load()
                                .any { !it.sent && it.localId == report.localId }
                            sendState = if (stillPending) ReportSendState.SAVED_PENDING else ReportSendState.SENT
                        }
                    },
                    enabled = sendState != ReportSendState.SENDING
                ) {
                    if (sendState == ReportSendState.SENDING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(sy.medpro.watani.data.tr("إرسال البلاغ"))
                }
            }
        },
        dismissButton = {
            if (sendState != ReportSendState.SENT && sendState != ReportSendState.SAVED_PENDING) {
                TextButton(
                    onClick = onDismiss,
                    enabled = sendState != ReportSendState.SENDING
                ) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        }
    )
}

/** The recording countdown tick: how often the dialog re-reads the
 * recorder's elapsed time while recording. */
private const val VOICE_NOTE_TICK_MS: Long = 200L

// ─── Voice-note dialog ────────────────────────────────────────

private enum class VoiceNoteStage { IDLE, RECORDING, REVIEW, SAVED, EXISTING, FAILED_START, DENIED }

@Composable
// 1.2.74: a recording state machine (idle / recording / review /
// saved / existing / failed / denied) with a countdown, a player
// and a recorder - its branches are the machine itself, not
// extractable logic; splitting it would scatter the state.
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun QuestionVoiceNoteDialog(
    feedback: QuestionFeedbackContext,
    onDismiss: () -> Unit,
    onNoteChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { VoiceNoteStore(context) }
    val recorder = remember { VoiceNoteRecorder(context) }
    val player = remember { VoiceNotePlayer() }
    var existingNote by remember { mutableStateOf(store.get(feedback.questionKey)) }
    var stage by remember { mutableStateOf(if (existingNote != null) VoiceNoteStage.EXISTING else VoiceNoteStage.IDLE) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var recordedSeconds by remember { mutableStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var reachedCap by remember { mutableStateOf(false) }

    // The recorder/player own native resources: release them when
    // the dialog leaves the composition, whatever the stage.
    DisposableEffect(Unit) {
        onDispose {
            try {
                if (recorder.isRecording) recorder.cancel()
            } catch (_: Exception) {
            }
            player.release()
        }
    }

    // Live countdown while recording; the recorder ALSO stops
    // itself at 120 s, so the cap holds even if this loop dies.
    LaunchedEffect(stage) {
        if (stage != VoiceNoteStage.RECORDING) return@LaunchedEffect
        while (true) {
            elapsedMs = recorder.elapsedMs
            if (!recorder.isRecording || recorder.stoppedBecauseOfCap || VoiceNoteTimer.isAtCap(elapsedMs)) {
                reachedCap = recorder.stoppedBecauseOfCap || VoiceNoteTimer.isAtCap(elapsedMs)
                finishVoiceRecording(
                    recorder = recorder,
                    onFile = { file, seconds ->
                        recordedFile = file
                        recordedSeconds = seconds
                        stage = VoiceNoteStage.REVIEW
                    },
                    onTooShort = { stage = VoiceNoteStage.FAILED_START }
                )
                break
            }
            delay(VOICE_NOTE_TICK_MS)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            stage = VoiceNoteStage.DENIED
            return@rememberLauncherForActivityResult
        }
        startVoiceRecording(recorder, store) { ok -> stage = if (ok) VoiceNoteStage.RECORDING else VoiceNoteStage.FAILED_START }
    }

    fun requestAndStart() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceRecording(recorder, store) { ok ->
                stage = if (ok) VoiceNoteStage.RECORDING else VoiceNoteStage.FAILED_START
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Plays a file (the saved note or a just-recorded one) with
    // the shared play/pause state. A missing file simply does
    // nothing — the player reports failure, never a crash.
    fun togglePlay(file: File?) {
        val f = file ?: return
        if (!f.exists()) return
        if (isPlaying) {
            player.stop()
            isPlaying = false
        } else {
            isPlaying = player.play(f) { isPlaying = false }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (stage == VoiceNoteStage.RECORDING) return@AlertDialog
            player.stop()
            // REVIEW holds an unsaved recording: drop its file so
            // no orphaned audio is left behind (a SAVED note is
            // never touched here — it lives in the store).
            if (stage == VoiceNoteStage.REVIEW) {
                recordedFile?.delete()
                recordedFile = null
            }
            onDismiss()
        },
        title = { Text(sy.medpro.watani.data.tr("ملاحظة صوتية على هذا السؤال"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column {
                when (stage) {
                    VoiceNoteStage.IDLE -> {
                        Text(sy.medpro.watani.data.tr("سجّل ملاحظة صوتية لنفسك على هذا السؤال (شرح، تنبيه، أو سؤال)، " +
                                "لتتذكر المعلومة عندما تراجع السؤال. الملاحظة تُحفظ على جهازك " +
                                "أنت فقط ولا تُرسل إلى أي مكان. الحد الأقصى دقيقتان (2:00) — " +
                                "التسجيل يتوقف تلقائيًا عندها."),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }
                    VoiceNoteStage.RECORDING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color.Red,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(sy.medpro.watani.data.tr("${format(VoiceNoteTimer.elapsedSeconds(elapsedMs))} / 2:00"),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Red
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(sy.medpro.watani.data.tr("جارٍ التسجيل… اضغط «إيقاف» عند الانتهاء."), fontSize = 13.sp)
                    }
                    VoiceNoteStage.REVIEW -> {
                        Text(sy.medpro.watani.data.tr("مدة التسجيل: ${format(recordedSeconds)}" +
                                (if (reachedCap) " (وصلت للحد الأقصى دقيقتين)" else "") +
                                ". اسمعها قبل الحفظ."),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { togglePlay(recordedFile) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "إيقاف الاستماع" else "استماع للتسجيل",
                                    tint = brandInk(),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(sy.medpro.watani.data.tr(if (isPlaying) "جارٍ التشغيل…" else "استماع"), fontSize = 13.sp)
                        }
                    }
                    VoiceNoteStage.SAVED -> {
                        Text(sy.medpro.watani.data.tr("حُفظت الملاحظة على جهازك — بتقدر تسمعها كل ما رجعت لهذا السؤال."),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = brandInk()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { togglePlay(recordedFile) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "إيقاف الاستماع" else "استماع للملاحظة المحفوظة",
                                    tint = brandInk(),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(sy.medpro.watani.data.tr(if (isPlaying) "جارٍ التشغيل…" else "استماع"), fontSize = 13.sp)
                        }
                    }
                    VoiceNoteStage.EXISTING -> {
                        Text(sy.medpro.watani.data.tr("عندك ملاحظة محفوظة على هذا السؤال — مدتها ${format(existingNote?.durationSeconds ?: 0)}."),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { togglePlay(existingNote?.let { store.audioFile(it) }) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "إيقاف الاستماع" else "استماع للملاحظة المحفوظة",
                                    tint = brandInk(),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(sy.medpro.watani.data.tr(if (isPlaying) "جارٍ التشغيل…" else "استماع"), fontSize = 13.sp)
                        }
                    }
                    VoiceNoteStage.FAILED_START -> {
                        Text(sy.medpro.watani.data.tr("تعذّر بدء التسجيل — تأكد أن الميكروفون غير مستخدم من تطبيق آخر ثم أعد المحاولة."),
                            fontSize = 13.sp
                        )
                    }
                    VoiceNoteStage.DENIED -> {
                        Text(sy.medpro.watani.data.tr("التسجيل يحتاج إذن الميكروفون. يمكنك تفعيله من إعدادات التطبيق ثم المحاولة من جديد."),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (stage) {
                VoiceNoteStage.IDLE, VoiceNoteStage.FAILED_START -> {
                    Button(onClick = { requestAndStart() }) { Text(sy.medpro.watani.data.tr("بدء التسجيل")) }
                }
                VoiceNoteStage.RECORDING -> {
                    Button(
                        onClick = {
                            reachedCap = recorder.stoppedBecauseOfCap || VoiceNoteTimer.isAtCap(recorder.elapsedMs)
                            finishVoiceRecording(
                                recorder = recorder,
                                onFile = { file, seconds ->
                                    recordedFile = file
                                    recordedSeconds = seconds
                                    stage = VoiceNoteStage.REVIEW
                                },
                                onTooShort = { stage = VoiceNoteStage.FAILED_START }
                            )
                        }
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(sy.medpro.watani.data.tr("إيقاف"))
                    }
                }
                VoiceNoteStage.REVIEW -> {
                    Button(
                        onClick = {
                            val file = recordedFile ?: return@Button
                            val note = buildVoiceNote(
                                questionKey = feedback.questionKey,
                                questionId = feedback.questionId,
                                sourcePath = feedback.sourcePath,
                                subject = feedback.subject,
                                title = feedback.title,
                                audioFile = file,
                                durationSeconds = recordedSeconds
                            )
                            if (note == null) {
                                stage = VoiceNoteStage.FAILED_START
                                return@Button
                            }
                            // Local-only: the note is saved on this
                            // device and never sent anywhere.
                            store.save(note)
                            existingNote = note
                            onNoteChanged()
                            stage = VoiceNoteStage.SAVED
                        }
                    ) { Text(sy.medpro.watani.data.tr("حفظ على جهازي")) }
                }
                VoiceNoteStage.SAVED, VoiceNoteStage.EXISTING -> {
                    TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إغلاق")) }
                }
                VoiceNoteStage.DENIED -> {
                    Button(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    ) { Text(sy.medpro.watani.data.tr("فتح الإعدادات")) }
                }
            }
        },
        dismissButton = {
            when (stage) {
                VoiceNoteStage.REVIEW -> {
                    TextButton(
                        onClick = {
                            player.stop()
                            recordedFile?.delete()
                            recordedFile = null
                            stage = VoiceNoteStage.IDLE
                        }
                    ) { Text(sy.medpro.watani.data.tr("إعادة التسجيل")) }
                }
                VoiceNoteStage.EXISTING -> {
                    Row {
                        TextButton(
                            onClick = {
                                player.stop()
                                stage = VoiceNoteStage.IDLE
                            }
                        ) { Text(sy.medpro.watani.data.tr("إعادة التسجيل")) }
                        TextButton(
                            onClick = {
                                player.stop()
                                store.delete(feedback.questionKey)
                                existingNote = null
                                onNoteChanged()
                                stage = VoiceNoteStage.IDLE
                            }
                        ) { Text(sy.medpro.watani.data.tr("حذف الملاحظة")) }
                    }
                }
                VoiceNoteStage.DENIED, VoiceNoteStage.IDLE, VoiceNoteStage.FAILED_START -> {
                    TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إلغاء")) }
                }
                else -> {
                }
            }
        }
    )
}

/** Starts a fresh recording into a new pending file. */
private fun startVoiceRecording(
    recorder: VoiceNoteRecorder,
    store: VoiceNoteStore,
    onResult: (Boolean) -> Unit
) {
    val file = store.newAudioFile()
    val ok = recorder.start(file)
    if (!ok) file.delete()
    onResult(ok)
}

/** Stops the recorder and reports the finished file (or the
 * too-short failure). A stop exactly at the cap still yields
 * the file — the recording was already capped at 120 s. */
private fun finishVoiceRecording(
    recorder: VoiceNoteRecorder,
    onFile: (File, Int) -> Unit,
    onTooShort: () -> Unit
) {
    val seconds = VoiceNoteTimer.elapsedSeconds(recorder.elapsedMs)
    val file = recorder.stop()
    if (file == null || seconds < 1) {
        file?.delete()
        onTooShort()
        return
    }
    onFile(file, seconds.coerceAtMost(sy.medpro.watani.data.VOICE_NOTE_MAX_SECONDS))
}

/** 1.2.80-fix: which feedback dialog the card shows, if any.
 * Owned by [QuestionCardOverflowButton] — above the overflow
 * menu, so closing the menu can never destroy it. */
internal enum class FeedbackDialog { REPORT, VOICE_NOTE, TEXT_NOTE }

/** 1.2.80-fix: the three feedback dialogs, rendered as siblings
 * of the overflow menu's DropdownMenu at card level — never
 * inside the menu's Popup. Closing the menu therefore cannot
 * destroy their state (the 1.2.80 crash: an AlertDialog composed
 * inside a Popup that closes in the same frame). The dialogs
 * themselves are unchanged. */
@Composable
internal fun QuestionFeedbackDialogs(
    feedback: QuestionFeedbackContext,
    visibleDialog: FeedbackDialog?,
    onDialogDismiss: (FeedbackDialog) -> Unit,
    onNoteChanged: (FeedbackDialog) -> Unit
) {
    if (visibleDialog == FeedbackDialog.REPORT) {
        QuestionReportDialog(feedback = feedback, onDismiss = { onDialogDismiss(FeedbackDialog.REPORT) })
    }
    if (visibleDialog == FeedbackDialog.VOICE_NOTE) {
        QuestionVoiceNoteDialog(
            feedback = feedback,
            onDismiss = { onDialogDismiss(FeedbackDialog.VOICE_NOTE) },
            onNoteChanged = { onNoteChanged(FeedbackDialog.VOICE_NOTE) }
        )
    }
    if (visibleDialog == FeedbackDialog.TEXT_NOTE) {
        QuestionTextNoteDialog(
            feedback = feedback,
            onDismiss = { onDialogDismiss(FeedbackDialog.TEXT_NOTE) },
            onNoteChanged = { onNoteChanged(FeedbackDialog.TEXT_NOTE) }
        )
    }
}
