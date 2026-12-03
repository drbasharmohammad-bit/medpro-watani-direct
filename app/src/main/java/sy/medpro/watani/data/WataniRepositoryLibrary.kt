package sy.medpro.watani.data

import java.io.File

/** Batch 5.1: one fetchLibrary attempt's outcome — the attempt
 * result when the loop should stop, the error to remember, and
 * whether the next attempt starts without the backoff delay. */
internal class FetchLibraryAttemptOutcome(
    val result: Result<LibraryEnvelope?>?,
    val lastError: Exception?,
    val retryImmediately: Boolean
)

/** Batch 5.1 extraction child of fetchLibrary: the F3 freshness
 * short-circuit and the gateway request build. Returns the early
 * result when the stored copy is already current (or when no
 * request can be built), else the request to drive. */
internal suspend fun WataniRepository.fetchLibraryF3(): Pair<Result<LibraryEnvelope?>?, okhttp3.Request?> {
    // Cache audit fix F3 (1.2.45): freshness short-circuit —
    // before this, EVERY library entry re-downloaded the whole
    // index even when the copy on disk was already the
    // manifest's current one. The stored copy's hash (computed
    // from its own bytes with the family algorithm) is compared
    // with the manifest entry through the same TTL snapshot the
    // refresh checks use; a match serves the disk copy with no
    // download at all. Any doubt (no snapshot, no stored copy,
    // no declared hash) falls through to the full fetch below.
    val snapshotEntry = fetchManifestForRefresh()?.files?.get("library.json")
    var early: Result<LibraryEnvelope?>? = null
    if (snapshotEntry != null) {
        val storedText = readSectionText("library.json")
        val storedHash = storedText?.let {
            SectionVerification.manifestHashHex("library.json", it.toByteArray(Charsets.UTF_8))
        }
        if (storedHash != null &&
            storedHash.equals(snapshotEntry.hash?.trim().orEmpty(), ignoreCase = true)
        ) {
            early = getLibraryEnvelope()?.let { Result.success(it) }
        }
    }
    // library.json is a restricted path (contract): via the Worker
    // gateway with the activation token. Null = not activated.
    val request = if (early == null) WorkerActivationApi.contentRequest(context, "library.json") else null
    val failure: Result<LibraryEnvelope?>? = if (early == null && request == null) {
        Result.failure(Exception("المكتبة تحتاج كود تفعيل — فعّل حسابك أولاً."))
    } else {
        null
    }
    return (early ?: failure) to request
}

/** Batch 5.1 extraction child of fetchLibrary: one attempt's
 * response classification (the response is closed by use{} on
 * every exit, D8/M7). */
internal fun WataniRepository.fetchLibraryException(
    libraryRequest: okhttp3.Request,
    lastError: Exception?
): FetchLibraryAttemptOutcome =
    client.newCall(libraryRequest).execute().use { resp ->
        when {
            resp.code == WataniRepository.HTTP_NOT_FOUND -> FetchLibraryAttemptOutcome(
                Result.success(null),
                lastError,
                false
            )
            resp.code == WataniRepository.HTTP_UNAUTHORIZED || resp.code == WataniRepository.HTTP_FORBIDDEN ->
                // M3: revoked activation — no retry, no
                // cached fallback, prompt event fires
                // from the gateway path.
                FetchLibraryAttemptOutcome(
                    Result.failure(gatewayAuthFailure(context)),
                    lastError,
                    false
                )
            !resp.isSuccessful -> FetchLibraryAttemptOutcome(
                null,
                Exception("فشل جلب المكتبة — تأكد من اتصال الإنترنت."),
                false
            )
            else -> fetchLibraryException2(resp, lastError)
        }
    }

/** Batch 5.1 extraction child of fetchLibrary: the successful
 * response — stream to temp, parse, store encrypted. Parse/store
 * failures raise LibraryStorageException (§3.8). */
internal fun WataniRepository.fetchLibraryException2(
    resp: okhttp3.Response,
    lastError: Exception?
): FetchLibraryAttemptOutcome {
    val body = resp.body
    return if (body == null) {
        FetchLibraryAttemptOutcome(null, Exception("استجابة فارغة من الخادم."), true)
    } else {
        // D5: the index streams to a temp
        // file and is parsed from it, then
        // stored ENCRYPTED by streaming
        // from that same file.
        val libraryTemp = File(context.cacheDir, "library_fetch.tmp")
        body.byteStream().use { input ->
            java.io.FileOutputStream(libraryTemp).use { out ->
                input.copyTo(out)
            }
        }
        val parsed = libraryTemp.inputStream().use { input ->
            libraryAdapter.fromJson(okio.Buffer().readFrom(input))
        } ?: throw LibraryStorageException("ملف المكتبة غير صالح")
        // Phase-2 hardening: verified
        // (parsed) above, then stored
        // ENCRYPTED through the central
        // write point. F-07 spirit: a failed
        // save surfaces as a failure, never
        // as success; the old copy stays.
        if (!writeSectionFile("library.json", libraryTemp)) {
            throw LibraryStorageException("تعذر حفظ ملف المكتبة على الجهاز")
        }
        libraryTemp.delete()
        WorkerActivationApi.noteServerVerified(context)
        // Books never surface in-app; the
        // stored copy stays complete — only
        // the returned envelope is filtered.
        FetchLibraryAttemptOutcome(Result.success(parsed.videosOnly()), lastError, false)
    }
}

/** Batch 5.1 extraction child of downloadLibraryItem: the integrity,
 * routing and free-space gates. Returns the finished result, or
 * null when the download should proceed. */
internal suspend fun WataniRepository.downloadLibraryItemHeader(
    item: LibraryItem,
    onProgress: (Float) -> Unit
): LibraryDownloadResult? {
    val integrityResult = sy.medpro.watani.security.DeviceIntegrityCheck.checkDeviceIntegrity(context)
    return when {
        integrityResult is sy.medpro.watani.security.DeviceIntegrityCheck.IntegrityResult.Compromised ->
            LibraryDownloadResult.fail(sy.medpro.watani.security.DeviceIntegrityCheck.getBlockMessage(integrityResult))
        item.fileUrl == null -> LibraryDownloadResult.fail("رابط الملف غير متوفر في محتوى المكتبة")
        isHlsItem(item) -> downloadHlsItem(item, onProgress)
        isItemDownloadedAndEncrypted(item) -> LibraryDownloadResult.ok(getLibraryEncryptedFile(item))
        // 1.2.70 M8: free-space gate for book/video downloads (see
        // DiskSpace) — a clear message instead of a mid-download
        // failure on a full device.
        !DiskSpace.hasRoomFor(context.filesDir, item.size ?: 0L) ->
            LibraryDownloadResult.fail(DiskSpace.INSUFFICIENT_MESSAGE)
        else -> null
    }
}

/** Batch 5.1 extraction child of downloadLibraryItem: one download
 * attempt (request, response classification, body copy, install
 * checks). Returns the finished result, or null to retry. */
internal fun WataniRepository.downloadLibraryItemBody(
    item: LibraryItem,
    plainTarget: File,
    plainTemp: File,
    attempt: Int,
    onProgress: (Float) -> Unit
): LibraryDownloadResult? {
    var result: LibraryDownloadResult? = null
    var retry = false
    val url = item.fileUrl!!
    try {
        val existingBytes = if (plainTemp.exists()) plainTemp.length() else 0L
        // Same switch point for absolute file URLs: Pages /v1/
        // URLs under a restricted prefix (e.g. books/) go via the
        // Worker gateway; other hosts stay direct, unchanged.
        var requestFailure: LibraryDownloadResult? = null
        val itemRequest = try {
            WorkerActivationApi.contentRequestForUrl(context, url)
        } catch (_: IllegalArgumentException) {
            requestFailure = LibraryDownloadResult.fail("رابط الملف غير صالح")
            null
        }
        if (itemRequest == null && requestFailure == null) {
            requestFailure = LibraryDownloadResult.fail("هذا الملف يحتاج كود تفعيل — فعّل حسابك أولاً.")
        }
        if (requestFailure != null) {
            result = requestFailure
        } else {
            val builder = itemRequest!!.newBuilder()
            if (existingBytes > 0) builder.header("Range", "bytes=$existingBytes-")
            val responseOutcome = downloadLibraryItemResponse(
                item, builder.build(), plainTemp, attempt, onProgress
            )
            result = responseOutcome.first
            retry = responseOutcome.second
            if (result == null && !retry) {
                val footerResult = downloadLibraryItemFooter(item, plainTarget, plainTemp, attempt, onProgress)
                if (footerResult == null) {
                    retry = true
                } else {
                    result = footerResult
                }
            }
        }
    } catch (e: Exception) {
        if (attempt >= 2) {
                // Book-download fix: KEEP the partial temp file on a
                // network failure so the next tap resumes via Range
                // (the gateway now serves ranges from cache) instead
                // of restarting a 20MB book from zero every time.
                result = LibraryDownloadResult.fail(
                    "تعذر التحميل — تحقق من اتصال الإنترنت وحاول مجددًا (سيُستأنف من حيث توقف)."
                )
        }
    }
    return if (retry) null else result
}

/** Batch 5.1 extraction child of downloadLibraryItem: the response
 * classification. Returns the finished result (or null) and
 * whether the attempt loop should retry. */
internal fun WataniRepository.downloadLibraryItemResponse(
    item: LibraryItem,
    request: okhttp3.Request,
    plainTemp: File,
    attempt: Int,
    onProgress: (Float) -> Unit
): Pair<LibraryDownloadResult?, Boolean> {
    var result: LibraryDownloadResult? = null
    var retry = false
    val existingBytes = if (plainTemp.exists()) plainTemp.length() else 0L
    client.newCall(request).execute().use { resp ->
            when {
                resp.code == WataniRepository.HTTP_UNAUTHORIZED || resp.code == WataniRepository.HTTP_FORBIDDEN -> {
                    // M3: revoked activation — the prompt itself
                    // fires from the activationLost event; the
                    // failure text stands alone, no HTTP generic.
                    WorkerActivationApi.notifyActivationLost(context)
                    refreshDownloadedSections()
                    result = LibraryDownloadResult.fail(
                        "انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل."
                    )
                }
                resp.code == WataniRepository.HTTP_RANGE_NOT_SATISFIABLE -> {
                    // Detector fix (b5): stale Range — drop the temp
                    // and let the attempt loop retry from zero.
                    plainTemp.delete()
                    if (attempt < 2) retry = true
                    else result = LibraryDownloadResult.fail("تعذر استئناف التحميل — أعد المحاولة.")
                }
                !resp.isSuccessful && resp.code != WataniRepository.HTTP_PARTIAL_CONTENT -> {
                    result = LibraryDownloadResult.fail("فشل التحميل — تأكد من اتصال الإنترنت.")
                }
                else -> {
                    result = downloadLibraryItemFileOutputStream(resp, existingBytes, plainTemp, item, onProgress)
                }
            }
        }
    return result to retry
}

/** Batch 5.1 extraction child of downloadLibraryItem: the response
 * body stream copy into the temp file. Returns the empty-body
 * failure, or null when the body landed whole. */
internal fun WataniRepository.downloadLibraryItemFileOutputStream(
    resp: okhttp3.Response,
    existingBytes: Long,
    plainTemp: File,
    item: LibraryItem,
    onProgress: (Float) -> Unit
): LibraryDownloadResult? {
    val isPartial = resp.code == WataniRepository.HTTP_PARTIAL_CONTENT
    val startBytes = if (isPartial) existingBytes else {
        if (plainTemp.exists()) plainTemp.delete()
        0L
    }
    val body = resp.body
    return if (body == null) {
        LibraryDownloadResult.fail("استجابة فارغة من الخادم.")
    } else {
        val contentLength = body.contentLength()
        val total = when {
            contentLength > 0 -> contentLength + startBytes
            (item.size ?: 0L) > 0 -> item.size!! + startBytes
            else -> 0L
        }
        body.byteStream().use { input ->
            java.io.FileOutputStream(plainTemp, startBytes > 0).use { output ->
                copyLibraryBody(input, output, startBytes, total, onProgress)
            }
        }
        null
    }
}

/** Batch 5.1 extraction child of downloadLibraryItem: the install
 * checks after a whole body landed (size, rename, verify, PDF
 * header, encryption). Returns the finished result, or null to
 * retry. */
internal fun WataniRepository.downloadLibraryItemFooter(
    item: LibraryItem,
    plainTarget: File,
    plainTemp: File,
    attempt: Int,
    onProgress: (Float) -> Unit
): LibraryDownloadResult? {
    var result: LibraryDownloadResult? = null
    var retry = false
    if (item.size != null && item.size > 0 && plainTemp.length() != item.size) {
        plainTemp.delete()
        if (attempt < 2) retry = true
        else result = LibraryDownloadResult.fail("حجم الملف غير مطابق للمتوقع")
    }
    if (!retry && result == null) {
        if (plainTarget.exists()) plainTarget.delete()
        if (!plainTemp.renameTo(plainTarget)) {
            plainTemp.delete()
            result = LibraryDownloadResult.fail("تعذر حفظ الملف على الجهاز")
        }
    }
    if (!retry && result == null) {
        val reason = verifyLibraryFile(plainTarget, item)
        if (reason != null) {
            plainTarget.delete()
            if (attempt < 2) retry = true
            else result = LibraryDownloadResult.fail("الملف تالف ($reason) — أعد المحاولة")
        }
    }
    if (!retry && result == null) {
        if (isPdfItem(item) && !hasPdfHeader(plainTarget)) {
            plainTarget.delete()
            if (attempt < 2) retry = true
            else result = LibraryDownloadResult.fail("الملف المحمّل ليس PDF سليمًا — أعد المحاولة")
        }
    }
    if (!retry && result == null) {
        onProgress(WataniRepository.PROGRESS_TAIL_START)
        val encFile = getLibraryEncryptedFile(item)
        if (!sy.medpro.watani.security.ContentEncryption.encryptFile(context, plainTarget, encFile) { p ->
                onProgress(WataniRepository.PROGRESS_TAIL_START + p * WataniRepository.PROGRESS_TAIL_SPAN)
            }) {
            plainTarget.delete()
            encFile.delete()
            result = LibraryDownloadResult.fail("فشل تشفير الملف")
        } else {
            plainTarget.delete()
            // Side-car SRT travels with the video; its failure never
            // fails the video download (see downloadLibrarySubtitle).
            downloadLibrarySubtitle(item)
            onProgress(1f)
            result = LibraryDownloadResult.ok(encFile)
        }
    }
    return if (retry) null else result
}

/** Batch 5.1 extraction child of openLibraryItem: the HLS branch.
 * Returns the finished result for HLS items, null otherwise. */
internal fun WataniRepository.openLibraryItemException(item: LibraryItem): Result<File>? {
    var result: Result<File>? = null
    if (isHlsItem(item)) {
        // Phase-3 (§4.2/§4.4): a legacy plain tree still on disk is
        // migrated on this first open after the update if the
        // scheduled sweep has not reached it yet.
        if (!isHlsEncTreeValid(item) && getLibraryHlsDir(item).exists()) {
            migratePlainHlsTree(item)
        }
        result = if (!isHlsEncTreeValid(item)) {
            Result.failure(Exception("تعذر العثور على الملف المحمّل"))
        } else {
            val sessionMaster = buildHlsPlaybackSession(item)
            if (sessionMaster == null || !sessionMaster.exists()) {
                // Playlist integrity failed at open: purge the tree so
                // the next tap re-downloads (book-flow behaviour).
                deleteLibraryItem(item)
                Result.failure(
                    Exception("النسخة المحفوظة تالفة — حُذفت، أعد تحميل الفيديو")
                )
            } else {
                Result.success(sessionMaster)
            }
        }
    }
    return result
}

/** Batch 5.1 extraction child of openLibraryItem: the decrypt and
 * the open-time integrity gate for non-HLS items. */
internal fun WataniRepository.openLibraryItemException2(item: LibraryItem): Result<File> {
    val encFile = getLibraryEncryptedFile(item)
    return if (!encFile.exists()) {
        Result.failure(Exception("تعذر العثور على الملف المحمّل"))
    } else {
        val tempFile = getDecryptTempFile(item)
        if (tempFile.exists()) tempFile.delete()
        val success = sy.medpro.watani.security.ContentEncryption.decryptFile(context, encFile, tempFile)
        var result: Result<File>? = null
        if (!success || !tempFile.exists()) {
            tempFile.delete()
            result = Result.failure(Exception("تعذر فتح الملف المحمّل — أعد تحميله"))
        }
        if (result == null) {
            // Open-time integrity gate (Nov 2026, doctor's order): a stored
            // copy is trusted by size alone, so a damaged-but-right-sized
            // copy used to reach the reader as "file not in PDF format or
            // corrupted" again and again. A decrypted copy that fails the
            // size or the PDF-header check is purged together with its
            // stored copy, so the next tap cleanly re-downloads instead of
            // reopening the same corruption.
            val expectedSize = item.size ?: 0L
            val badDecrypted = (expectedSize > 0 && tempFile.length() != expectedSize) ||
                (isPdfItem(item) && !hasPdfHeader(tempFile))
            result = if (badDecrypted) {
                tempFile.delete()
                encFile.delete()
                Result.failure(Exception("النسخة المحفوظة تالفة — حُذفت، أعد تحميل الكتاب"))
            } else {
                Result.success(tempFile)
            }
        }
        result!!
    }
}
