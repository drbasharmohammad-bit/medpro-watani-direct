package sy.medpro.watani.data

import java.io.File
import java.io.InputStream

// Wave 5 cluster 5 batch 5.2: the booklet verification family
// moved verbatim out of BookletDownloadManager (BookletData.kt)
// into this sibling file — same package, same behaviour; the
// move is the file's TooManyFunctions cure for the manager
// object and keeps the verify helpers beside their exception.

/** Wave5-C4: named constant (value byte-identical). */
private const val PDF_HEADER_LENGTH = 5

/** A booklet VERIFICATION failure (size / PDF header): kept
 * deliberately distinct from IOException so the D4 retry loop
 * never treats it as network weather and re-downloads — it is
 * terminal for the attempt and deletes the partial. */
internal class BookletVerificationException(message: String) : Exception(message)

/** Verification + install for one completed booklet temp
 * (D4): a size or PDF-header mismatch is a VERIFICATION
 * failure — the only failure kind that deletes the partial. */
internal fun verifyAndInstall(temp: File, target: File, expectedSize: Long) {
    if (expectedSize > 0 && temp.length() != expectedSize) {
        val actual = temp.length()
        temp.delete()
        throw BookletVerificationException(
            "حجم الكتيّب غير مطابق: المتوقع $expectedSize بايت والواصل فعليًا $actual بايت — حُذفت النسخة الناقصة."
        )
    }
    if (!hasPdfHeader(temp)) {
        temp.delete()
        throw BookletVerificationException("الملف الواصل ليس PDF صالحًا — حُذف ولن يُفتح.")
    }
    if (target.exists()) target.delete()
    if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
    }
}

/** A real booklet starts with the five bytes "%PDF-". */
internal fun hasPdfHeader(f: File): Boolean =
    // N2: guard clauses + extracted read loop keep the depth flat.
    f.exists() && f.length() >= PDF_HEADER_LENGTH &&
        readHeaderBytes(f)?.let { String(it, Charsets.US_ASCII) == "%PDF-" } == true

/** Reads exactly the first five bytes of [f], or null on any failure/short read. */
internal fun readHeaderBytes(f: File): ByteArray? = try {
    f.inputStream().use { input -> readHeaderBytesFrom(input) }
} catch (_: Exception) {
    null
}

/** The read loop of [readHeaderBytes] over an open stream. */
private fun readHeaderBytesFrom(input: InputStream): ByteArray? {
    val head = ByteArray(PDF_HEADER_LENGTH)
    var off = 0
    while (off < head.size) {
        val r = input.read(head, off, head.size - off)
        if (r < 0) break
        off += r
    }
    return if (off == head.size) head else null
}
