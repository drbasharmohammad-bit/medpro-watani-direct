package sy.medpro.watani.data

import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import sy.medpro.watani.data.WataniSectionDownloadRepository.StagedSectionDownload

/** §3.1 state bundle for the section body copy (batch 5.1): the six
 * copySectionBodyToTemp parameters above the LongParameterList
 * threshold travel as one value; onProgress stays separate. */
internal data class CopySectionBodyToTempState(
    val resp: okhttp3.Response,
    val path: String,
    val tempFile: File,
    val existingBytes: Long,
    val entry: ManifestFileEntry
)

/** Batch 5.1: the validated head of a section body copy, passed from
 * the check seam to the stream seam. */
internal class CopySectionBodyReady(
    val body: okhttp3.ResponseBody,
    val totalBytes: Long,
    val actualExistingBytes: Long
)

/** Batch 5.1: the pre-pair snapshot the twin-install seam needs for
 * its compensating rollback. */
internal class DownloadSectionPairBackup(
    val subjectTarget: File,
    val subjectBackup: File,
    val hadSubjectFile: Boolean,
    val previousSubjectEntity: DownloadedSectionEntity?
)

/**
 * مجمّع نسبة زوج التحميل (المادة + توأم سنواتها): يحتفظ بآخر
 * كسر حقيقي لكل ملف ويبلّغ النسبة الموزونة بالبايتات عند كل
 * تحديث من أيٍّ منهما. متزامن لأن التجهيزين متوازيان.
 */
internal class PairProgressReporter(
    private val subjectBytes: Long?,
    private val twinBytes: Long?,
    private val onProgress: (Float) -> Unit
) {
    private var subjectFraction: Float = 0f
    private var twinFraction: Float = 0f

    @Synchronized
    fun subject(fraction: Float) {
        subjectFraction = fraction
        report()
    }

    @Synchronized
    fun twin(fraction: Float) {
        twinFraction = fraction
        report()
    }

    private fun report() {
        onProgress(
            pairDownloadFraction(
                subjectFraction, subjectBytes, twinFraction, twinBytes
            )
        )
    }
}

/** Resume safety (1.2.75, pure — unit-tested): a temp file may be
 * resumed ONLY when its sidecar carries a non-blank ETag AND its
 * stored total matches the manifest entry's size. A total of 0 or
 * less means the sidecar never learned one; the ETag alone still
 * validates the resume then. A null entry size (manifest without
 * one) cannot contradict the sidecar, so it passes too. */
internal fun isSectionResumeSafe(meta: AppUpdate.PartMeta?, entrySize: Long?): Boolean =
    meta != null &&
        !meta.etag.isNullOrBlank() &&
        (meta.total <= 0L || entrySize == null || meta.total == entrySize)

/** Resume safety against the manifest entry itself: a real ETag
 * with a matching total, or the synthetic manifest identity
 * (hash + size) written when the server sent no ETag. */
internal fun isSectionResumeSafe(meta: AppUpdate.PartMeta?, entry: ManifestFileEntry): Boolean {
    if (meta == null || meta.etag.isNullOrBlank()) return false
    val totalOk = meta.total <= 0L || entry.size == null || meta.total == entry.size
    if (!totalOk) return false
    return if (isSyntheticResumeIdentity(meta.etag)) {
        meta.etag == sectionResumeIdentity(entry)
    } else {
        true
    }
}

/** Batch 5.1 extraction child of executeSectionFetch: the resume
 * sidecar checks, the ranged request and the 416 restart. Returns
 * the live response plus the bytes already on disk. */
internal fun WataniRepository.executeSectionFetchHeader(
    path: String,
    entry: ManifestFileEntry,
    tempFile: File,
    baseRequest: okhttp3.Request
): Pair<okhttp3.Response, Long> {
    // D6: the resume is no longer blind. The temp's sidecar
    // (path + ETag + total, AppUpdate.PartMeta pattern) must
    // belong to THIS path, and the ETag goes back as If-Range
    // so a re-published file cannot be spliced onto the old
    // partial's tail. An orphaned sidecar (no temp) is dropped.
    val metaFile = SectionResumeMeta.fileFor(tempFile)
    var meta = if (tempFile.exists()) SectionResumeMeta.read(metaFile) else null
    if (!tempFile.exists()) SectionResumeMeta.delete(metaFile)
    var existingBytes = if (tempFile.exists()) tempFile.length() else 0L
    if (meta != null && meta.url != path) {
        tempFile.delete()
        SectionResumeMeta.delete(metaFile)
        meta = null
        existingBytes = 0L
    }
    // D6 (hardened, 1.2.75): a resume is safe only when the
    // sidecar carries a non-blank ETag AND its stored total
    // matches the manifest entry's size. Otherwise the temp
    // may belong to a republished file — discard it and start
    // from zero instead of splicing blindly.
    val resumable = isSectionResumeSafe(meta, entry)
    if (!resumable && tempFile.exists()) {
        tempFile.delete()
        SectionResumeMeta.delete(metaFile)
        meta = null
        existingBytes = 0L
    }
    val requestBuilder = baseRequest.newBuilder()
    if (existingBytes > 0) {
        requestBuilder.header("Range", "bytes=$existingBytes-")
        if (!meta?.etag.isNullOrBlank() && !isSyntheticResumeIdentity(meta!!.etag)) {
            requestBuilder.header("If-Range", meta!!.etag)
        }
    }
    // D9b: section downloads run on the no-call-cap DOWNLOAD
    // profile (see sectionDownloadClient) — never on [client].
    var resp = sectionDownloadClient.newCall(requestBuilder.build()).execute()
    if (resp.code == WataniRepository.HTTP_RANGE_NOT_SATISFIABLE) {
        if (tempFile.exists()) tempFile.delete()
        SectionResumeMeta.delete(metaFile)
        resp.close()
        resp = sectionDownloadClient.newCall(baseRequest).execute()
        existingBytes = 0L
    }
    return resp to existingBytes
}

/** Batch 5.1 extraction child of executeSectionFetch: the auth and
 * status classification of the response, then the body copy.
 *
 * [isTestHostFetch] (1.2.73-private): a request built by
 * testContentRequest for the test content host. Its 401/403 is a
 * plain fetch failure, never an activation loss — the test host
 * carries no activation state, so the gatewayAuthFailure branch
 * below must not run for it.
 */
internal fun WataniRepository.executeSectionFetchException(
    resp: okhttp3.Response,
    path: String,
    state: CopySectionBodyToTempState,
    onProgress: (Float) -> Unit,
    isTestHostFetch: Boolean = false
): Result<Unit> = resp.use {
    when {
        // M3: no generic HTTP message, no cached fallback —
        // activation is lost (cleared + wiped + prompt event).
        // 1.2.47: that semantics belongs to requests that
        // carried an ACTIVATION token. A free-bank download
        // by a student with no activation token carried a
        // Firebase ID token instead — its 401/403 means the
        // sign-in session needs a refresh, never an
        // activation loss (no wipe, no revocation prompt).
        resp.code == WataniRepository.HTTP_UNAUTHORIZED || resp.code == WataniRepository.HTTP_FORBIDDEN ->
            if (isTestHostFetch) {
                Result.failure(
                    Exception("فشل التحميل من مضيف الاختبار — تحقق من الاتصال وحاول مجددًا.")
                )
            } else if (WorkerActivationApi.requiresActivation(context, path) ||
                WorkerActivationApi.isActivated(context)
            ) {
                // No wipe here: executeSectionFetch first forces
                // one token renewal and retries; only a proven
                // revocation from that renewal wipes anything.
                Result.failure(
                    Exception("تعذّر التحقق من التفعيل الآن — تحقق من الاتصال وحاول مجددًا.")
                )
            } else {
                Result.failure(
                    Exception("انتهت جلسة تسجيل الدخول — أعد تسجيل الدخول ثم حاول مجددًا.")
                )
            }
        !resp.isSuccessful && resp.code != WataniRepository.HTTP_PARTIAL_CONTENT -> Result.failure(
            httpDownloadException(
                resp.code,
                resp.header("Retry-After"),
                "فشل التحميل (${resp.code}) — تأكد من اتصال الإنترنت أو صحة الرابط."
            )
        )
        else -> copySectionBodyToTemp(state, onProgress)
    }
}

/** Batch 5.1 extraction child of copySectionBodyToTemp: the resume
 * validation head. Returns the failure, or the ready-to-copy body. */
internal fun WataniRepository.copySectionBodyToTempException(
    state: CopySectionBodyToTempState
): Pair<Result<Unit>?, CopySectionBodyReady?> {
    val resp = state.resp
    val tempFile = state.tempFile
    val existingBytes = state.existingBytes
    val entry = state.entry
    // A1: Resume safety - if server answered HTTP 200 instead of 206 with full body, discard partial temp file
    val isPartial = (resp.code == WataniRepository.HTTP_PARTIAL_CONTENT)
    // D6: a 206 may be appended ONLY when its Content-Range
    // starts exactly at the offset we asked for. A mismatched
    // partial response is rejected (temp + sidecar dropped);
    // the retry layer then restarts the section cleanly
    // instead of splicing two different files together.
    var failure: Result<Unit>? = null
    var ready: CopySectionBodyReady? = null
    if (isPartial && RangeResumePolicy.decideAppend(
            resp.code,
            RangeResumePolicy.parseContentRangeStart(resp.header("Content-Range")),
            existingBytes
        ) != RangeResumePolicy.AppendDecision.APPEND
    ) {
        if (tempFile.exists()) tempFile.delete()
        SectionResumeMeta.delete(SectionResumeMeta.fileFor(tempFile))
        failure = Result.failure(
            Exception("استجابة استئناف غير مطابقة لموضع التحميل — يعاد التحميل من البداية.")
        )
    }
    if (failure == null) {
        val actualExistingBytes = if (isPartial) existingBytes else {
            if (tempFile.exists()) tempFile.delete()
            0L
        }
        val body = resp.body
        if (body == null) {
            failure = Result.failure(Exception("استجابة فارغة من الخادم."))
        } else {
            val contentLength = body.contentLength()
            // أرقام حقيقية: مقام مجهول = -1 ولا نسبة تُعرض،
            // لا مقام وهمي 1 يقفز بالعداد إلى 100٪ فوراً.
            val totalBytes = if (contentLength > 0) {
                contentLength + actualExistingBytes
            } else {
                entry.size ?: -1L
            }
            ready = CopySectionBodyReady(body, totalBytes, actualExistingBytes)
        }
    }
    return failure to ready
}

/** Batch 5.1 extraction child of copySectionBodyToTemp: the stream
 * copy into the temp file and the resume sidecar write. */
internal fun WataniRepository.copySectionBodyToTempFileOutputStream(
    state: CopySectionBodyToTempState,
    ready: CopySectionBodyReady,
    onProgress: (Float) -> Unit
): Result<Unit> {
    val resp = state.resp
    val path = state.path
    val tempFile = state.tempFile
    val entry = state.entry
    val body = ready.body
    val totalBytes = ready.totalBytes
    val actualExistingBytes = ready.actualExistingBytes
    // Sidecar BEFORE the first body byte: an interruption
    // mid-body now leaves a resumable partial with its identity
    // (real ETag, else the synthetic manifest hash+size), so
    // the next attempt resumes by Range instead of deleting
    // the temp and restarting from zero.
    val total = RangeResumePolicy.parseContentRangeTotal(resp.header("Content-Range"))
        .takeIf { it > 0 } ?: entry.size ?: totalBytes
    val previousEtag = SectionResumeMeta.read(SectionResumeMeta.fileFor(tempFile))?.etag
    val etag = resp.header("ETag")?.takeIf { it.isNotBlank() }
        ?: previousEtag?.takeIf { it.isNotBlank() && !isSyntheticResumeIdentity(it) }
        ?: sectionResumeIdentity(entry)
        ?: ""
    SectionResumeMeta.write(
        SectionResumeMeta.fileFor(tempFile),
        AppUpdate.PartMeta(path, etag, total)
    )
    var bytesCopied = actualExistingBytes
    body.byteStream().use { inputStream ->
        java.io.FileOutputStream(tempFile, actualExistingBytes > 0).use { outputStream ->
            val buffer = ByteArray(WataniRepository.BUFFER_SIZE_BYTES)
            var read: Int
            while (inputStream.read(buffer).also { read = it } != -1) {
                outputStream.write(buffer, 0, read)
                bytesCopied += read
                if (totalBytes > 0L) {
                    onProgress(downloadFraction(bytesCopied, totalBytes))
                }
            }
            outputStream.flush()
        }
    }
    // Short-read check: fewer bytes than promised keeps the
    // partial + sidecar for a resumed retry; more bytes than
    // the manifest size is proven wrong and is discarded.
    if (totalBytes > 0L && bytesCopied < totalBytes) {
        return Result.failure(
            Exception("انقطع التحميل قبل اكتماله — سيُستأنف من حيث توقف.")
        )
    }
    if (entry.size != null && bytesCopied > entry.size) {
        tempFile.delete()
        SectionResumeMeta.delete(SectionResumeMeta.fileFor(tempFile))
        return Result.failure(Exception("وصل ملف بحجم غير متوقع — يعاد التحميل."))
    }
    return Result.success(Unit)
}

/** Batch 5.1 extraction child of downloadSectionPair: the free-space
 * gate and the concurrent staging of both files. */
internal suspend fun WataniRepository.downloadSectionPairException(
    path: String,
    entry: ManifestFileEntry,
    twinPath: String,
    twinEntry: ManifestFileEntry,
    onProgress: (Float) -> Unit
): Result<Pair<StagedSectionDownload, StagedSectionDownload>> {
    // 1.2.70 M8: the pair gate covers BOTH files' sizes.
    return if (!DiskSpace.hasRoomFor(context.filesDir, (entry.size ?: 0L) + (twinEntry.size ?: 0L))) {
        Result.failure(Exception(DiskSpace.INSUFFICIENT_MESSAGE))
    } else {
        // The pair's temp files (the staging discipline of
        // stageSectionDownload): any failure BEFORE the installs
        // deletes both, so no half-staged pair ever survives.
        val subjectFile = getSectionFile(path)
        val subjectTemp = File(subjectFile.parentFile, "${subjectFile.name}.tmp")
        val twinFile = getSectionFile(twinPath)
        val twinTemp = File(twinFile.parentFile, "${twinFile.name}.tmp")
        // Bounded parallelism (1.2.48, performance item 9): the two
        // stagings are independent network fetches, so they now run
        // concurrently instead of one after the other. The atomic
        // install below is untouched — both files are still written
        // and registered only after BOTH verifications pass, and any
        // staging failure deletes every temp of the pair.
        // أرقام حقيقية: نسبة الزوج موزونة ببايتات كل ملف
        // الحقيقية، لا نصفاً ونصفاً بصرف النظر عن الحجم،
        // ومحصورة بسقف 99٪ حتى يثبت الملفان معاً.
        val pairProgress = PairProgressReporter(entry.size, twinEntry.size, onProgress)
        val stagedResults = coroutineScope {
            val subjectDeferred = async {
                stageSectionDownload(path, entry) { p -> pairProgress.subject(p) }
            }
            val twinDeferred = async {
                stageSectionDownload(twinPath, twinEntry) { p -> pairProgress.twin(p) }
            }
            subjectDeferred.await() to twinDeferred.await()
        }
        val subjectError = stagedResults.first.exceptionOrNull()
        val twinError = stagedResults.second.exceptionOrNull()
        when {
            subjectError != null -> {
                // Keep both partials + sidecars: pause, cancel
                // and network drops resume by Range, never
                // restart the pair from zero.
                Result.failure(subjectError)
            }
            twinError != null -> {
                Result.failure(twinError)
            }
            else -> Result.success(stagedResults.first.getOrThrow() to stagedResults.second.getOrThrow())
        }
    }
}

/** Batch 5.1 extraction child of downloadSectionPair: the pre-install
 * snapshot of the current subject file and the subject install. */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// backup-copy catch is the S14/T24 host-class family cover, lost when this
// function left the class; the failure aborts the pair install before any
// state changes, deletes both staged temps, and surfaces as a visible
// Result.failure carrying the original exception as its cause.
@Suppress("TooGenericExceptionCaught")
internal fun WataniRepository.downloadSectionPairFile(
    stagedSubject: StagedSectionDownload,
    stagedTwin: StagedSectionDownload,
    path: String
): Pair<Result<Int>?, DownloadSectionPairBackup?> {
    // 1.2.70 D9a: compensating rollback for the install step.
    // Staging is pair-atomic, but the installs are sequential —
    // if the TWIN's install failed after the subject's had
    // landed, the registry held a NEW subject beside an OLD
    // twin: exactly the version skew this function exists to
    // prevent. Before the subject install, its current on-disk
    // file is snapshotted (a streamed copy — the file is final
    // ciphertext, so a raw copy restores it byte for byte) and
    // its registry entity remembered; a twin failure restores
    // both and re-registers the previous entity (or unregisters
    // a subject that was never there before).
    val subjectTarget = getSectionFile(path)
    val subjectBackup = File(subjectTarget.parentFile, "${subjectTarget.name}.pairbak")
    val hadSubjectFile = subjectTarget.exists()
    val previousSubjectEntity = downloadedSectionsState.value
        .firstOrNull { it.sectionPath == path }
    var failure: Result<Int>? = null
    if (hadSubjectFile) {
        try {
                subjectTarget.copyTo(subjectBackup, overwrite = true)
        } catch (e: Exception) {
                stagedSubject.tempFile.delete()
                stagedTwin.tempFile.delete()
            failure = Result.failure(
                    Exception("تعذر تجهيز نسخة احتياطية للقسم الحالي — أعد المحاولة.", e)
                )
        }
    }
    var backup: DownloadSectionPairBackup? = null
    if (failure == null) {
        val installed = installStagedSectionDownload(stagedSubject)
        if (installed.isFailure) {
            subjectBackup.delete()
            stagedTwin.tempFile.delete()
            failure = installed
        } else {
            backup = DownloadSectionPairBackup(subjectTarget, subjectBackup, hadSubjectFile, previousSubjectEntity)
        }
    }
    return failure to backup
}

/** Batch 5.1 extraction child of downloadSectionPair: the twin
 * install and, on its failure, the compensating rollback. */
internal fun WataniRepository.downloadSectionPairContent(
    stagedTwin: StagedSectionDownload,
    path: String,
    backup: DownloadSectionPairBackup
): Result<Int> {
    val subjectTarget = backup.subjectTarget
    val subjectBackup = backup.subjectBackup
    val hadSubjectFile = backup.hadSubjectFile
    val previousSubjectEntity = backup.previousSubjectEntity
    val twinInstalled = installStagedSectionDownload(stagedTwin)
    if (twinInstalled.isFailure) {
        // Roll the subject back to its pre-pair state.
        if (hadSubjectFile) {
            try {
                subjectBackup.copyTo(subjectTarget, overwrite = true)
            } catch (_: Exception) {
                // Best effort: a failed restore still unregisters
                // below, so the pair never presents as current.
            }
        } else {
            subjectTarget.delete()
        }
        if (previousSubjectEntity != null) {
            saveDownloadedSection(previousSubjectEntity)
        } else {
            // Remove + republish under the registry lock, like
            // every other registry mutation.
            manifestStore.removeDownloadedSection(path)
            subjectEnvelopeCache.evict(path)
            yearsEnvelopeCache.evict(path)
        }
        subjectBackup.delete()
        return twinInstalled
    }
    subjectBackup.delete()
    return twinInstalled
}
