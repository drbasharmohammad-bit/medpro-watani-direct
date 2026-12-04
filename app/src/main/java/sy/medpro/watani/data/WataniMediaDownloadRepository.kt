package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * D16-A (wave 5, CLUSTER5 §4.3 seam (c)): the media-download
 * family — First Aid booklet/media downloads, the unified
 * resumable fetch attempt, UWorld figures, concept images and
 * the auscultation downloads — extracted from
 * WataniRepository (the booklet/media bodies via
 * FirstAidRepository) into its own repository. This is a
 * MOVE, not a rewrite: every function below is the
 * pre-extraction body verbatim, with the shared platform
 * services it always used (the resumable fetch core, the temp
 * install, the section-cache points, the general HTTP client)
 * now called through [host], the WataniRepository that owns
 * them. All public entry points keep their names and
 * signatures as one-line delegates on WataniRepository, so no
 * caller changed.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WataniMediaDownloadRepository internal constructor(
    internal val context: Context,
    private val moshi: com.squareup.moshi.Moshi,
    internal val host: WataniRepository
) {

    /** Local file of a First Aid booklet PDF (library-download pattern:
     * a plain filesDir asset, downloaded on first open, then read by
     * the existing PdfViewerScreen). [relativePath] is the index's
     * booklet "file" value prefixed with "firstaid/", e.g.
     * "firstaid/booklets2/FirstAid-Step2-CARD-Booklet.pdf". */
    fun getFirstAidBookletFile(relativePath: String): File {
        val dir = File(context.filesDir, "firstaid_booklets")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, relativePath.replace('/', '_'))
    }

    suspend fun downloadFirstAidBooklet(
        relativePath: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetFile = getFirstAidBookletFile(relativePath)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        // PDF magic check (1.2.37 hardening): a real booklet starts
        // with the five bytes "%PDF-". Applied to the cached copy
        // AND to every fresh download before it is installed — a
        // right-size-but-wrong-content file (HTML error page, a
        // truncated transfer) must never reach the reader.
        if (isCompleteLocalFile(targetFile, expectedSize)) {
            if (firstAidBookletHasPdfHeader(targetFile)) {
                return@withContext Result.success(targetFile)
            }
            // Cached copy has the right size but is not a PDF:
            // drop it and fall through to a fresh download.
            targetFile.delete()
        }
        // D4: resumable fetch — the partial survives network failures
        // and resumes by Range on the next attempt; it is deleted
        // only by the verification failures below.
        val fetched = host.fetchToTempResumable(
            requestFor = {
                okhttp3.Request.Builder()
                    .url("${WataniApi.BASE_URL}$relativePath")
                    .build()
            },
            tempFile = tempFile,
            expectedSize = expectedSize,
            onProgress = onProgress
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                fetched.exceptionOrNull()
                    ?: Exception("تعذر تحميل الكتيّب — تحقق من الاتصال وحاول مجددًا.")
            )
        }
        // Post-transfer verification (1.2.37, kept): expected size
        // AND the PDF magic header. A mismatch is a VERIFICATION
        // failure — the only kind that deletes the partial.
        if (expectedSize > 0 && tempFile.length() != expectedSize) {
            val actualSize = tempFile.length()
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(
                java.io.IOException(
                    "حجم الكتيّب غير مطابق: المتوقع $expectedSize بايت والواصل فعليًا $actualSize بايت — حُذفت النسخة الناقصة."
                )
            )
        }
        if (!firstAidBookletHasPdfHeader(tempFile)) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(
                java.io.IOException(
                    "الملف المحمّل ليس كتيّب PDF صالحًا: ترويسة %PDF- مفقودة من أول الملف — حُذفت النسخة التالفة."
                )
            )
        }
        if (!host.installTempFile(tempFile, targetFile)) {
            return@withContext Result.failure(
                java.io.IOException("تعذر تثبيت الكتيّب على الجهاز.")
            )
        }
        Result.success(targetFile)
    }

    /** Local file of one Step-1 First Aid media figure (disk asset on
     * the public origin, auscultation-clip pattern). The pack's media
     * [file] value is "media/<id>.png" relative to the unit; on the
     * origin the figure lives at "firstaid/media/<UNIT>/<id>.png". */
    fun getFirstAidMediaFile(unitId: String, mediaFile: String): File {
        val dir = File(context.filesDir, "firstaid_media")
        if (!dir.exists()) dir.mkdirs()
        val base = mediaFile.substringAfterLast('/')
        return File(dir, "${unitId}_$base")
    }

    /** Downloads one Step-1 media figure to its local file (no-op
     * success when already present). Figures download WITH their unit:
     * the unit player pulls every media entry of the open unit, then
     * the reference renderer shows each figure at its in-text marker. */
    suspend fun downloadFirstAidMedia(
        unitId: String,
        mediaFile: String,
        expectedSize: Long = 0L
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val targetFile = getFirstAidMediaFile(unitId, mediaFile)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                // D7: a cached figure is trusted only when its bytes
                // carry a known image signature — a truncated or
                // wrong-content file is dropped and re-downloaded
                // instead of being served forever.
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            // D4: resumable fetch (partial kept on network failure).
            // D7: the fetch enforces the Content-Length / expected
            // size (when a caller has one) before returning, and the
            // landed temp must pass the image-header check below.
            val base = mediaFile.substringAfterLast('/')
            val fetched = host.fetchToTempResumable(
                requestFor = {
                    okhttp3.Request.Builder()
                        .url("${WataniApi.BASE_URL}firstaid/media/$unitId/$base")
                        .build()
                },
                tempFile = tempFile,
                expectedSize = expectedSize
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الشكل — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                // Verification failure: the only kind that deletes
                // the partial (D4 rule).
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!host.installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الشكل على الجهاز.")
                )
            }
            Result.success(targetFile)
        }

    /** N17: one fetch attempt of [fetchToTempResumable] — request,
     * Range negotiation, streaming write and verification — extracted
     * verbatim; the caller keeps only the bounded retry loop and its
     * policy. Returns the attempt's [FetchOutcome]. */
    internal fun attemptFetch(
        base: okhttp3.Request,
        tempFile: File,
        expectedSize: Long,
        onProgress: (Float) -> Unit
    ): FetchOutcome {
        val (done, offset) = attemptFetchIOException(tempFile, expectedSize)
        return done ?: attemptFetchException(base, tempFile, expectedSize, offset, onProgress)
    }

    /** Batch 5.1 extraction child of attemptFetch: the resume-offset
     * head. Returns the finished outcome when the temp already holds
     * the whole file, else null plus the offset to resume from. */
    private fun attemptFetchIOException(
        tempFile: File,
        expectedSize: Long
    ): Pair<FetchOutcome?, Long> {
        var offset = if (tempFile.exists()) tempFile.length() else 0L
        if (expectedSize > 0 && offset > expectedSize) {
            tempFile.delete()
            offset = 0L
        }
        // A previous attempt completed the temp and died
        // before installing it: it is already whole.
        val done = if (expectedSize > 0 && offset == expectedSize && offset > 0L) FetchOutcome.Done else null
        return done to offset
    }

    /** Batch 5.1 extraction child of attemptFetch: builds the (ranged)
     * request, executes it and classifies the response head. */
    private fun attemptFetchException(
        base: okhttp3.Request,
        tempFile: File,
        expectedSize: Long,
        offset: Long,
        onProgress: (Float) -> Unit
    ): FetchOutcome {
        val builder = base.newBuilder()
        if (offset > 0L) builder.header("Range", "bytes=$offset-")
        return host.client.newCall(builder.build()).execute().use { resp ->
            when {
                resp.code == WataniRepository.HTTP_RANGE_NOT_SATISFIABLE -> FetchOutcome.StalePartial
                !resp.isSuccessful -> throw java.io.IOException("HTTP ${resp.code}")
                else -> {
                    val body = resp.body
                        ?: throw java.io.IOException("empty body")
                    val decision = RangeResumePolicy.decideAppend(
                        resp.code,
                        RangeResumePolicy.parseContentRangeStart(
                            resp.header("Content-Range")
                        ),
                        offset
                    )
                    attemptFetchFileOutputStream(
                        AttemptFetchCopyRequest(resp, body, decision, tempFile, expectedSize, offset),
                        onProgress
                    )
                }
            }
        }
    }

    /** Batch 5.1 extraction child of attemptFetch: the append/discard
     * decision, the total-size computation and the short-read check. */
    private fun attemptFetchFileOutputStream(
        request: AttemptFetchCopyRequest,
        onProgress: (Float) -> Unit
    ): FetchOutcome {
        val resp = request.resp
        val body = request.body
        val decision = request.decision
        val tempFile = request.tempFile
        val expectedSize = request.expectedSize
        val offset = request.offset
        return when (decision) {
            RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
            RangeResumePolicy.AppendDecision.REJECT_AND_RETRY ->
                FetchOutcome.StalePartial
            else -> {
                val append =
                    decision == RangeResumePolicy.AppendDecision.APPEND
                val startOffset = if (append) offset else 0L
                val total = when {
                    expectedSize > 0L -> expectedSize
                    append -> RangeResumePolicy
                        .parseContentRangeTotal(resp.header("Content-Range"))
                        .takeIf { it > 0L } ?: -1L
                    else -> body.contentLength()
                }
                val downloaded = attemptFetchRange(request, append, startOffset, total, onProgress)
                if (total > 0L && downloaded != total) {
                    throw java.io.IOException(
                        "short read: $downloaded of $total"
                    )
                }
                FetchOutcome.Done
            }
        }
    }

    /** Batch 5.1 extraction child of attemptFetch: opens the body and
     * the temp streams and runs the byte copy. */
    private fun attemptFetchRange(
        request: AttemptFetchCopyRequest,
        append: Boolean,
        startOffset: Long,
        total: Long,
        onProgress: (Float) -> Unit
    ): Long = request.body.byteStream().use { input ->
        java.io.FileOutputStream(request.tempFile, append).use { out ->
            attemptFetchCopy(input, out, startOffset, total, onProgress)
        }
    }

    /** Batch 5.1 extraction child of attemptFetch: the chunk copy loop
     * itself (kept apart so its nesting stays within limits). */
    private fun attemptFetchCopy(
        input: java.io.InputStream,
        out: java.io.FileOutputStream,
        startOffset: Long,
        total: Long,
        onProgress: (Float) -> Unit
    ): Long {
        val buffer = ByteArray(WataniRepository.COPY_BUFFER_BYTES)
        var downloaded = startOffset
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            downloaded += n
            if (total > 0L) {
                onProgress(
                    (downloaded.toFloat() / total.toFloat())
                        .coerceIn(0f, 1f)
                )
            }
        }
        return downloaded
    }

    /** Local file of one UWorld enrichment figure (build 1.2.63):
     * figures live in one flat cache dir, downloaded on demand from
     * `uwenrich/media/` and then read offline forever. */
    fun getUworldMediaFile(fileName: String): File {
        val dir = File(context.filesDir, "uwenrich_media")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName.substringAfterLast('/'))
    }

    /** Downloads one enrichment figure to its local file (no-op success
     * when already present), same tmp-then-rename discipline as the
     * First Aid media downloads. */
    suspend fun downloadUworldMedia(
        fileName: String,
        expectedSize: Long = 0L
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val targetFile = getUworldMediaFile(fileName)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                // D7: same trust rule as the First Aid figures — a
                // cached file without a known image signature is
                // dropped and re-downloaded, never served forever.
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            val base = fileName.substringAfterLast('/')
            // Enrichment figures are restricted content (1.2.63):
            // routed through the gateway with the activation token
            // by the shared switch point — null when no usable
            // token exists (the caller then shows no figure).
            if (WorkerActivationApi.contentRequest(context, "uwenrich/media/$base") == null) {
                return@withContext Result.failure(
                    Exception("الشكل ضمن المحتوى المقيّد — فعّل التطبيق أولًا.")
                )
            }
            // D4: resumable fetch; the request is rebuilt per attempt
            // so a refreshed token is picked up between retries.
            val fetched = host.fetchToTempResumable(
                requestFor = {
                    WorkerActivationApi.contentRequest(context, "uwenrich/media/$base")
                },
                tempFile = tempFile,
                expectedSize = expectedSize
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الشكل — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!host.installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الشكل على الجهاز.")
                )
            }
            Result.success(targetFile)
        }

    /** Local file of one concept clinical image (1.2.70 IMG):
     * images live in one flat cache dir (the UWorld figures
     * pattern), keyed by the base name of the unit's published
     * relative path. A reference [conceptImageFileName] rejects
     * resolves to a file named after nothing — callers must check
     * the reference first; this getter is only ever called with a
     * validated path. */
    fun getConceptImageFile(imagePath: String): File {
        val dir = File(context.filesDir, "concept_images")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, imagePath.substringAfterLast('/'))
    }

    /**
     * Downloads one concept clinical image to its local file
     * (no-op success when already present and valid), same
     * discipline as [downloadFirstAidMedia] / [downloadUworldMedia]:
     * D7 header trust on the cached copy, D4 resumable fetch, the
     * landed temp must pass the image-header check, tmp-then-install.
     *
     * The concepts pack is FREE public content (it is deliberately
     * not on the gateway's restricted allow-list — see
     * ConceptsPackManager), so the image is fetched from the public
     * origin at exactly the path the pack publishes, relative to
     * the content root: WataniApi.BASE_URL + "concept-images/<file>".
     * An unusable reference (see [conceptImageRelativePath]) fails
     * without any request.
     */
    suspend fun downloadConceptImage(imagePath: String): Result<File> =
        withContext(Dispatchers.IO) {
            val relative = conceptImageRelativePath(imagePath)
                ?: return@withContext Result.failure(
                    java.io.IOException("مرجع صورة غير صالح في الحزمة — لن يُجلب.")
                )
            val targetFile = getConceptImageFile(relative)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            val fetched = host.fetchToTempResumable(
                requestFor = {
                    okhttp3.Request.Builder()
                        .url("${WataniApi.BASE_URL}$relative")
                        .build()
                },
                tempFile = tempFile
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الصورة — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!host.installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الصورة على الجهاز.")
                )
            }
            Result.success(targetFile)
        }

    /** True when every image the pack's units reference is already
     * on the device as a valid image file — the offline completeness
     * check behind [prefetchConceptImages] and the unit screen's
     * local-only rendering (a listed image that is not here simply
     * does not render; the pack download is what guarantees it). */
    fun conceptImagesComplete(units: List<ConceptUnitDto>): Boolean =
        conceptImagePaths(units).all { path ->
            val file = getConceptImageFile(path)
            file.exists() && file.length() > 0 &&
                ImageHeaderCheck.fileMatchesKnownFormat(file)
        }

    /**
     * 1.2.70 IMG — the O3 bundle rule for the concepts pack: lands
     * every image the installed pack's units reference;
     * already-present images are no-op successes inside
     * [downloadConceptImage], so a retry fetches only what is
     * missing.
     *
     * 1.2.72 — rebuilt on [prefetchConceptImagesResilient]: the
     * 1.2.71 loop fetched the 236 images strictly one by one, sent
     * NO progress for the whole phase (the bar sat at the section
     * share), and aborted the entire bundle on the FIRST failure
     * — on the doctor's slow connection the completion ran past
     * an hour looking exactly like a hang. Now: per-image
     * (done, total) progress via [onImagesProgress], bounded
     * parallelism, failures collected into the outcome's
     * remaining set, and cancellation propagates (never caught
     * here). Ordinary failures never throw.
     */
    internal suspend fun prefetchConceptImages(
        units: List<ConceptUnitDto>,
        onImagesProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ConceptImagesOutcome = prefetchConceptImagesResilient(
        paths = conceptImagePaths(units),
        fetch = { path -> downloadConceptImage(path).isSuccess },
        onProgress = onImagesProgress
    )

    suspend fun getAuscultationArEnvelope(): AuscultationArEnvelope? = host.pack.getCachedPack("auscultation_ar.json") {
        moshi.adapter(AuscultationArEnvelope::class.java).fromJson(it)
    }

    suspend fun downloadAuscultationAr(): Result<AuscultationArEnvelope> = withContext(Dispatchers.IO) {
        val file = host.getSectionFile("auscultation_ar.json")
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        // D4: resumable fetch under the unified policy — the partial
        // survives network failures and resumes by Range; it is
        // deleted only when the downloaded content fails validation
        // below. The overlay's absence stays fully silent exactly as
        // before (any failure is the internal "no overlay" signal).
        val fetched = host.fetchToTempResumable(
            requestFor = {
                okhttp3.Request.Builder()
                    .url("${WataniApi.BASE_URL}auscultation_ar.json")
                    .build()
            },
            tempFile = tempFile
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                fetched.exceptionOrNull()
                    ?: Exception("auscultation_ar unavailable")
            )
        }
        val parsed = try {
            val jsonString = tempFile.readText(Charsets.UTF_8)
            moshi.adapter(AuscultationArEnvelope::class.java).fromJson(jsonString)
        } catch (e: Exception) {
            null
        }
        val clips = parsed?.clips
        if (parsed == null || clips.isNullOrEmpty() || parsed.count != clips.size) {
            // Verification failure: the partial can never become
            // valid — this is the one case that deletes it.
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(Exception("محتوى ملف الوصف العربي غير مطابق"))
        }
        // Phase-2 hardening: validated plaintext is stored
        // encrypted through the central section write point.
        val jsonString = tempFile.readText(Charsets.UTF_8)
        if (!host.writeSectionText("auscultation_ar.json", jsonString)) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(Exception("تعذر حفظ ملف الوصف العربي"))
        }
        if (tempFile.exists()) tempFile.delete()
        Result.success(parsed)
    }

    fun getAuscultationClipFile(fileName: String): File {
        val dir = File(context.filesDir, "auscultation_clips")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName.replace('/', '_'))
    }

    suspend fun downloadAuscultationClip(
        fileName: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val fetch = host.downloadAuscultationClipFile(fileName, expectedSize, onProgress)
        fetch.finished ?: host.downloadAuscultationClipException(fetch)
    }
}

private fun firstAidBookletHasPdfHeader(f: File): Boolean = try {
    if (!f.exists() || f.length() < FirstAidRepository.PDF_HEADER_LENGTH) {
        false
    } else {
        f.inputStream().use { input ->
            val head = ByteArray(FirstAidRepository.PDF_HEADER_LENGTH)
            val off = readFirstAidHeaderBytes(input, head)
            off == head.size && String(head, Charsets.US_ASCII) == "%PDF-"
        }
    }
} catch (_: Exception) {
    false
}

/** Reads up to [head].size bytes from [input] into [head]; returns
 * the number of bytes actually read (batch 5.7 NestedBlockDepth
 * cure: the read loop of [firstAidBookletHasPdfHeader], verbatim). */
private fun readFirstAidHeaderBytes(input: java.io.InputStream, head: ByteArray): Int {
    var off = 0
    while (off < head.size) {
        val r = input.read(head, off, head.size - off)
        if (r < 0) break
        off += r
    }
    return off
}
