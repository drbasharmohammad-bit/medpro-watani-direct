package sy.medpro.watani.data

import java.io.File

/** Plain-file migration, hash verification and the
 * downloaded-state checks of [WataniLibraryRepository], moved
 * verbatim out of the class (D16-B, D16-A TooManyFunctions
 * cure pattern) as same-package extension functions — every
 * call site keeps its receiver shape. [migrateAnyPlainLibraryFile],
 * [expectedHashFormat] and [hashFile] stay private: their only
 * callers live in this file. */
private fun WataniLibraryRepository.migrateAnyPlainLibraryFile(item: LibraryItem): Boolean =
    getLibraryFile(item).let { plainFile ->
        when {
            !plainFile.exists() -> false
            verifyLibraryFile(plainFile, item) != null -> {
                // Never bless a stale/corrupt plain copy: an unverified plain file
                // becomes "downloaded but broken" after migration. Drop it so the
                // user re-downloads a clean copy instead of being stuck.
                plainFile.delete()
                false
            }
            isPdfItem(item) && !hasPdfHeader(plainFile) -> {
                plainFile.delete()
                false
            }
            else -> {
                val encryptedFile = getLibraryEncryptedFile(item)
                sy.medpro.watani.security.ContentEncryption.encryptFile(plainFile, encryptedFile).also {
                    if (it) plainFile.delete()
                }
            }
        }
    }

private fun WataniLibraryRepository.expectedHashFormat(hash: String?): String? {
    if (hash.isNullOrBlank()) return null
    val h = hash.trim().lowercase()
    return when {
        h.matches(Regex("^[a-f0-9]{64}$")) -> "sha256"
        h.matches(Regex("^[a-f0-9]{40}$")) -> "sha1"
        h.matches(Regex("^[a-f0-9]{32}$")) -> "md5"
        else -> null
    }
}

private fun WataniLibraryRepository.hashFile(file: File, algo: String): String {
    val digest = java.security.MessageDigest.getInstance(algo)
    file.inputStream().use { input ->
        val buf = ByteArray(WataniRepository.BUFFER_SIZE_BYTES)
        var read: Int
        while (input.read(buf).also { read = it } != -1) digest.update(buf, 0, read)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Verifies an existing file against library.json. Returns null when verified, otherwise a reason. */
internal fun WataniLibraryRepository.verifyLibraryFile(file: File, item: LibraryItem): String? =
    when {
        !file.exists() -> "الملف غير موجود"
        else -> {
            val expectedSize = item.size ?: 0L
            val algo = expectedHashFormat(item.hash)
            when {
                expectedSize > 0 && file.length() != expectedSize -> "حجم الملف غير مطابق"
                algo != null && !hashFile(file, algo).equals(item.hash!!.trim(), ignoreCase = true) ->
                    "بصمة الملف غير مطابقة"
                else -> null
            }
        }
    }

/** A downloaded book must start with the PDF magic. Gateway/error
 * bytes that happen to match the declared size must never be blessed
 * as a downloaded book — they only surface later as a corrupt open. */

internal fun WataniLibraryRepository.hasPdfHeader(file: File): Boolean {
    if (!file.exists() || file.length() < WataniRepository.PDF_HEADER_LENGTH) return false
    return try {
        val head = ByteArray(WataniRepository.PDF_HEADER_LENGTH)
        java.io.FileInputStream(file).use { it.read(head) == WataniRepository.PDF_HEADER_LENGTH } && head.decodeToString() == "%PDF-"
    } catch (_: Exception) {
        false
    }
}

internal fun WataniLibraryRepository.isPdfItem(item: LibraryItem): Boolean =
    item.fileUrl?.substringBefore('?')?.endsWith(".pdf", ignoreCase = true) == true

fun WataniLibraryRepository.hashVerificationFor(item: LibraryItem): HashVerification {
    if (item.hash.isNullOrBlank()) return HashVerification.SIZE_ONLY
    return if (expectedHashFormat(item.hash) != null) HashVerification.VERIFIED else HashVerification.UNKNOWN_FORMAT
}

fun WataniLibraryRepository.isLibraryItemDownloaded(item: LibraryItem): Boolean =
    when {
        isHlsItem(item) -> isHlsItemDownloaded(item)
        isItemDownloadedAndEncrypted(item) -> true
        // Migration succeeds → returns encrypted state result directly
        migrateAnyPlainLibraryFile(item) -> isItemDownloadedAndEncrypted(item)
        else -> {
            val file = getLibraryFile(item)
            file.exists() && verifyLibraryFile(file, item) == null
        }
    }

fun WataniLibraryRepository.listDownloadedLibraryItems(items: List<LibraryItem>): List<LibraryItem> =
    items.filter { it.fileUrl != null && isLibraryItemDownloaded(it) }
