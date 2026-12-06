package sy.medpro.watani.ui.library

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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import java.io.File

// D16-G: reader dialogs moved verbatim from PdfViewerScreen
// (Wave 5 / D-16); see PdfViewerBundles.kt.

@Composable
internal fun PdfReaderScope.PdfViewerDialogs() {
    PdfOutlineDialog()
    PdfTextHighlightsDialog()
    PdfRecentsDialog()
    PdfGoToPageDialog()
    // (1.2.75) Selection menu (P0-3), flashcard (P0-1), note editor
    // (P0-4), password (P1-7), thumbnail grid (P0-2), named
    // bookmark (P2-5).
    PdfSelectionMenuDialog()
    PdfFlashcardDialog()
    PdfNoteEditorDialog()
    PdfPasswordDialog()
    PdfThumbnailGridDialog()
    PdfNamedBookmarkDialog()
}

@Composable
internal fun PdfReaderScope.PdfOutlineDialog() {
    // Book outline dialog (1.2.37): the PDF's own table of
    // contents, indented by level; a tap jumps and closes.
    // (1.2.75, tablet 12) On a wide window the outline is the
    // permanent side panel (PdfOutlineSidePanel) — this dialog
    // never opens there, so the student never gets both.
    if (showOutline && !isExpanded) {
        val outline = textIndex?.outline.orEmpty()
        AlertDialog(
            onDismissRequest = { showOutline = false },
            title = { Text("فهرس الكتاب") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(outline) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scrollToPage(item.page, animate = true)
                                    showOutline = false
                                }
                                .padding(
                                    start = (item.level * 16).dp,
                                    top = 8.dp, bottom = 8.dp, end = 4.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.title, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("${item.page + 1}", fontSize = 12.sp, color = brandInk())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutline = false }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfTextHighlightsDialog() {
    // Text-highlights list (1.2.37): page + snippet per saved
    // highlight, with individual delete (same dialog pattern
    // as the bookmarks panel).
    // (1.2.75, P0-4) Each row now shows its colour dot and its
    // note when it has one; (P0-1) each row can become a flashcard;
    // (P1-2) the whole list exports as text or JSON.
    if (showTextHighlights) {
        AlertDialog(
            onDismissRequest = { showTextHighlights = false },
            title = { Text("المظللات النصية") },
            text = {
                if (textHighlights.isEmpty()) {
                    Text("لا توجد مظللات نصية بعد", fontSize = 13.sp)
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(textHighlights) { th ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scrollToPage(th.page, animate = true)
                                        showTextHighlights = false
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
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
                                    Text(
                                        "الصفحة ${th.page + 1} • ${HighlightColor.label(th.color)}",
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
                                Text(
                                    th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                                    fontSize = 13.sp,
                                    maxLines = 2
                                )
                                if (!th.note.isNullOrBlank()) {
                                    Text(
                                        "ملاحظة: ${th.note}",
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
                                            ?.take(80)
                                            .orEmpty()
                                        showTextHighlights = false
                                        showFlashcardDialog = true
                                    }
                                ) {
                                    Text("احفظها كبطاقة", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        shareText(
                            context,
                            ReaderHighlightExport.formatText(title, textHighlights),
                            "مشاركة المظللات"
                        )
                    }) { Text("تصدير نص") }
                    TextButton(onClick = {
                        val json = ReaderHighlightExport.formatJson(
                            textHighlightAdapter, textHighlights
                        )
                        shareText(
                            context,
                            json ?: ReaderHighlightExport.formatText(title, textHighlights),
                            "مشاركة المظللات"
                        )
                    }) { Text("تصدير JSON") }
                    TextButton(onClick = { showTextHighlights = false }) { Text("إغلاق") }
                }
            }
        )
    }
}

/** Shares plain text through the system chooser (P1-2 export,
 * P0-3 selection share). */
private fun shareText(context: android.content.Context, text: String, chooserTitle: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    context.startActivity(
        android.content.Intent.createChooser(intent, chooserTitle).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}

@Composable
internal fun PdfReaderScope.PdfRecentsDialog() {
    // Recent books dialog (1.2.37): title + saved page per
    // entry. Tapping the CURRENT book jumps to its saved
    // page; tapping another book delegates to onOpenRecent
    // when the caller wired it, and does nothing otherwise.
    if (showRecents) {
        AlertDialog(
            onDismissRequest = { showRecents = false },
            title = { Text("آخر الكتيّبات المفتوحة") },
            text = {
                if (recents.isEmpty()) {
                    Text("لا توجد كتيّبات مفتوحة بعد", fontSize = 13.sp)
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(recents) { recent ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showRecents = false
                                        if (recent.path == pdfFile.absolutePath) {
                                            scrollToPage(recent.page, animate = true)
                                        } else {
                                            onOpenRecent?.invoke(File(recent.path), recent.title)
                                        }
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(recent.title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "صفحة ${recent.page + 1} من ${recent.totalPages}",
                                    fontSize = 11.sp, color = brandInk()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecents = false }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfGoToPageDialog() {
    // Go-to-page dialog: outside showBars so the auto-hide timer
    // cannot dismiss it while the user types.
    if (showGoToPage) {
        AlertDialog(
            onDismissRequest = { showGoToPage = false },
            title = { Text("اذهب إلى صفحة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = goToPageText,
                        onValueChange = { goToPageText = it.filter { ch -> ch.isDigit() } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        placeholder = { Text("رقم الصفحة (1-$totalPages)") }
                    )
                    // The full remaining-pages line moved
                    // here from the bottom bar (1.2.38 diet):
                    // the slim bar shows page + percent only.
                    val remainingPages = totalPages - currentPage - 1
                    val remainingText = when {
                        remainingPages <= 0 -> "لا صفحات متبقية"
                        remainingPages == 1 -> "تبقّت صفحة واحدة"
                        remainingPages == 2 -> "تبقّت صفحتان"
                        remainingPages in REMAINING_PAGES_PLURAL_MIN..REMAINING_PAGES_PLURAL_MAX -> "تبقّى $remainingPages صفحات"
                        else -> "تبقّى $remainingPages صفحة"
                    }
                    Text(
                        "أنت في الصفحة ${currentPage + 1} — $remainingText",
                        fontSize = 11.5.sp, color = brandInk()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    goToPageText.toIntOrNull()?.let { n ->
                        scrollToPage(n - 1, animate = true)
                    }
                    showGoToPage = false
                }) { Text("اذهب") }
            },
            dismissButton = {
                TextButton(onClick = { showGoToPage = false }) { Text("إلغاء") }
            }
        )
    }
}


// ── 1.2.75 dialogs ──

/**
 * The selection action menu (1.2.75, P0-3): what the student can
 * do with the text they just highlighted. The actions are copy,
 * share and add-note (plus save-as-flashcard, P0-1).
 *
 * OWNER ORDER (18:46 EST, confirmed): there is NO «ابحث في البنك»
 * action here — the reader is just a reader, and the bank-linking
 * exclusion covers this menu too. Do not re-add it.
 */
@Composable
internal fun PdfReaderScope.PdfSelectionMenuDialog() {
    val th = pendingSelectionHighlight
    if (showSelectionMenu && th != null) {
        AlertDialog(
            onDismissRequest = {
                showSelectionMenu = false
                pendingSelectionHighlight = null
            },
            title = { Text("النص المحدد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                        fontSize = 13.sp, maxLines = 3
                    )
                    Text(
                        "صفحة ${th.page + 1} • ${HighlightColor.label(th.color)}",
                        fontSize = 11.sp, color = brandInk()
                    )
                }
            },
            confirmButton = {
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
                    }) { Text("نسخ") }
                    TextButton(onClick = {
                        shareText(context, th.text, "مشاركة النص")
                        showSelectionMenu = false
                        pendingSelectionHighlight = null
                    }) { Text("مشاركة") }
                    TextButton(onClick = {
                        editingNoteHighlight = th
                        highlightNoteDraft = th.note.orEmpty()
                        showSelectionMenu = false
                        pendingSelectionHighlight = null
                    }) { Text("أضف ملاحظة") }
                    TextButton(onClick = {
                        pendingFlashcardHighlight = th
                        flashcardFront = th.text
                            .lineSequence().firstOrNull()?.take(80).orEmpty()
                        showSelectionMenu = false
                        pendingSelectionHighlight = null
                        showFlashcardDialog = true
                    }) { Text("احفظها كبطاقة") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSelectionMenu = false
                    pendingSelectionHighlight = null
                }) { Text("إغلاق") }
            }
        )
    }
}

/**
 * The «ظلِّل ← احفظ» dialog (1.2.75, P0-1): the highlight becomes
 * a review card. The front is the student's own question/term
 * (prefilled with the highlight's first line, editable); the back
 * is the highlighted text with its book + page. Saving stores the
 * card through UserCards.addFromBook — it enters FSRS on its
 * first grade in the study session, exactly like a hand-written
 * card — and the cards screen's «بطاقاتي من الكتب» section lists
 * it with its book and page.
 */
@Composable
internal fun PdfReaderScope.PdfFlashcardDialog() {
    val th = pendingFlashcardHighlight
    if (showFlashcardDialog && th != null) {
        AlertDialog(
            onDismissRequest = {
                showFlashcardDialog = false
                pendingFlashcardHighlight = null
            },
            title = { Text("احفظها كبطاقة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "السؤال / المصطلح (الوجه الأمامي):",
                        fontSize = 12.sp, color = brandInk()
                    )
                    TextField(
                        value = flashcardFront,
                        onValueChange = { flashcardFront = it },
                        singleLine = true,
                        placeholder = { Text("اكتب سؤالاً أو مصطلحاً…") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "النص المظلل (الوجه الخلفي):",
                        fontSize = 12.sp, color = brandInk()
                    )
                    Text(
                        th.text, fontSize = 13.sp, maxLines = 4
                    )
                    Text(
                        "$title — صفحة ${th.page + 1}",
                        fontSize = 11.sp, color = brandInk()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val front = flashcardFront.trim()
                        if (front.isNotEmpty()) {
                            sy.medpro.watani.ui.anki.UserCards.addFromBook(
                                context,
                                front,
                                "${th.text}\n\n$title — صفحة ${th.page + 1}",
                                title,
                                th.page
                            )
                            android.widget.Toast.makeText(
                                context, "تم حفظ البطاقة — راجعها من «بطاقاتي»",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        showFlashcardDialog = false
                        pendingFlashcardHighlight = null
                    },
                    enabled = flashcardFront.trim().isNotEmpty()
                ) { Text("حفظ البطاقة") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFlashcardDialog = false
                    pendingFlashcardHighlight = null
                }) { Text("إلغاء") }
            }
        )
    }
}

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
            title = { Text("ملاحظة على التظليل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                        fontSize = 13.sp, maxLines = 2
                    )
                    TextField(
                        value = highlightNoteDraft,
                        onValueChange = { highlightNoteDraft = it },
                        placeholder = { Text("اكتب ملاحظتك…") },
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
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteHighlight = null }) { Text("إلغاء") }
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
            title = { Text("هذا الكتاب مقفل بكلمة مرور") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (passwordError) {
                        Text(
                            "كلمة المرور غير صحيحة — جرّب مرة أخرى",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    TextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        singleLine = true,
                        placeholder = { Text("كلمة المرور") },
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
                ) { Text("فتح الكتاب") }
            },
            dismissButton = {
                TextButton(onClick = { onBack() }) { Text("رجوع") }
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
            title = { Text("صفحات الكتاب") },
            text = {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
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
                            Text(
                                "${page + 1}",
                                fontSize = 11.sp,
                                color = if (page == currentPage) brandInk() else androidx.compose.ui.graphics.Color.Gray
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThumbGrid = false }) { Text("إغلاق") }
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
            title = { Text("إشارة مسماة — صفحة ${currentPage + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        singleLine = true,
                        placeholder = { Text("عنوان الإشارة…") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = folderDraft,
                        onValueChange = { folderDraft = it },
                        singleLine = true,
                        placeholder = { Text("المجلد (اختياري — افتراضياً «عام»)") },
                        modifier = Modifier.fillMaxWidth()
                    )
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
                                            if (colorDraft == key) Modifier.border(
                                                2.dp, androidx.compose.ui.graphics.Color.Black,
                                                androidx.compose.foundation.shape.CircleShape
                                            ) else Modifier
                                        )
                                        .clickable { colorDraft = key }
                                )
                                Text(label, fontSize = 9.sp)
                            }
                        }
                    }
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
                }) { Text("حفظ الإشارة") }
            },
            dismissButton = {
                TextButton(onClick = { showNamedBookmarkDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
