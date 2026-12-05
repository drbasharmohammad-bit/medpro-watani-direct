package sy.medpro.watani.ui.library

import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfDocument
import sy.medpro.watani.data.PdfPagePoints

// D16-G fix 3: OpenedBook lives in its own file — see
// PdfEngineTouch.kt for why no file loaded at composable
// entry may carry this type.

/**
 * One successfully opened book (build 1.2.52): the descriptor
 * the PDFium document reads through (kept open for the
 * document's whole lifetime, closed after it on dispose), the
 * document itself, its page count and its page sizes in
 * points. Produced by the open effect's armored PDFium open —
 * see the call site for why the armor catches Throwable.
 * (D16-G fix 3: this declaration is a top-level class in its
 * own file, so it is loaded only when the engine-touch file
 * constructs it on a successful open — at the parent d4b2544
 * it was a private declaration of the reader's own file next
 * to that same open code, never touched at composable entry.)
 */
internal data class OpenedBook(
    val fd: ParcelFileDescriptor,
    val document: PdfDocument,
    val pageCount: Int,
    val sizes: List<PdfPagePoints>
)
