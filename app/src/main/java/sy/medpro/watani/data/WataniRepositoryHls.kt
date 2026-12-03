package sy.medpro.watani.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Batch 5.1: the outcome of the pre-fetch phase of
 * downloadAuscultationClip — a finished result when the clip
 * is already whole or the fetch failed, plus the working
 * files the install phase needs. */
internal class AuscultationClipFetch(
    val finished: Result<File>?,
    val targetFile: File,
    val tempFile: File,
    val expectedSize: Long
)

/** Batch 5.1 extraction child of migratePlainHlsTree: the head
 * guards. Returns the finished verdict, or null when the tree
 * still needs the migration pass. */
internal fun WataniRepository.migratePlainHlsTreeFile(item: LibraryItem): Boolean? {
    val plainDir = getLibraryHlsDir(item)
    val plainSrt = getLibrarySubtitleFile(item)
    val expected = item.size ?: 0L
    return when {
        !isHlsItem(item) -> false
        isHlsEncTreeValid(item) -> {
            // Already migrated earlier; drop any plain leftover.
            if (plainDir.exists()) plainDir.deleteRecursively()
            if (plainSrt.exists()) plainSrt.delete()
            true
        }
        !plainDir.exists() || !getLibraryHlsMasterFile(item).exists() -> false
        expected > 0 && hlsDirTotalBytes(plainDir) != expected -> {
            // Incomplete/corrupt legacy tree: §4.4 — invalidate, do not bless.
            plainDir.deleteRecursively()
            if (plainSrt.exists()) plainSrt.delete()
            false
        }
        else -> null
    }
}

/** Batch 5.1 extraction child of migratePlainHlsTree: the
 * encryption pass over the plain tree. */
internal fun WataniRepository.migratePlainHlsTreeFile2(item: LibraryItem): Boolean {
    val plainDir = getLibraryHlsDir(item)
    val plainSrt = getLibrarySubtitleFile(item)
    val encDir = getLibraryHlsEncDir(item)
    val tmpDir = File(encDir.parentFile, encDir.name + ".migtmp")
    fun failMigration(): Boolean {
        tmpDir.deleteRecursively()
        encDir.deleteRecursively()
        plainDir.deleteRecursively()
        if (plainSrt.exists()) plainSrt.delete()
        return false
    }
    var result: Boolean? = null
    try {
            if (tmpDir.exists()) tmpDir.deleteRecursively()
            tmpDir.mkdirs()
            val meta = mutableMapOf<String, Long>()
            val plainFiles = plainDir.walkTopDown().filter { it.isFile }.toList()
        for (plainFile in plainFiles) {
            val target = File(tmpDir, plainFile.name)
            if (result == null &&
                !sy.medpro.watani.security.ContentEncryption
                    .encryptFile(context, plainFile, target)
            ) {
                result = failMigration()
            } else if (result == null) {
                meta[plainFile.name] = plainFile.length()
            }
        }
        if (result == null && plainSrt.exists()) {
            val srtTarget = File(tmpDir, plainSrt.name)
            if (!sy.medpro.watani.security.ContentEncryption
                    .encryptFile(context, plainSrt, srtTarget)
            ) result = failMigration()
        }
        if (result == null && !writeHlsMeta(tmpDir, meta)) result = failMigration()
        if (result == null && encDir.exists()) encDir.deleteRecursively()
        if (result == null && !tmpDir.renameTo(encDir)) result = failMigration()
    } catch (_: Exception) {
        if (result == null) result = failMigration()
    }
    if (result == null) {
        plainDir.deleteRecursively()
        if (plainSrt.exists()) plainSrt.delete()
        result = isHlsEncTreeValid(item)
    }
    return result!!
}

/** Batch 5.1 extraction child of downloadLibrarySubtitle: the
 * HLS branch (the SRT lands encrypted inside the tree). */
internal fun WataniRepository.downloadLibrarySubtitleFile(
    item: LibraryItem,
    request: okhttp3.Request
) {
    // Phase-3: an HLS item's SRT is stored ENCRYPTED inside
    // its encrypted tree. It is fetched to a transient temp,
    // encrypted into place, and the temp is deleted — no
    // plaintext SRT persists in filesDir.
    val target = getLibraryEncryptedSubtitleFile(item)
    target.parentFile?.mkdirs()
    val tmp = java.io.File(target.parentFile, "${target.name}.tmp")
    client.newCall(request).execute().use { resp ->
        if (!resp.isSuccessful) return
        val body = resp.body ?: return
        body.byteStream().use { input ->
            java.io.FileOutputStream(tmp).use { output -> input.copyTo(output) }
        }
        sy.medpro.watani.security.ContentEncryption
            .encryptFile(context, tmp, target)
        tmp.delete()
    }
}

/** Batch 5.1 extraction child of downloadLibrarySubtitle: the
 * plain branch (temp write, then rename into place). */
internal fun WataniRepository.downloadLibrarySubtitleFile2(
    item: LibraryItem,
    request: okhttp3.Request
) {
    val target = getLibrarySubtitleFile(item)
    // Detector fix (b9): write to a temp file and rename — a
    // direct write interrupted mid-stream left a partial SRT
    // that later counted as "existing".
    val tmp = java.io.File(target.parentFile, "${target.name}.tmp")
    client.newCall(request).execute().use { resp ->
        if (!resp.isSuccessful) return
        val body = resp.body ?: return
        body.byteStream().use { input ->
            java.io.FileOutputStream(tmp).use { output -> input.copyTo(output) }
        }
        tmp.renameTo(target)
    }
}

/** Batch 5.1 extraction child of downloadAuscultationClip: the
 * local-hit check and the resumable fetch. */
internal suspend fun WataniRepository.downloadAuscultationClipFile(
    fileName: String,
    expectedSize: Long,
    onProgress: (Float) -> Unit
): AuscultationClipFetch {
    val targetFile = getAuscultationClipFile(fileName)
    val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
    var finished: Result<File>? = null
    if (isCompleteLocalFile(targetFile, expectedSize)) {
        finished = Result.success(targetFile)
    }
    if (finished == null) {
        val fileUrl = "${WataniApi.BASE_URL}$fileName"
        // 1.2.72 D4: the clip fetch rides the unified resumable
        // path (was: a single hand-rolled attempt whose every
        // failure path deleted the temp, so a drop at 90% meant
        // restarting the clip from zero). Bounded retries, Range
        // resume from the kept partial, and a temp that already
        // holds the whole clip installs with no refetch. The
        // partial is KEPT on failure — only the size verification
        // below may delete it (the fetchToTempResumable contract).
        // The 1.2.70 D3 rule is untouched: the working target copy
        // is never deleted by a failed update; it is replaced
        // only after the new temp is complete and size-verified.
        val fetched = fetchToTempResumable(
            requestFor = { okhttp3.Request.Builder().url(fileUrl).build() },
            tempFile = tempFile,
            expectedSize = expectedSize,
            onProgress = onProgress
        )
        if (fetched.isFailure) {
            finished = Result.failure(
                Exception(
                    "تعذر تحميل الصوت — تحقق من الاتصال وحاول مجددًا.",
                    fetched.exceptionOrNull()
                )
            )
        }
    }
    return AuscultationClipFetch(finished, targetFile, tempFile, expectedSize)
}

/** Batch 5.1 extraction child of downloadAuscultationClip: the
 * size verification and the install. */
internal fun WataniRepository.downloadAuscultationClipException(
    fetch: AuscultationClipFetch
): Result<File> {
    val targetFile = fetch.targetFile
    val tempFile = fetch.tempFile
    val expectedSize = fetch.expectedSize
    var result: Result<File>? = null
    if (expectedSize > 0 && tempFile.length() != expectedSize) {
        // Verification failure: the partial can never become
        // valid — this is the one case that deletes it.
        if (tempFile.exists()) tempFile.delete()
        result = Result.failure(Exception("حجم الملف غير مطابق للمتوقع"))
    }
    if (result == null) {
        if (tempFile.exists()) {
            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)
        }
        result = Result.success(targetFile)
    }
    return result!!
}

/** Batch 5.1 extraction child of findQuestionsByIds: the wanted
 * set and the question index. Returns null when nothing is
 * wanted. */
internal suspend fun WataniRepository.findQuestionsByIdsHeader(
    qids: Collection<String>
): Pair<List<String>, Map<String, String>>? {
    val wanted = qids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return if (wanted.isEmpty()) null else wanted to questionIndex()
}

/** Batch 5.1 extraction child of findQuestionsByIds: the envelope
 * scan (runs on IO like the parent did). */
internal suspend fun WataniRepository.findQuestionsByIdsBody(
    head: Pair<List<String>, Map<String, String>>
): Map<String, Pair<QuestionDto, String>> = withContext(Dispatchers.IO) {
    val (wanted, index) = head
    val result = mutableMapOf<String, Pair<QuestionDto, String>>()
    val byPath = wanted.groupBy { index[it] }
    for ((path, ids) in byPath) {
        val envelope = if (path != null) getSubjectEnvelope(path) else null
        if (envelope != null) {
            val idSet = ids.toSet()
            for (topic in envelope.topics.orEmpty()) {
                for (q in topic.questions.orEmpty()) {
                    val id = q.id?.trim()
                    if (id != null && id in idSet && id !in result) {
                        result[id] = q to (topic.name ?: envelope.subjectName ?: "")
                    }
                }
            }
            for (session in envelope.sessions.orEmpty()) {
                for (q in session.questions.orEmpty()) {
                    val id = q.id?.trim()
                    if (id != null && id in idSet && id !in result) {
                        result[id] = q to (session.name ?: envelope.subjectName ?: "")
                    }
                }
            }
        }
    }
    result
}

/** Batch 5.1 extraction child of downloadHlsItem: the fresh tree
 * download (the temp tree carries the resume record). */
internal suspend fun WataniRepository.downloadHlsItemDownload(
    item: LibraryItem,
    url: String,
    onProgress: (Float) -> Unit
): LibraryDownloadResult {
    val encDir = getLibraryHlsEncDir(item)
    if (encDir.exists()) encDir.deleteRecursively()
    // NOTE: the temp tree is deliberately NOT deleted here —
    // it carries the resume record across attempts (the
    // downloader itself wipes it only on a terminal failure
    // or when its record belongs to another item version).
    val tmpDir = File(encDir.parentFile, encDir.name + ".dltmp")
    val downloader = HlsTreeDownloader(
        fetchText = { targetUrl -> hlsFetchText(targetUrl) },
        fetchSegment = { targetUrl, partFile ->
            hlsFetchSegment(targetUrl, partFile)
        },
        encryptFile = { plain, target ->
            sy.medpro.watani.security.ContentEncryption
                .encryptFile(context, plain, target)
        },
        encryptBytes = { bytes, target ->
            sy.medpro.watani.security.ContentEncryption
                .encryptBytesToFile(bytes, target)
        },
        sleepMs = { ms -> Thread.sleep(ms) }
    )
    val result = downloader.download(tmpDir, url, item.size ?: 0L, onProgress)
    return when (result) {
        is HlsTreeDownloader.Result.Done -> {
            if (!writeHlsMeta(tmpDir, result.meta)) {
                LibraryDownloadResult.fail("تعذر حفظ ملف المكتبة على الجهاز")
            } else if (!tmpDir.renameTo(encDir)) {
                LibraryDownloadResult.fail("تعذر حفظ الملف على الجهاز")
            } else {
                downloadLibrarySubtitle(item)
                onProgress(1f)
                LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
            }
        }
        is HlsTreeDownloader.Result.Failed ->
            LibraryDownloadResult.fail(result.message)
    }
}
