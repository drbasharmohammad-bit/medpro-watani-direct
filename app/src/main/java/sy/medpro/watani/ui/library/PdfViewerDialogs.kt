package sy.medpro.watani.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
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

/** The selected-text preview kept for a flashcard / highlight
 * (the first 80 chars - enough to recognise the passage). */
internal const val SELECTION_PREVIEW_CHARS: Int = 80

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
            title = { Text(sy.medpro.watani.data.tr("فهرس الكتاب")) },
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
                            Text(sy.medpro.watani.data.tr(item.title), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(sy.medpro.watani.data.tr("${item.page + 1}"), fontSize = 12.sp, color = brandInk())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutline = false }) { Text(sy.medpro.watani.data.tr("إغلاق")) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            title = { Text(sy.medpro.watani.data.tr("المظللات النصية")) },
            text = {
                if (textHighlights.isEmpty()) {
                    Text(sy.medpro.watani.data.tr("لا توجد مظللات نصية بعد"), fontSize = 13.sp)
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(textHighlights) { th ->
                            PdfTextHighlightRow(th)
                        }
                    }
                }
            },
            confirmButton = {
                // 1.2.87: FlowRow — أزرار التصدير/الإغلاق تلتف داخل الحوار الضيق.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = {
                        shareText(
                            context,
                            ReaderHighlightExport.formatText(title, textHighlights),
                            "مشاركة المظللات"
                        )
                    }) { Text(sy.medpro.watani.data.tr("تصدير نص"), maxLines = 1) }
                    TextButton(onClick = {
                        val json = ReaderHighlightExport.formatJson(
                            textHighlightAdapter, textHighlights
                        )
                        shareText(
                            context,
                            json ?: ReaderHighlightExport.formatText(title, textHighlights),
                            "مشاركة المظللات"
                        )
                    }) { Text(sy.medpro.watani.data.tr("تصدير JSON"), maxLines = 1) }
                    TextButton(onClick = { showTextHighlights = false }) { Text(sy.medpro.watani.data.tr("إغلاق"), maxLines = 1) }
                }
            }
        )
    }
}

/** Shares plain text through the system chooser (P1-2 export,
 * P0-3 selection share). */
internal fun shareText(context: android.content.Context, text: String, chooserTitle: String) {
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
            title = { Text(sy.medpro.watani.data.tr("آخر الكتيّبات المفتوحة")) },
            text = {
                if (recents.isEmpty()) {
                    Text(sy.medpro.watani.data.tr("لا توجد كتيّبات مفتوحة بعد"), fontSize = 13.sp)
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
                                Text(sy.medpro.watani.data.tr(recent.title), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(sy.medpro.watani.data.tr("صفحة ${recent.page + 1} من ${recent.totalPages}"),
                                    fontSize = 11.sp, color = brandInk()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecents = false }) { Text(sy.medpro.watani.data.tr("إغلاق")) }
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
            title = { Text(sy.medpro.watani.data.tr("اذهب إلى صفحة")) },
            text = {
                Column(
                    Modifier.imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = goToPageText,
                        onValueChange = { goToPageText = it.filter { ch -> ch.isDigit() } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        placeholder = { Text(sy.medpro.watani.data.tr("رقم الصفحة (1-$totalPages)")) }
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
                    Text(sy.medpro.watani.data.tr("أنت في الصفحة ${currentPage + 1} — $remainingText"),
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
                }) { Text(sy.medpro.watani.data.tr("اذهب")) }
            },
            dismissButton = {
                TextButton(onClick = { showGoToPage = false }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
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
            title = { Text(sy.medpro.watani.data.tr("النص المحدد")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                        fontSize = 13.sp, maxLines = 3
                    )
                    Text(sy.medpro.watani.data.tr("صفحة ${th.page + 1} • ${HighlightColor.label(th.color)}"),
                        fontSize = 11.sp, color = brandInk()
                    )
                }
            },
            confirmButton = {
                PdfSelectionMenuActions(th)
            },
            dismissButton = {
                TextButton(onClick = {
                    showSelectionMenu = false
                    pendingSelectionHighlight = null
                }) { Text(sy.medpro.watani.data.tr("إغلاق")) }
            }
        )
    }
}

/**
 * بطاقة FSRS من التحديد (1.2.89): الوجه والظهر قابلان للتعديل
 * قبل الحفظ، زر تبديل بينهما، واختيار مادة — تنزل البطاقة
 * بمادتها في «بطاقاتي» وبنفس نظام البطاقات وجدولة FSRS.
 */
@Composable
@Suppress("LongMethod")
internal fun PdfReaderScope.PdfFlashcardDialog() {
    val th = pendingFlashcardHighlight
    if (showFlashcardDialog && th != null) {
        var back by androidx.compose.runtime.remember(th) {
            androidx.compose.runtime.mutableStateOf(th.text)
        }
        val subjects = androidx.compose.runtime.remember(th) {
            (sy.medpro.watani.ui.anki.UserCards.list(context)
                .mapNotNull { it.subject?.takeIf { s -> s.isNotBlank() } }
                .distinct() + sy.medpro.watani.ui.anki.USER_CARD_GENERAL_SUBJECT)
        }
        var subject by androidx.compose.runtime.remember(th) {
            androidx.compose.runtime.mutableStateOf(subjects.last())
        }
        AlertDialog(
            onDismissRequest = {
                showFlashcardDialog = false
                pendingFlashcardHighlight = null
            },
            title = { Text(sy.medpro.watani.data.tr("بطاقة FSRS")) },
            text = {
                PdfFlashcardDialogText(
                    th = th,
                    back = back,
                    onBackChange = { back = it },
                    subject = subject,
                    subjects = subjects,
                    onSubjectChange = { subject = it },
                    onSwap = {
                        val front = flashcardFront
                        flashcardFront = back
                        back = front
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (flashcardFront.isNotBlank() && back.isNotBlank()) {
                            sy.medpro.watani.ui.anki.UserCards.addFromBook(
                                context,
                                flashcardFront.trim(),
                                back.trim() + "\n\n$title — صفحة ${th.page + 1}",
                                title,
                                th.page,
                                subject
                            )
                            android.widget.Toast.makeText(
                                context, "تم حفظ البطاقة — راجعها من «بطاقاتي»",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        showFlashcardDialog = false
                        pendingFlashcardHighlight = null
                    },
                    enabled = flashcardFront.isNotBlank() && back.isNotBlank()
                ) { Text(sy.medpro.watani.data.tr("حفظ البطاقة")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFlashcardDialog = false
                    pendingFlashcardHighlight = null
                }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
            }
        )
    }
}
