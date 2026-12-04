package sy.medpro.watani.data

import java.io.File
import java.security.MessageDigest

/** File + fingerprint helpers of [DavidsonStore], moved
 * verbatim to top level (file-length gate): they read no
 * store state — the two constants they share with the
 * store live here as internal top-level constants, still
 * referenced unqualified from the store (same package). */
internal const val MANIFEST_HASH_LENGTH = 16

/** 1.2.70 M4a: sha256File16 chunk size. */
internal const val HASH_CHUNK_BYTES = 64 * 1024

/** Writes [text] atomically: temp sibling, then rename.
 * 1.2.70 D11: a failed rename no longer falls back to writing
 * directly over the live target (the fallback turned the safety
 * mechanism itself into a non-atomic write) — the old file is
 * kept, the temp dropped, and false returned; readers treat the
 * stale copy through the fingerprint check as before. */
internal fun writeAtomic(target: File, text: String): Boolean {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, target.name + ".tmp")
    tmp.writeText(text)
    return if (tmp.renameTo(target)) {
        true
    } else {
        tmp.delete()
        false
    }
}

internal fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/** sha256[:16] of a local file — the content manifest's
 * fingerprint convention.
 *
 * 1.2.70 M4a: the digest is fed in 64KB chunks — the old body
 * read the WHOLE file into memory (`file.readBytes()`) for a
 * 16-char fingerprint, on files that can be whole PDF booklets.
 * The chunked update produces the identical digest. */
internal fun sha256File16(file: File): String? = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(HASH_CHUNK_BYTES)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }.substring(0, MANIFEST_HASH_LENGTH)
}.getOrNull()
