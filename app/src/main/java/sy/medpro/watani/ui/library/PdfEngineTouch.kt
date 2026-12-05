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
internal suspend fun openPdfBook(context: Context, pdfFile: File): OpenedBook {
    // (1.2.54): the open is a native FPDF entry too —
    // it takes the global PdfiumGate like every other
    // one, so a previous book's still-draining text
    // walk or close can never overlap it.
    return sy.medpro.watani.data.PdfiumGate.run {
        val fd = ParcelFileDescriptor.open(
            pdfFile, ParcelFileDescriptor.MODE_READ_ONLY
        )
        var handedOff = false
        try {
            val core = PdfiumCore(context)
            val doc = core.newDocument(fd)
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
