package sy.medpro.watani.data

/**
 * Unified retry + Range-resume policy for the booklet / media
 * download paths (1.2.70 D4, generalising the sections' 1.2.67
 * discipline to FirstAidBooklet, BookletDownloadManager,
 * FirstAidMedia, UworldMedia and AuscultationAr — audit finding 4:
 * those paths were single-attempt and deleted the partial on every
 * failure, so a connection dropping at 90% restarted from zero on
 * every tap).
 *
 * Pure and JVM-testable: the two decisions every resumable path
 * must make identically —
 *  1. whether a response may be APPENDED to the kept partial, and
 *  2. whether a failure keeps the partial for the next attempt.
 */
object RangeResumePolicy {
    // Wave5-C4: named constants (values byte-identical).
    private const val HTTP_OK = 200
    private const val HTTP_PARTIAL_CONTENT = 206
    private const val HTTP_RANGE_NOT_SATISFIABLE = 416


    enum class AppendDecision {
        /** Write the body over the temp from byte 0 (truncate). */
        WRITE_FRESH,

        /** Append the body at the requested offset. */
        APPEND,

        /** The partial no longer matches the server's file (416):
         * discard it and retry from zero. */
        DISCARD_AND_RETRY,

        /** A 206 whose Content-Range does not start at the
         * requested offset: never append it — discard the partial
         * and retry from zero (the sections' D6 rule, applied here
         * from the start). */
        REJECT_AND_RETRY
    }

    /** The append decision for one response to a request that
     * asked to resume at [requestedOffset] (0 = no Range sent). */
    fun decideAppend(
        responseCode: Int,
        contentRangeStart: Long?,
        requestedOffset: Long
    ): AppendDecision = when {
        responseCode == HTTP_RANGE_NOT_SATISFIABLE -> AppendDecision.DISCARD_AND_RETRY
        requestedOffset <= 0L -> AppendDecision.WRITE_FRESH
        responseCode == HTTP_OK -> AppendDecision.WRITE_FRESH
        responseCode == HTTP_PARTIAL_CONTENT ->
            if (contentRangeStart != null && contentRangeStart == requestedOffset) {
                AppendDecision.APPEND
            } else {
                AppendDecision.REJECT_AND_RETRY
            }
        else -> AppendDecision.WRITE_FRESH
    }

    /** Start offset out of a `Content-Range: bytes a-b/TOTAL`
     * header; null when absent or malformed. */
    fun parseContentRangeStart(header: String?): Long? {
        val trimmed = header?.takeIf { it.isNotBlank() }?.trim()
        val dash = trimmed?.indexOf('-') ?: -1
        return if (trimmed == null || !trimmed.startsWith("bytes") || dash < 0) {
            null
        } else {
            trimmed.substring("bytes".length, dash).trim().toLongOrNull()
        }
    }

    /** Total out of the same header; -1 when absent or malformed. */
    fun parseContentRangeTotal(header: String?): Long {
        val slash = header?.takeIf { it.isNotBlank() }?.lastIndexOf('/') ?: -1
        return if (slash < 0) {
            -1L
        } else {
            header!!.substring(slash + 1).trim().toLongOrNull() ?: -1L
        }
    }

    enum class FailureKind {
        /** Transport weather: I/O drops, timeouts, HTTP errors,
         * short reads. */
        NETWORK,

        /** The completed bytes failed verification (size, header,
         * parse): the partial can never become valid. */
        VERIFICATION
    }

    /** THE retention rule (D4): the partial is kept on network
     * failures — the next attempt resumes from it — and deleted
     * ONLY on verification failure. */
    fun shouldKeepPartial(kind: FailureKind): Boolean =
        kind == FailureKind.NETWORK
}

/**
 * The section temp's resume sidecar (1.2.70 D6, on the AppUpdate
 * PartMeta pattern): which path the kept partial belongs to, the
 * ETag it was started under (sent back as If-Range), and the
 * expected total. The sidecar is trusted ONLY while its temp file
 * exists — an orphaned sidecar (temp installed or deleted) is
 * discarded by the fetch path, so no cleanup is owed at the many
 * temp-delete sites. Serialization reuses AppUpdate's tested
 * key=value format.
 */
/**
 * Image-format header check (1.2.70 D7): the media paths carry no
 * manifest size for their figures, so before a downloaded figure
 * may be installed — and before a cached one may be trusted — its
 * first bytes must carry a known image signature (PNG / JPEG /
 * GIF / WebP). A truncated or error-page body fails here and is
 * treated as a verification failure, never installed.
 */
object ImageHeaderCheck {
    // Wave5-C4: signature-byte constants (S3; values byte-identical).
    private const val HEADER_BYTES = 12
    private const val PNG_SIGNATURE_BYTE_4 = 0x0D
    private const val PNG_SIGNATURE_BYTE_5 = 0x0A
    private const val PNG_SIGNATURE_BYTE_6 = 0x1A
    private const val PNG_SIGNATURE_BYTE_7 = 0x0A
    private const val GIF_SIGNATURE_BYTE_3 = 0x38
    private const val RIFF_LAST_BYTE_INDEX = 3
    private const val RIFF_FORMAT_OFFSET = 8
    private const val WEBP_BYTE_1_OFFSET = 9
    private const val WEBP_BYTE_2_OFFSET = 10
    private const val WEBP_FORMAT_END_OFFSET = 11


    private val PNG = byteArrayOf(
        0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
        PNG_SIGNATURE_BYTE_4.toByte(), PNG_SIGNATURE_BYTE_5.toByte(),
        PNG_SIGNATURE_BYTE_6.toByte(), PNG_SIGNATURE_BYTE_7.toByte()
    )
    private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val GIF = byteArrayOf(
        'G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), GIF_SIGNATURE_BYTE_3.toByte()
    )

    fun matchesKnownFormat(head: ByteArray): Boolean =
        matchesSignature(head, PNG) || matchesSignature(head, JPEG) ||
            matchesSignature(head, GIF) || matchesWebP(head)

    /** True when [head] starts with the whole [signature]. */
    private fun matchesSignature(head: ByteArray, signature: ByteArray): Boolean =
        head.size >= signature.size && signature.indices.all { head[it] == signature[it] }

    /** WebP: "RIFF" .... "WEBP" */
    private fun matchesWebP(head: ByteArray): Boolean =
        head.size >= HEADER_BYTES &&
            head[0] == 0x52.toByte() && head[1] == 0x49.toByte() &&
            head[2] == 0x46.toByte() && head[RIFF_LAST_BYTE_INDEX] == 0x46.toByte() &&
            head[RIFF_FORMAT_OFFSET] == 0x57.toByte() && head[WEBP_BYTE_1_OFFSET] == 0x45.toByte() &&
            head[WEBP_BYTE_2_OFFSET] == 0x42.toByte() && head[WEBP_FORMAT_END_OFFSET] == 0x50.toByte()

    /** Reads up to the first 12 bytes of [file] and applies
     * [matchesKnownFormat]; any read failure is a mismatch. */
    fun fileMatchesKnownFormat(file: java.io.File): Boolean {
        // N14: guard clauses + extracted head read keep the depth flat.
        val head = if (!file.exists() || file.length() < JPEG.size) null else readHead(file)
        return head != null && matchesKnownFormat(head)
    }

    /** Reads up to the first 12 bytes of [file]; null on any read failure. */
    private fun readHead(file: java.io.File): ByteArray? = try {
        file.inputStream().use { input -> readHeadBytes(input) }
    } catch (_: Exception) {
        null
    }

    /** The read loop of [readHead], extracted so neither function
     * nests past the depth gate. */
    private fun readHeadBytes(input: java.io.InputStream): ByteArray {
        val head = ByteArray(HEADER_BYTES)
        var off = 0
        while (off < head.size) {
            val r = input.read(head, off, head.size - off)
            if (r < 0) break
            off += r
        }
        return head.copyOf(off)
    }
}

object SectionResumeMeta {

    fun fileFor(tempFile: java.io.File): java.io.File =
        java.io.File(tempFile.parentFile, tempFile.name + ".meta")

    fun read(file: java.io.File): AppUpdate.PartMeta? = try {
        if (file.exists()) AppUpdate.parseMeta(file.readText()) else null
    } catch (_: Exception) {
        null
    }

    fun write(file: java.io.File, meta: AppUpdate.PartMeta) {
        try {
            file.writeText(AppUpdate.encodeMeta(meta))
        } catch (_: Exception) {
        }
    }

    fun delete(file: java.io.File) {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }
}
