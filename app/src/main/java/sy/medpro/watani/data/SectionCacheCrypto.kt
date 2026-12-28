@file:Suppress("CyclomaticComplexMethod", "ComplexCondition", "ReturnCount", "MagicNumber") // 1.2.110 streaming decrypt
package sy.medpro.watani.data

import android.content.Context
import sy.medpro.watani.security.ContentEncryption
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Phase-2 hardening (Nov 2026): THE central read/write point for
 * `filesDir/sections_cache` files.
 *
 * At rest, every section file is AES-GCM ciphertext written by
 * [ContentEncryption] (Android Keystore key `watani_content_key` — the
 * same key and byte format as the library's encrypted files). The file
 * NAMES are unchanged, so the downloaded-sections registry, the
 * restricted-wipe inventory and every existing path computation keep
 * working; only the bytes on disk change. After a section is downloaded
 * and read through this store, no plaintext question JSON remains
 * anywhere inside sections_cache.
 *
 * Verification order is preserved from the pre-hardening flow:
 * [WataniRepository.downloadSection] verifies size/hash/count on the
 * downloaded PLAINTEXT bytes first and only then calls [writeBytes] —
 * ciphertext is never verified, plaintext is never persisted.
 *
 * Legacy migration (chosen over invalidation, so already-downloaded
 * sections keep working offline after the update): on read, if GCM
 * decryption fails, the file is tried as legacy plaintext. A file that
 * parses as JSON text (starts with '{' or '[') is re-saved encrypted
 * on the spot and its plaintext is returned; anything else is treated
 * as corrupt and returns null (the section then re-downloads).
 *
 * Audit bound (21 Nov 2026, SEC-S8): legacy acceptance used to be
 * PERMANENT — any plaintext JSON planted in the cache directory at
 * any future time was silently adopted and re-encrypted, so the
 * store had no tamper evidence at all. Acceptance is now bounded by
 * a persisted cutoff: the first time this store runs on an install
 * it records [legacyCutoffMs]; only files last modified at or before
 * that moment can be legacy (they predate the encrypted store on
 * this device). A plaintext file appearing later is rejected as
 * corrupt and re-downloaded. (An attacker who can write into
 * filesDir AND forge mtimes is outside this layer's threat model;
 * the bound removes the silent, indefinite acceptance.)
 */
object SectionCacheCrypto {

    /** Encrypts verified plaintext [bytes] into [file] (atomic). */
    fun writeBytes(file: File, bytes: ByteArray): Boolean {
        file.parentFile?.mkdirs()
        return ContentEncryption.encryptBytesToFile(bytes, file)
    }

    /** Encrypts a verified plaintext FILE into [file] with the
     * streaming GCM path (ContentEncryption.encryptFile) — the
     * plaintext is never loaded into memory (1.2.70 D5). */
    fun writeFile(file: File, plainFile: File): Boolean {
        file.parentFile?.mkdirs()
        return ContentEncryption.encryptFile(plainFile, file)
    }

    /** Encrypts verified plaintext [text] into [file] (atomic). */
    fun writeText(file: File, text: String): Boolean =
        writeBytes(file, text.toByteArray(Charsets.UTF_8))

    private const val PREFS_NAME = "section_cache_crypto"
    private const val KEY_LEGACY_CUTOFF = "legacy_cutoff_ms"

    /** The persisted legacy cutoff for this install (see class docs):
     * set once, the first time the store runs, and never moved. */
    fun legacyCutoffMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getLong(KEY_LEGACY_CUTOFF, 0L)
        if (existing > 0L) return existing
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LEGACY_CUTOFF, now).apply()
        return now
    }

    /** Pure decision (unit-testable): may [fileLastModifiedMs] still be
     * a legacy plaintext file under [cutoffMs]? Unknown mtimes (0)
     * count as legacy — the conservative direction for real users. */
    fun isLegacyWindowOpen(fileLastModifiedMs: Long, cutoffMs: Long): Boolean =
        fileLastModifiedMs <= cutoffMs

    /**
     * The single section-read path: decrypts [file], migrating a legacy
     * plaintext JSON file to encrypted form on first read. Returns null
     * when the file is missing, undecryptable and not legacy JSON.
     */
    /** 1.2.70 M4b: ciphertext size above which a section read takes
     * the STREAMING path (decrypt to a temp plaintext file with the
     * existing ContentEncryption.decryptFile, then parse/read from
     * that file) instead of holding the whole ciphertext + plaintext
     * + String in memory at once. The on-disk format is byte-for-byte
     * the current one — only the read path changes. */
    const val STREAM_READ_THRESHOLD_BYTES = 4L * 1024 * 1024

    fun readText(context: Context, file: File): String? {
        if (!file.exists()) return null
        // 1.2.110 OOM fix: never load ciphertext + plaintext bytes +
        // String together, and never readText() a legacy file whole
        // (the confirmed 1.2.109 OutOfMemoryError in readLegacyText).
        // Decrypt streams to a temp file; text is then read in
        // chunks. Callers parsing JSON should prefer
        // [withDecryptedStream] so no whole-file String exists at all.
        return try {
            withDecryptedStream(context, file) { input ->
                val out = StringBuilder()
                val buf = CharArray(8192)
                input.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        out.append(buf, 0, n)
                    }
                }
                out.toString()
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Streaming decrypted read (1.2.110): decrypts [file] to a temp
     * plaintext file with the streaming GCM path (tag verified
     * before any byte is exposed), hands [block] an [InputStream]
     * over it, then deletes the temp. A legacy plaintext JSON file
     * inside the SEC-S8 window is migrated by streaming encryption
     * first — only its first bytes are peeked, the file is never
     * loaded into memory. Null when missing/corrupt/not legacy.
     */
    fun <T> withDecryptedStream(
        context: Context,
        file: File,
        block: (InputStream) -> T?
    ): T? {
        if (!file.exists()) return null
        decryptToTemp(file)?.let { tmp ->
            return try {
                FileInputStream(tmp).use { block(it) }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            } finally {
                try { tmp.delete() } catch (_: Exception) { }
            }
        }
        // Decrypt failed: legacy plaintext migration, streaming only.
        if (!isLegacyWindowOpen(file.lastModified(), legacyCutoffMs(context))) return null
        if (!looksLikeJsonStart(file)) return null
        // encryptFile streams plain -> temp ciphertext -> rename over
        // [file]; source and target being the same path is safe
        // because the rename happens after the input is closed.
        if (!ContentEncryption.encryptFile(file, file)) {
            // Migration unavailable (e.g. Keystore hiccup): serve
            // the legacy plaintext as a stream rather than failing
            // the read — same acceptance as before, no whole-file
            // load. Next read retries the migration.
            return try {
                FileInputStream(file).use { block(it) }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }
        val tmp = decryptToTemp(file) ?: return try {
            FileInputStream(file).use { block(it) }
        } catch (_: Exception) {
            null
        }
        return try {
            FileInputStream(tmp).use { block(it) }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            try { tmp.delete() } catch (_: Exception) { }
        }
    }

    private fun decryptToTemp(file: File): File? {
        val tmp = File(
            file.parentFile,
            file.name + "." + Thread.currentThread().id + ".stream.tmp"
        )
        return try {
            if (ContentEncryption.decryptFile(file, tmp)) tmp else null
        } catch (_: OutOfMemoryError) {
            try { tmp.delete() } catch (_: Exception) { }
            null
        } catch (_: Exception) {
            try { tmp.delete() } catch (_: Exception) { }
            null
        }
    }

    /** Peeks only the first bytes: legacy JSON starts with { or [
     * after an optional BOM/whitespace. Never reads the whole file. */
    private fun looksLikeJsonStart(file: File): Boolean {
        return try {
            FileInputStream(file).use { input ->
                val head = ByteArray(512)
                val n = input.read(head)
                if (n <= 0) return false
                var i = 0
                if (n >= 3 && head[0] == 0xEF.toByte() &&
                    head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()
                ) i = 3
                while (i < n && (head[i] == ' '.code.toByte() ||
                        head[i] == '\n'.code.toByte() ||
                        head[i] == '\r'.code.toByte() ||
                        head[i] == '\t'.code.toByte())
                ) i++
                i < n && (head[i] == '{'.code.toByte() || head[i] == '['.code.toByte())
            }
        } catch (_: Exception) {
            false
        }
    }
}
