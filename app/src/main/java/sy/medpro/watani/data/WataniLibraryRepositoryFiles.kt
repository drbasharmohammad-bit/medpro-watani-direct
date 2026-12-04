package sy.medpro.watani.data

import java.io.File

/** Library file/subtitle/temp path getters of [WataniLibraryRepository],
 * moved verbatim out of the class (D16-B, D16-A TooManyFunctions
 * cure pattern) as same-package extension functions — every call
 * site keeps its receiver shape. */
/** Plain side-car SRT file for a video, next to its plain file.
 * Paired strictly by the same item (same base name), never by guesswork:
 * the SRT belongs to this item's id/file only. Stored in the app's
 * private filesDir (not external storage) and deleted with the item.
 * LEGACY layout for HLS items (pre-phase-3): new HLS downloads keep
 * the SRT encrypted inside the encrypted tree (see
 * [getLibraryEncryptedSubtitleFile]); this path remains for the
 * non-HLS flow and for migration/deletion of legacy copies. */
fun WataniLibraryRepository.getLibrarySubtitleFile(item: LibraryItem): File {
    val plain = getLibraryFile(item)
    return File(plain.parentFile, "${plain.nameWithoutExtension}.srt")
}

/** Encrypted SRT side-car of an HLS item, inside its encrypted tree:
 * same file name as the legacy plain side-car, but the CONTENT is in
 * [sy.medpro.watani.security.ContentEncryption] format (phase-3 task
 * decision: SRT side-cars are encrypted too, closing the documented
 * U3 gap for HLS items). */
fun WataniLibraryRepository.getLibraryEncryptedSubtitleFile(item: LibraryItem): File =
    File(getLibraryHlsEncDir(item), "${libraryItemSafeName(item)}.srt")

/** Cache temp the encrypted SRT is decrypted into at presentation
 * time only. Name carries the legacy `decrypt_temp_` prefix, so the
 * app-close sweep (TempDecryptedFiles) collects it even after a
 * process kill; [closeLibraryItem] deletes it deterministically. */

internal fun WataniLibraryRepository.getLibrarySubtitleTempFile(item: LibraryItem): File {
    val file = File(context.cacheDir, "decrypt_temp_${libraryItemSafeName(item)}_srt.srt")
    sy.medpro.watani.ui.security.TempDecryptedFiles.track(file)
    return file
}

fun WataniLibraryRepository.getLibrarySubtitleFileIfExists(item: LibraryItem): File? {
    var result: File? = null
    var resolved = false
    if (isHlsItem(item)) {
        val enc = getLibraryEncryptedSubtitleFile(item)
        if (enc.exists()) {
            // Decrypted ONLY when presented to the player (§4.2
            // principle, same as the playlists): a small text file
            // in cacheDir, never a plaintext copy in filesDir.
            result = librarySubtitleDecryptedTemp(enc) { getLibrarySubtitleTempFile(item) }
            resolved = true
        }
    }
    if (!resolved) {
        val f = getLibrarySubtitleFile(item)
        result = if (f.exists()) f else null
    }
    return result
}

fun WataniLibraryRepository.getLibraryHlsMasterFile(item: LibraryItem): File {
    val name = item.fileUrl?.substringAfterLast('/')?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: "master.m3u8"
    return File(getLibraryHlsDir(item), name)
}


fun WataniLibraryRepository.getLibraryHlsEncMasterFile(item: LibraryItem): File {
    val name = item.fileUrl?.substringAfterLast('/')?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: "master.m3u8"
    return File(getLibraryHlsEncDir(item), name)
}

internal fun WataniLibraryRepository.getLibraryTempFile(target: File): File = File(target.parentFile, "${target.name}.part")

internal fun WataniLibraryRepository.isItemDownloadedAndEncrypted(item: LibraryItem): Boolean =
    getLibraryEncryptedFile(item).let { encFile ->
        // Encrypted-aware existence check: length >= 28 (12 IV + 16 tag)
        // and matches plaintext size + 28 when plaintext size is declared.
        // Hash check is not valid for ciphertext (integrity was verified on plaintext before encryption at download).
        val len = encFile.length()
        val expectedSize = item.size ?: 0L
        encFile.exists() && len >= WataniRepository.ENCRYPTED_OVERHEAD_BYTES &&
            (expectedSize <= 0L || len == expectedSize + WataniRepository.ENCRYPTED_OVERHEAD_BYTES)
    }
