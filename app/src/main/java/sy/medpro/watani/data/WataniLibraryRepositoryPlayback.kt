package sy.medpro.watani.data

import java.io.File

/** HLS playback-session temps, the playback-session builder
 * and item close of [WataniLibraryRepository], moved verbatim
 * out of the class (D16-B, D16-A TooManyFunctions cure pattern)
 * as same-package extension functions — every call site keeps
 * its receiver shape. [getHlsSessionTempFile] and
 * [hlsSessionTempFiles] stay private: their only callers live
 * in this file. */
/** Deterministic session temp playlist for [fileName] of [item]. */
private fun WataniLibraryRepository.getHlsSessionTempFile(item: LibraryItem, fileName: String): File {
    val file = sy.medpro.watani.ui.security.TempDecryptedFiles.newTempFile(
        context, "hls_${libraryItemSafeName(item)}_$fileName"
    )
    return file
}

/** Every session temp this item could have produced (master +
* variants listed in its meta). Used by close/delete. */
private fun WataniLibraryRepository.hlsSessionTempFiles(item: LibraryItem): List<File> {
    val names = mutableSetOf<String>()
    names += getLibraryHlsEncMasterFile(item).name
    readHlsMeta(getLibraryHlsEncDir(item))?.keys
        ?.filter { it.endsWith(".m3u8", ignoreCase = true) }
        ?.let { names += it }
    return names.map { getHlsSessionTempFile(item, it) }
}

internal fun WataniLibraryRepository.deleteHlsSessionTemps(item: LibraryItem) {
    for (file in hlsSessionTempFiles(item)) {
        sy.medpro.watani.ui.security.TempDecryptedFiles.delete(file)
    }
}

// ------------------------------------------------------------------
// Phase-3 (§4.2): HLS playback session.
//
// openLibraryItem for an HLS item no longer returns a stored file:
// the three playlists (master + variants, each < a few KB) are
// decrypted IN MEMORY ONLY, rewritten, and written as small temp
// playlists in cacheDir (registered in TempDecryptedFiles, so the
// app-close sweep collects them even after a process kill):
//  - master: variant references become the bare temp file names;
//  - variants: segment references become watani-enc:/// URIs that
//    EncryptedHlsDataSource decrypts in memory while streaming.
// Segments are NEVER written decrypted anywhere. The returned File
// keeps the exact signature/call chain the UI already uses.
// ------------------------------------------------------------------

/** Builds the playback session for an encrypted HLS tree. Returns
 * the temp master playlist file, or null on any failure — including
 * a segment-independent failure here (playlist GCM failure): the
 * caller then purges the tree so the next tap re-downloads, the
 * same open-time integrity behaviour as the book flow. */

internal fun WataniLibraryRepository.buildHlsPlaybackSession(item: LibraryItem): File? {
    val encDir = getLibraryHlsEncDir(item)
    val masterEnc = getLibraryHlsEncMasterFile(item)
    val masterBytes = sy.medpro.watani.security.ContentEncryption
        .decryptFileToBytes(masterEnc)
    var result: File? = null
    if (masterBytes != null) {
        val masterText = String(masterBytes, Charsets.UTF_8)
        deleteHlsSessionTemps(item)
        // Decrypt + rewrite each variant playlist referenced by the master.
        val variantNames = HlsPlaylistRewrite.mediaReferences(masterText)
            .map { HlsPlaylistRewrite.fileNameOf(it) }
            .filter { it.endsWith(".m3u8", ignoreCase = true) }
        val itemKey = libraryItemSafeName(item)
        var variantsOk = true
        for (variantName in variantNames) {
            if (!variantsOk) break
            val variantBytes = sy.medpro.watani.security.ContentEncryption
                .decryptFileToBytes(File(encDir, variantName))
            if (variantBytes == null) {
                variantsOk = false
            } else {
                val rewritten = HlsPlaylistRewrite.rewriteVariant(
                    String(variantBytes, Charsets.UTF_8), itemKey
                )
                val temp = getHlsSessionTempFile(item, variantName)
                variantsOk = runCatching {
                    temp.writeText(rewritten, Charsets.UTF_8)
                }.isSuccess
            }
        }
        if (variantsOk) {
            // A master that itself carries segments (single-playlist tree):
            // rewrite its segment references the same way.
            // 1.2.73-private (offline-video fix): a multi-variant master
            // must reference its variants through watani-enc, not by
            // bare file name — the session variant temps carry a
            // prefix, so the bare name resolves to a missing file.
            val rewrittenMaster = if (variantNames.isEmpty()) {
                HlsPlaylistRewrite.rewriteVariant(masterText, itemKey)
            } else {
                HlsPlaylistRewrite.rewriteMasterForSession(masterText, itemKey)
            }
            val masterTemp = getHlsSessionTempFile(item, masterEnc.name)
            result = try {
                masterTemp.writeText(rewrittenMaster, Charsets.UTF_8)
                masterTemp
            } catch (_: Exception) {
                null
            }
        }
    }
    return result
}

fun WataniLibraryRepository.closeLibraryItem(item: LibraryItem) {
    val tempFile = getDecryptTempFile(item)
    if (tempFile.exists()) tempFile.delete()
    if (isHlsItem(item)) {
        // Phase-3 (§4.2): closing an HLS reader deletes its session
        // playlist temps and the decrypted SRT temp — after close,
        // no plaintext of the item remains anywhere (segments were
        // never written at all).
        deleteHlsSessionTemps(item)
        val srtTemp = getLibrarySubtitleTempFile(item)
        if (srtTemp.exists()) srtTemp.delete()
    }
}
