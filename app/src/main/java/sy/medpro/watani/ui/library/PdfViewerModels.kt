package sy.medpro.watani.ui.library

import com.squareup.moshi.JsonClass
import sy.medpro.watani.data.WordBox
import java.io.File

/**
 * LEGACY (build 1.2.38): one freehand highlight stroke, stored
 * normalized (0..1 across the page). The freehand marking mode was
 * DELETED by the doctor's order in 1.2.38 — the class, its Moshi
 * adapter and its prefs payload stay so old data parses-and-is-
 * ignored safely (never rendered, never mutated, never crashes),
 * and so the release dex check for the reader DTO names keeps
 * passing. The reader's only marking system is now the yellow TEXT
 * highlight ([TextHighlightDto]).
 */
@JsonClass(generateAdapter = true)
data class HighlightStrokeDto(
    val page: Int,
    val points: List<Float>,
    val color: Int,
    val width: Float
)

/**
 * LEGACY (build 1.2.38): a shape/text annotation (TEXT / RECT /
 * ELLIPSE / ARROW), normalized (0..1 across the page). Deleted as a
 * feature together with the freehand mode — see [HighlightStrokeDto]:
 * the class and adapter stay for parse-and-ignore of old payloads.
 */
@JsonClass(generateAdapter = true)
data class PdfAnnotationDto(
    val page: Int,
    val type: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val text: String,
    val color: Int
)

/**
 * A TEXT highlight (build 1.2.37): whole extracted words the student
 * dragged over, stored as their WordBox rects (page fractions, y from
 * the top — the same normalized space as strokes) plus the covered
 * text for the highlights list. Persisted per book in prefs under
 * "texthighlights_<nameWithoutExtension>", separate from the freehand
 * strokes because the two markings are created and deleted apart.
 *
 * (1.2.75) [color] is one of [HighlightColor] keys ("yellow" is the
 * historic single colour; null in stored JSON means the same — old
 * highlights load with the default and are normalized + re-saved on
 * first open, the PdfViewerEffects.kt:111-138 migration pattern).
 * [note] is the student's own free-text note on the highlight.
 */
@JsonClass(generateAdapter = true)
data class TextHighlightDto(
    val page: Int,
    val rects: List<WordBox>,
    val text: String,
    val color: String? = null,
    val note: String? = null
)

/**
 * Highlight colours (1.2.75, P0-4): four semantic colours. The key is
 * what is stored; the label is what the student reads; the draw
 * colour lives in PdfTextLayer.kt (highlightColorFor) so the model
 * file stays free of Compose types.
 */
object HighlightColor {
    const val YELLOW = "yellow"
    const val GREEN = "green"
    const val BLUE = "blue"
    const val PINK = "pink"

    /** The colour of a highlight whose stored key is null/unknown. */
    const val DEFAULT = YELLOW

    /** (key, Arabic label) in picker order. */
    val ALL: List<Pair<String, String>> = listOf(
        YELLOW to "مهم",
        GREEN to "احفظه",
        BLUE to "سؤال امتحان",
        PINK to "ملاحظة"
    )

    fun label(key: String?): String =
        ALL.firstOrNull { it.first == (key ?: DEFAULT) }?.second ?: "مهم"

    fun keyOrDefault(key: String?): String =
        if (ALL.any { it.first == key }) key!! else DEFAULT
}

/**
 * A NAMED bookmark (1.2.75, P2-5): a page the student named, filed
 * under a folder and tinted with a highlight colour. Stored per book
 * (same length-aware key family as the text highlights) as a JSON
 * array under "namedbookmarks_<name>_<length>". The old quick
 * bookmarks (plain page numbers in PdfViewerHelpers.kt) are untouched
 * — named bookmarks are an additional, organized layer, so old data
 * keeps working exactly as before.
 */
@JsonClass(generateAdapter = true)
data class NamedBookmarkDto(
    val page: Int,
    val title: String,
    val color: String? = null,
    val folder: String? = null
) {
    /** Display folder: the student's folder, or the shared default. */
    val folderOrDefault: String get() = folder?.trim()?.takeIf { it.isNotEmpty() } ?: "عام"
}

/**
 * One entry of the reader's recent-books list (build 1.2.37):
 * most-recent-first, capped at 12, one entry per absolute path.
 * Persisted reader-wide in prefs under "reader_recents".
 */
@JsonClass(generateAdapter = true)
data class ReaderRecentDto(
    val path: String,
    val title: String,
    val page: Int,
    val totalPages: Int,
    val timestamp: Long
)

/**
 * D-LPL-2 (Wave 5 / D-16, D16-G): the reader's seven parameters
 * grouped into one argument object — PdfViewerScreen now takes
 * this single parameter; every call site builds it with the
 * exact values it used to pass positionally/by name.
 */
data class PdfViewerArgs(
    val pdfFile: File,
    val title: String,
    val onBack: () -> Unit,
    val onDeleteCorrupt: (() -> Unit)? = null,
    val onFullscreenChange: ((Boolean) -> Unit)? = null,
    val onProgress: ((page: Int, totalPages: Int) -> Unit)? = null,
    val onOpenRecent: ((java.io.File, String) -> Unit)? = null
)
