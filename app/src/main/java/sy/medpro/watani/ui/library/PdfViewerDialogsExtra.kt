package sy.medpro.watani.ui.library

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.draw.clip

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.verticalScroll

// Reader dialogs, split out of PdfViewerDialogs.kt (1.2.75):
// the note editor, password, thumbnail-grid and named-bookmark
// dialogs live here so the dialogs file stays under detekt's
// TooManyFunctions cap. Same package, same behaviour - only the
// file changed.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk

/** The thumbnail grid shows 3 columns. */
private const val THUMBNAIL_GRID_COLUMNS: Int = 3

/**
 * The highlight-note editor (1.2.75, P0-4): the student's own
 * free-text note on one highlight. Saving writes it into the
 * highlight and persists the list at once; clearing the field
 * removes the note.
 */
@Composable
internal fun PdfReaderScope.PdfNoteEditorDialog() {
    val th = editingNoteHighlight
    if (th != null) {
        AlertDialog(
            onDismissRequest = { editingNoteHighlight = null },
            title = { Text(sy.medpro.watani.data.tr("ملاحظة على التظليل")) },
            text = {
                Column(
                    Modifier.imePadding().heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                        fontSize = 13.sp, maxLines = 2
                    )
                    TextField(
                        value = highlightNoteDraft,
                        onValueChange = { highlightNoteDraft = it },
                        placeholder = { Text(sy.medpro.watani.data.tr("اكتب ملاحظتك…")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val idx = textHighlights.indexOf(th)
                    if (idx >= 0) {
                        val updated = textHighlights.toMutableList()
                        updated[idx] = th.copy(
                            note = highlightNoteDraft.trim().ifEmpty { null }
                        )
                        textHighlights = updated
                        saveTextHighlights()
                    }
                    editingNoteHighlight = null
                }) { Text(sy.medpro.watani.data.tr("حفظ")) }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteHighlight = null }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}

/**
 * The password prompt (1.2.75, P1-7): a locked book reports the
 * failure through the open effect, and this dialog asks for the
 * password. Confirm re-keys the open effect with the typed
 * password (passwordAttempt++); a wrong password brings the
 * dialog back with the error line. Dismissing goes back — a
 * locked book cannot be read without its password.
 */
@Composable
internal fun PdfReaderScope.PdfPasswordDialog() {
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { onBack() },
            title = { Text(sy.medpro.watani.data.tr("هذا الكتاب مقفل بكلمة مرور")) },
            text = {
                Column(
                    Modifier.imePadding().heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (passwordError) {
                        Text(sy.medpro.watani.data.tr("كلمة المرور غير صحيحة — جرّب مرة أخرى"),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    TextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        singleLine = true,
                        placeholder = { Text(sy.medpro.watani.data.tr("كلمة المرور")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        passwordError = false
                        showPasswordDialog = false
                        passwordAttempt++
                    },
                    enabled = passwordInput.isNotBlank()
                ) { Text(sy.medpro.watani.data.tr("فتح الكتاب")) }
            },
            dismissButton = {
                TextButton(onClick = { onBack() }) { Text(sy.medpro.watani.data.tr("رجوع")) }
            }
        )
    }
}

/**
 * The thumbnail grid (1.2.75, P0-2): the whole book as a
 * three-column grid of lazy thumbs — tap one to jump there.
 * Thumbs render on demand as the grid scrolls (PdfThumbImage),
 * so opening the grid on a 500-page book costs nothing up front.
 */
@Composable
internal fun PdfReaderScope.PdfThumbnailGridDialog() {
    if (showThumbGrid) {
        AlertDialog(
            onDismissRequest = { showThumbGrid = false },
            title = { Text(sy.medpro.watani.data.tr("صفحات الكتاب")) },
            text = {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(THUMBNAIL_GRID_COLUMNS),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 440.dp)
                ) {
                    items(totalPages) { page ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                scrollToPage(page, animate = true)
                                showThumbGrid = false
                            }
                        ) {
                            PdfThumbImage(
                                page,
                                Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                            )
                            Text(sy.medpro.watani.data.tr("${page + 1}"),
                                fontSize = 11.sp,
                                color = if (page == currentPage) brandInk() else androidx.compose.ui.graphics.Color.Gray
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThumbGrid = false }) { Text(sy.medpro.watani.data.tr("إغلاق")) }
            }
        )
    }
}

/**
 * The named-bookmark editor (1.2.75, P2-5): title + folder +
 * colour for the current page. An empty title falls back to the
 * page number; an empty folder falls back to «عام».
 */
@Composable
internal fun PdfReaderScope.PdfNamedBookmarkDialog() {
    if (showNamedBookmarkDialog) {
        var titleDraft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        var folderDraft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        var colorDraft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(HighlightColor.YELLOW) }
        AlertDialog(
            onDismissRequest = { showNamedBookmarkDialog = false },
            title = { Text(sy.medpro.watani.data.tr("إشارة مسماة — صفحة ${currentPage + 1}")) },
            text = {
                Column(
                    Modifier.imePadding().heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        singleLine = true,
                        placeholder = { Text(sy.medpro.watani.data.tr("عنوان الإشارة…")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = folderDraft,
                        onValueChange = { folderDraft = it },
                        singleLine = true,
                        placeholder = { Text(sy.medpro.watani.data.tr("المجلد (اختياري — افتراضياً «عام»)")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    PdfNamedBookmarkColorRow(colorDraft) { colorDraft = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    namedBookmarks = namedBookmarks + NamedBookmarkDto(
                        page = currentPage,
                        title = titleDraft.trim().ifEmpty { "صفحة ${currentPage + 1}" },
                        color = colorDraft,
                        folder = folderDraft.trim().ifEmpty { null }
                    )
                    saveNamedBookmarks()
                    showNamedBookmarkDialog = false
                }) { Text(sy.medpro.watani.data.tr("حفظ الإشارة")) }
            },
            dismissButton = {
                TextButton(onClick = { showNamedBookmarkDialog = false }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}

/** The named-bookmark dialog's colour picker row. */
@Composable
internal fun PdfNamedBookmarkColorRow(
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((key, label) in HighlightColor.ALL) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(24.dp)
                        .background(
                            highlightColorFor(key, androidx.compose.ui.graphics.Color.Yellow),
                            androidx.compose.foundation.shape.CircleShape
                        )
                        .then(
                            if (selected == key) Modifier.border(
                                2.dp, androidx.compose.ui.graphics.Color.Black,
                                androidx.compose.foundation.shape.CircleShape
                            ) else Modifier
                        )
                        .clickable { onSelect(key) }
                )
                Text(sy.medpro.watani.data.tr(label), fontSize = 9.sp)
            }
        }
    }
}


/** The flashcard dialog's body: the front field, the highlighted
 * text, and the source line. */
@Composable
@Suppress("LongParameterList", "MagicNumber")
internal fun PdfReaderScope.PdfFlashcardDialogText(
    th: TextHighlightDto,
    back: String,
    onBackChange: (String) -> Unit,
    subject: String,
    subjects: List<String>,
    onSubjectChange: (String) -> Unit,
    onSwap: () -> Unit
) {
    Column(
                    Modifier.imePadding().heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
        Text(sy.medpro.watani.data.tr("الوجه — سؤال أو مصطلح:"), fontSize = 12.sp, color = brandInk())
        TextField(
            value = flashcardFront,
            onValueChange = { flashcardFront = it },
            placeholder = { Text(sy.medpro.watani.data.tr("اكتب سؤالاً أو مصطلحاً…")) },
            modifier = Modifier.fillMaxWidth()
        )
        TextButton(onClick = onSwap, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(sy.medpro.watani.data.tr("⇄ تبديل الوجه والظهر"))
        }
        Text(sy.medpro.watani.data.tr("الظهر — قابل للتعديل قبل الحفظ:"), fontSize = 12.sp, color = brandInk())
        TextField(
            value = back,
            onValueChange = onBackChange,
            placeholder = { Text(sy.medpro.watani.data.tr("الجواب بصياغة نظيفة…")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
        )
        Text(sy.medpro.watani.data.tr("المادة:"), fontSize = 12.sp, color = brandInk())
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (option in subjects) {
                val active = option == subject
                Text(
                    option,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(
                            if (active) sy.medpro.watani.ui.theme.MaroonPrimary
                            else sy.medpro.watani.ui.theme.GoldAccent.copy(alpha = 0.25f)
                        )
                        .clickable { onSubjectChange(option) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    fontSize = 13.sp,
                    color = if (active) Color.White else brandInk()
                )
            }
        }
        Text(sy.medpro.watani.data.tr("$title — صفحة ${th.page + 1} • تظهر في «بطاقاتي» وتُراجع بنفس جدولة FSRS"),
            fontSize = 11.sp, color = brandInk()
        )
    }
}

/** The selection menu's action buttons: copy, share, add a note,
 * and save as a flashcard. */
@Composable
internal fun PdfReaderScope.PdfSelectionMenuActions(th: TextHighlightDto) {
    Column {
        TextButton(onClick = {
            val clipboard = context.getSystemService(
                android.content.Context.CLIPBOARD_SERVICE
            ) as android.content.ClipboardManager
            clipboard.setPrimaryClip(
                android.content.ClipData.newPlainText("نص مظلل", th.text)
            )
            android.widget.Toast.makeText(
                context, "تم نسخ النص", android.widget.Toast.LENGTH_SHORT
            ).show()
            showSelectionMenu = false
            pendingSelectionHighlight = null
        }) { Text(sy.medpro.watani.data.tr("نسخ")) }
        TextButton(onClick = {
            shareText(context, th.text, "مشاركة النص")
            showSelectionMenu = false
            pendingSelectionHighlight = null
        }) { Text(sy.medpro.watani.data.tr("مشاركة")) }
        TextButton(onClick = {
            editingNoteHighlight = th
            highlightNoteDraft = th.note.orEmpty()
            showSelectionMenu = false
            pendingSelectionHighlight = null
        }) { Text(sy.medpro.watani.data.tr("أضف ملاحظة")) }
        TextButton(onClick = {
            pendingFlashcardHighlight = th
            flashcardFront = th.text
                .lineSequence().firstOrNull()?.take(SELECTION_PREVIEW_CHARS).orEmpty()
            showSelectionMenu = false
            pendingSelectionHighlight = null
            showFlashcardDialog = true
        }) { Text(sy.medpro.watani.data.tr("بطاقة FSRS")) }
    }
}


/** One text-highlight row: colour dot, page + colour, delete,
 * snippet, note, and the save-as-flashcard button. */
@Composable
internal fun PdfReaderScope.PdfTextHighlightRow(th: TextHighlightDto) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable {
                scrollToPage(th.page, animate = true)
                showTextHighlights = false
            }
            .padding(vertical = 6.dp)
    ) {
        PdfTextHighlightRowHeader(th)
        Text(
            th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
            fontSize = 13.sp,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        if (!th.note.isNullOrBlank()) {
            Text(sy.medpro.watani.data.tr("ملاحظة: ${th.note}"),
                fontSize = 12.sp,
                color = brandInk()
            )
        }
        TextButton(
            onClick = {
                pendingFlashcardHighlight = th
                flashcardFront = th.text
                    .lineSequence()
                    .firstOrNull()
                    ?.take(SELECTION_PREVIEW_CHARS)
                    .orEmpty()
                showTextHighlights = false
                showFlashcardDialog = true
            }
        ) {
            Text(sy.medpro.watani.data.tr("بطاقة FSRS"), fontSize = 12.sp)
        }
    }
}

/** A text-highlight row's header: the colour dot, the page +
 * colour label, and the delete button. */
@Composable
internal fun PdfReaderScope.PdfTextHighlightRowHeader(th: TextHighlightDto) {
Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    // Colour dot (P0-4).
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(12.dp)
            .background(
                highlightColorFor(th.color, androidx.compose.ui.graphics.Color.Yellow),
                androidx.compose.foundation.shape.CircleShape
            )
    )
    Text(sy.medpro.watani.data.tr("الصفحة ${th.page + 1} • ${HighlightColor.label(th.color)}"),
        fontSize = 11.sp, color = brandInk(),
        modifier = Modifier.weight(1f)
    )
    IconButton(onClick = {
        textHighlights = textHighlights - th
        saveTextHighlights()
    }) {
        Icon(
            Icons.Default.Delete, null,
            tint = MaterialTheme.colorScheme.error
        )
    }
}
}
