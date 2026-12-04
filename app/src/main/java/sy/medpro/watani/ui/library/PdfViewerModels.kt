package sy.medpro.watani.ui.library

import android.os.ParcelFileDescriptor
import com.squareup.moshi.JsonClass
import io.legere.pdfiumandroid.PdfDocument
import sy.medpro.watani.data.PdfPagePoints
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
 */
@JsonClass(generateAdapter = true)
data class TextHighlightDto(
    val page: Int,
    val rects: List<WordBox>,
    val text: String
)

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
 * One successfully opened book (build 1.2.52): the descriptor
 * the PDFium document reads through (kept open for the
 * document's whole lifetime, closed after it on dispose), the
 * document itself, its page count and its page sizes in
 * points. Produced by the open effect's armored PDFium open —
 * see the call site for why the armor catches Throwable.
 */
internal data class OpenedBook(
    val fd: ParcelFileDescriptor,
    val document: PdfDocument,
    val pageCount: Int,
    val sizes: List<PdfPagePoints>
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
