@file:Suppress("MagicNumber", "UseCheckOrError") // فحص رأس PDF

package sy.medpro.watani.ui.library

import android.content.Context
import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import sy.medpro.watani.data.BookTextIndex
import sy.medpro.watani.data.PdfPagePoints
import sy.medpro.watani.data.PdfiumTextEngine
import java.io.File

// D16-G fix 3 (CI runs 47444321679 + 47448791730): every
// instruction that touches io.legere.pdfiumandroid.PdfDocument
// lives in this file alone (besides the render path in
// PdfPageRender.kt). The trace of run 47448791730 pins the
// load to PdfViewerScreen line 402, the unconditional call of
// the text-layer effect: loading/verifying the effects file
// class dragged PdfDocument in through the text-layer
// checkcast and the OpenedBook field that file carried, so
// entering the composable loaded PdfDocument (class file
// 65.0) on the Java 17 unit-test runtime before any guarded
// open could run — even for a corrupt book. This file is
// therefore never called directly from any file loaded at
// composable entry: PdfViewerScreen only stores lambdas that
// call it (in PdfOpenScope / PdfTextFxScope), and those
// lambdas run only inside the open / text-layer effects,
// under exactly the parent's (d4b2544) call conditions.
// (Fix 4, run 47452448291: this file also holds the only
// OpenedBook cast — unpackOpenedBook — and the dispose close
// cast — closePdfBook — because the trace proved the load
// came from a captured-lambda field of the document type in
// the composable's preamble, not from this file's bodies.)

/**
 * The armored PDFium open itself (1.2.52), moved verbatim
 * from the open effect in PdfViewerEffects.kt: opens the
 * descriptor, builds the document, reads its page count and
 * per-page sizes in points. Throws on any failure — the
 * caller wraps this in runCatching, which catches Throwable,
 * not just Exception: a native library that cannot load
 * (a missing ABI build, a broken update) surfaces as an
 * UnsatisfiedLinkError, an Error, and the reader must still
 * land on its error state instead of dying mid-composition.
 * The descriptor is closed again on every failure path; on
 * success it stays open for the document's lifetime (PDFium
 * reads through it) and closes after the document on dispose.
 */
internal suspend fun openPdfBook(
    context: Context,
    pdfFile: File,
    password: String? = null
): OpenedBook {
    // (1.2.54): the open is a native FPDF entry too —
    // it takes the global PdfiumGate like every other
    // one, so a previous book's still-draining text
    // walk or close can never overlap it.
    // Missing/corrupt files resolve before the native
    // engine (and its gate) is ever touched: a wedged
    // native call elsewhere must not turn a plainly
    // unreadable book into an eternal spinner.
    if (!pdfFile.isFile) {
        throw java.io.FileNotFoundException(pdfFile.name)
    }
    val header = ByteArray(1024)
    val read = pdfFile.inputStream().use { it.read(header) }
    val head = if (read > 0) String(header, 0, read, Charsets.US_ASCII) else ""
    if (!head.contains("%PDF-")) {
        throw IllegalStateException("not a PDF file")
    }
    return sy.medpro.watani.data.PdfiumGate.run {
        val fd = ParcelFileDescriptor.open(
            pdfFile, ParcelFileDescriptor.MODE_READ_ONLY
        )
        var handedOff = false
        try {
            val core = PdfiumCore(context)
            // (1.2.75, P1-7 password) A locked book makes the
            // binding throw its password exception; the caller
            // reads the failure's class name and prompts the
            // student, then retries here with the typed password.
            // The password itself is never stored anywhere.
            val doc = if (password.isNullOrEmpty()) {
                core.newDocument(fd)
            } else {
                core.newDocument(fd, password)
            }
            val count = doc.getPageCount()
            val sizes = if (count > 0) {
                // Page sizes in points (build
                // 1.2.52): pdfiumandroid is pinned
                // at 2.0.1 — the newest release
                // whose AAR metadata accepts this
                // project's compileSdk 36 (2.0.2+
                // demand 37). 2.0.1 has no bulk
                // getPageSizes call (that arrived
                // in 2.0.2+), so sizes are read
                // per page through the core's point
                // getters, which return PDF points
                // directly — the same numbers a
                // bulk call at 72 dpi would have
                // produced. A page whose size
                // cannot be read stays null here
                // and takes the fallback chain
                // below (a sibling page's size,
                // then the A4 default).
                val raw = (0 until count).map { i ->
                    runCatching {
                        val w = core.getPageWidthPoint(doc, i)
                        val h = core.getPageHeightPoint(doc, i)
                        if (w > 0 && h > 0) {
                            PdfPagePoints(w, h)
                        } else {
                            null
                        }
                    }.getOrNull()
                }
                (0 until count).map { i ->
                    raw.getOrNull(i)
                        ?: raw.firstOrNull { it != null }
                        ?: PdfPagePoints(
                            DEFAULT_PAGE_WIDTH_PT, DEFAULT_PAGE_HEIGHT_PT
                        )
                }
            } else {
                emptyList()
            }
            handedOff = true
            OpenedBook(fd, doc, count, sizes)
        } finally {
            if (!handedOff) runCatching { fd.close() }
        }
    }
}

/**
 * D16-G fix 4: unpacks one opened book into the host's state,
 * in the parent's fold order (descriptor, document, page
 * sizes, page count — verbatim assignments). The book arrives
 * as Any? because OpenedBook's document field must not be
 * named by any class built at composable entry (see
 * PdfDocSlot.kt); the cast back to OpenedBook happens here,
 * on the successful-open path only, and the document itself
 * lands in the untyped slot.
 */
internal fun unpackOpenedBook(
    book: Any?,
    slot: PdfDocSlot,
    setParcelFd: (ParcelFileDescriptor?) -> Unit,
    setPageSizesPt: (List<PdfPagePoints>) -> Unit,
    setTotalPages: (Int) -> Unit
) {
    val opened = book as? OpenedBook ?: return
    setParcelFd(opened.fd)
    slot.doc = opened.document
    setPageSizesPt(opened.sizes)
    setTotalPages(opened.pageCount)
}

/**
 * D16-G fix 4: the reader's dispose close, moved verbatim
 * from PdfViewerScreen's dispose effect (the document closes
 * before its descriptor, both inside the global PdfiumGate,
 * each close armored with its own catch — 1.2.52 / 1.2.54).
 * The document arrives as Any? from the slot and is cast back
 * here, in the engine-touch file, exactly like the text-layer
 * and render casts; the caller still launches this on its
 * detached IO scope, as the parent did.
 */
internal suspend fun closePdfBook(docToClose: Any?, fdToClose: ParcelFileDescriptor?) {
    sy.medpro.watani.data.PdfiumGate.run {
        try { (docToClose as? PdfDocument)?.close() } catch (_: Exception) {}
        try { fdToClose?.close() } catch (_: Exception) {}
    }
}

/**
 * True when an open failure is the binding's password failure
 * (1.2.75, P1-7): detected by the exception's class name, never by
 * importing the binding's exception type — the check must keep
 * compiling whatever the pinned binding ships. A password failure
 * is the ONLY open failure that prompts the student; every other
 * failure is the generic open error, as before.
 */
internal fun isPdfPasswordFailure(failure: Throwable): Boolean {
    var current: Throwable? = failure
    var passwordFailure = false
    while (current != null && !passwordFailure) {
        val name = current.javaClass.simpleName
        val message = current.message.orEmpty()
        passwordFailure = name == "PdfPasswordException" ||
            (name.contains("Password", ignoreCase = true) &&
                message.contains("password", ignoreCase = true))
        current = current.cause
    }
    return passwordFailure
}

/**
 * The PDFium pass of the text-layer extraction (1.2.52),
 * moved verbatim from the text-layer effect in
 * PdfViewerEffects.kt: the document arrives as Any? (the
 * scopes carry it untyped — see PdfViewerBundles.kt) and is
 * cast back to the real type here, inside this lazily loaded
 * file, exactly as PdfPageRender.kt casts it on the render
 * path. Null when there is no usable document or the pass
 * produced nothing.
 */
internal suspend fun loadPdfiumTextIndex(
    context: Context,
    pdfFile: File,
    pdfiumDoc: Any?,
    pageSizesPt: List<PdfPagePoints>
): BookTextIndex? {
    val doc = pdfiumDoc as? PdfDocument ?: return null
    return runCatching {
        PdfiumTextEngine.load(context, pdfFile, doc, pageSizesPt)
    }.getOrNull()
}

/**
 * The LAZY PDFium pass (1.2.75, P1-4): same document handling as
 * [loadPdfiumTextIndex], but the extraction runs page by page
 * through [PdfiumTextEngine.loadProgressive] — [startPage] first —
 * reporting each finished page through [onProgress]. The caller
 * keeps the whole-book [loadPdfiumTextIndex] path only as the
 * fallback's complement (it is still the PDFBox fallback's
 * trigger: a lazy pass that yields nothing usable still falls
 * back, exactly as before).
 */
// 1.2.75: the 6 params ARE the load (the source file + the open
// document + the page sizes + where to start + the progress
// callback) - a thin pass-through to PdfiumTextEngine, whose
// own loadProgressive carries the same contract.
@Suppress("LongParameterList")
internal suspend fun loadPdfiumTextIndexProgressive(
    context: Context,
    pdfFile: File,
    pdfiumDoc: Any?,
    pageSizesPt: List<PdfPagePoints>,
    startPage: Int,
    onProgress: (BookTextIndex, Int, Int) -> Unit
): BookTextIndex? {
    val doc = pdfiumDoc as? PdfDocument ?: return null
    return runCatching {
        PdfiumTextEngine.loadProgressive(context, pdfFile, doc, pageSizesPt, startPage, onProgress)
    }.getOrNull()
}
