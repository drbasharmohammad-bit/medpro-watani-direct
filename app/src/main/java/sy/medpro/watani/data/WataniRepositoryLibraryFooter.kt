package sy.medpro.watani.data

import java.io.File

/** Batch 5.1 detekt cure, extraction child of
 * downloadLibraryItemBody: the install phase after a whole
 * response landed. Returns the finished result (or null) and
 * whether the attempt loop should retry. */
internal fun WataniLibraryRepository.downloadLibraryItemFooterResult(
    item: LibraryItem,
    plainTarget: File,
    plainTemp: File,
    attempt: Int,
    onProgress: (Float) -> Unit
): Pair<LibraryDownloadResult?, Boolean> {
    val footerResult = downloadLibraryItemFooter(item, plainTarget, plainTemp, attempt, onProgress)
    return if (footerResult == null) {
        null to true
    } else {
        footerResult to false
    }
}

/** Batch 5.1 detekt cure, extraction child of
 * downloadLibraryItemFooter: the verify and PDF-header checks.
 * Returns the finished result (or null) and whether the
 * attempt loop should retry. */
internal fun WataniLibraryRepository.downloadLibraryItemFooterChecks(
    item: LibraryItem,
    plainTarget: File,
    attempt: Int
): Pair<LibraryDownloadResult?, Boolean> {
    var result: LibraryDownloadResult? = null
    var retry = false
    val reason = verifyLibraryFile(plainTarget, item)
    if (reason != null) {
        plainTarget.delete()
        if (attempt < 2) retry = true
        else result = LibraryDownloadResult.fail("الملف تالف ($reason) — أعد المحاولة")
    }
    if (!retry && result == null) {
        if (isPdfItem(item) && !hasPdfHeader(plainTarget)) {
            plainTarget.delete()
            if (attempt < 2) retry = true
            else result = LibraryDownloadResult.fail("الملف المحمّل ليس PDF سليمًا — أعد المحاولة")
        }
    }
    return result to retry
}

/** Batch 5.1 detekt cure, extraction child of
 * downloadLibraryItemFooter: the encryption of the installed
 * file into its encrypted home. */
internal fun WataniLibraryRepository.downloadLibraryItemFooterEncrypt(
    item: LibraryItem,
    plainTarget: File,
    onProgress: (Float) -> Unit
): LibraryDownloadResult {
    onProgress(WataniRepository.PROGRESS_TAIL_START)
    val encFile = getLibraryEncryptedFile(item)
    return if (!sy.medpro.watani.security.ContentEncryption.encryptFile(plainTarget, encFile) { p ->
            onProgress(WataniRepository.PROGRESS_TAIL_START + p * WataniRepository.PROGRESS_TAIL_SPAN)
        }) {
        plainTarget.delete()
        encFile.delete()
        LibraryDownloadResult.fail("فشل تشفير الملف")
    } else {
        plainTarget.delete()
        // Side-car SRT travels with the video; its failure never
        // fails the video download (see downloadLibrarySubtitle).
        downloadLibrarySubtitle(item)
        onProgress(1f)
        LibraryDownloadResult.ok(encFile)
    }
}

/** Batch 5.1 detekt cure, extraction child of
 * getLibrarySubtitleFileIfExists: decrypt the stored SRT and
 * write it into its presentation temp. Returns the temp, or
 * null when decryption or the write failed. */
internal fun WataniLibraryRepository.librarySubtitleDecryptedTemp(
    enc: File,
    tempFileFor: () -> File
): File? {
    val bytes = sy.medpro.watani.security.ContentEncryption
        .decryptFileToBytes(enc)
    return if (bytes == null) {
        null
    } else {
        val temp = tempFileFor()
        try {
            temp.writeBytes(bytes)
            temp
        } catch (_: Exception) {
            null
        }
    }
}
