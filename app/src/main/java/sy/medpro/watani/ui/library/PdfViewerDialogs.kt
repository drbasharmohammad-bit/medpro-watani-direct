package sy.medpro.watani.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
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
}

@Composable
internal fun PdfReaderScope.PdfOutlineDialog() {
    // Book outline dialog (1.2.37): the PDF's own table of
    // contents, indented by level; a tap jumps and closes.
    if (showOutline) {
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
                                    coroutineScope.launch {
                                        listState.scrollToItem(
                                            item.page.coerceIn(0, totalPages - 1)
                                        )
                                    }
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
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        coroutineScope.launch {
                                            listState.scrollToItem(
                                                th.page.coerceIn(0, totalPages - 1)
                                            )
                                        }
                                        showTextHighlights = false
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("الصفحة ${th.page + 1}", fontSize = 11.sp, color = brandInk())
                                    Text(
                                        th.text.take(HIGHLIGHT_SNIPPET_MAX_CHARS),
                                        fontSize = 13.sp,
                                        maxLines = 2
                                    )
                                }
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
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTextHighlights = false }) { Text("إغلاق") }
            }
        )
    }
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
                                            coroutineScope.launch {
                                                listState.scrollToItem(
                                                    recent.page.coerceIn(0, totalPages - 1)
                                                )
                                            }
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
                        coroutineScope.launch {
                            listState.scrollToItem((n - 1).coerceIn(0, totalPages - 1))
                        }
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

