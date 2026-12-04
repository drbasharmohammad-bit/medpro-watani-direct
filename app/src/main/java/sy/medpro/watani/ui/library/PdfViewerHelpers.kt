package sy.medpro.watani.ui.library

import androidx.compose.material.icons.filled.List

// D16-G: reader persistence helpers moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); state stays owned by the parent
// composable and is reached through PdfOuterScope.

internal fun PdfOuterScope.saveTextHighlights() {
    val adapter = textHighlightAdapter ?: return
    runCatching {
        prefs.edit().putString(
            // Length-aware key (1.2.50, ReaderMarkingKeys): a
            // re-downloaded booklet no longer inherits the old
            // file's highlights on shifted text.
            ReaderMarkingKeys.textHighlightsKey(
                pdfFile.nameWithoutExtension, pdfFile.length()
            ),
            adapter.toJson(textHighlights)
        ).apply()
    }
}

internal fun PdfOuterScope.loadRecents() {
    recents = runCatching {
        val json = prefs.getString("reader_recents", null) ?: return@runCatching emptyList()
        recentAdapter?.fromJson(json) ?: emptyList()
    }.getOrDefault(emptyList())
}

internal fun PdfOuterScope.saveRecents(list: List<ReaderRecentDto>) {
    recents = list
    val adapter = recentAdapter ?: return
    runCatching {
        prefs.edit().putString("reader_recents", adapter.toJson(list)).apply()
    }
}

/** Records this book as the most recent (on successful open). */
internal fun PdfOuterScope.recordRecent(page: Int, total: Int) {
    if (total <= 0) return
    val entry = ReaderRecentDto(
        path = pdfFile.absolutePath,
        title = title,
        page = page,
        totalPages = total,
        timestamp = System.currentTimeMillis()
    )
    saveRecents((listOf(entry) + recents.filter { it.path != entry.path }).take(RECENTS_CAP))
}

/** Refreshes this book's saved page (on every page turn, next to
 * the existing last_page_ write) and keeps it most-recent. */
internal fun PdfOuterScope.updateRecentPage(page: Int) {
    val idx = recents.indexOfFirst { it.path == pdfFile.absolutePath }
    if (idx < 0) return
    val updated = recents[idx].copy(page = page, timestamp = System.currentTimeMillis())
    saveRecents(listOf(updated) + recents.filterIndexed { i, _ -> i != idx })
}

internal fun PdfOuterScope.saveBookmarks() {
    val adapter = bookmarkAdapter ?: return
    val key = "bookmarks_${pdfFile.nameWithoutExtension}"
    runCatching {
        prefs.edit().putString(key, adapter.toJson(bookmarks.toList())).apply()
    }
}

internal fun PdfOuterScope.loadBookmarks() {
    val key = "bookmarks_${pdfFile.nameWithoutExtension}"
    val json = prefs.getString(key, null) ?: return
    bookmarks = runCatching {
        bookmarkAdapter?.fromJson(json) ?: emptyList()
    }.getOrDefault(emptyList()).toSet()
}

internal fun PdfOuterScope.toggleBookmark(page: Int) {
    bookmarks = if (page in bookmarks) bookmarks - page else bookmarks + page
    saveBookmarks()
}

