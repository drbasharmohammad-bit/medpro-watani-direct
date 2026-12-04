package sy.medpro.watani.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Wave5-C4: named constants (values byte-identical).
private const val BUFFER_SIZE_BYTES = 8192
private const val PROGRESS_REPORT_INTERVAL_BYTES = 1024 * 1024

private const val KEY_ALIAS = "watani_content_key"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_LENGTH = 128
private const val IV_SIZE = 12

private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    if (keyStore.containsAlias(KEY_ALIAS)) {
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }

    val keyGenerator = KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        KEYSTORE_PROVIDER
    )
    val spec = KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setRandomizedEncryptionRequired(true)
        .build()

    keyGenerator.init(spec)
    return keyGenerator.generateKey()
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S5/T7:
// fail-closed crypto — failure deletes the temp and returns false/null, callers branch on the value (SEC-S9).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
object ContentEncryption {
    fun encryptFile(plainFile: File, encryptedFile: File, onProgress: ((Float) -> Unit)? = null): Boolean {
        // Audit fix (21 Nov 2026, SEC-C5): write to a temp file in the
        // same directory and rename over the target only on success —
        // the old code streamed straight into the target, so a failure
        // mid-write left a truncated ciphertext file in place of a
        // good one (encryptBytesToFile already worked this way).
        val tmpFile = File(encryptedFile.parentFile, encryptedFile.name + ".enc.tmp")
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val total = plainFile.length().coerceAtLeast(1L)

            FileOutputStream(tmpFile).use { output ->
                output.write(iv)
                FileInputStream(plainFile).use { input ->
                    copyWithProgress(input, output, cipher, total, onProgress)
                }
            }
            onProgress?.invoke(1f)
            if (encryptedFile.exists()) encryptedFile.delete()
            if (!tmpFile.renameTo(encryptedFile)) {
                tmpFile.delete()
                return false
            }
            true
        } catch (e: Exception) {
            // Audit fix (SEC-S9): no printStackTrace in release paths.
            try { tmpFile.delete() } catch (_: Exception) { }
            false
        }
    }

    // ReturnCount suppressed deliberately (audit fix-loop, 21 Nov
    // 2026): the guard clauses ARE the safety pattern of this
    // function — each early `return false` is a distinct refuse-to-
    // emit-plaintext exit, and restructuring them into nested
    // branches for a style counter would make the crypto flow
    // harder to audit, not safer.
    @Suppress("ReturnCount")
    fun decryptFile(encryptedFile: File, outputFile: File): Boolean {
        // Audit fix (21 Nov 2026, SEC-C5): GCM verifies the tag only
        // at doFinal(), but the old code streamed plaintext straight
        // into outputFile as it went — a tampered/corrupt ciphertext
        // left a PARTIAL PLAINTEXT file behind on failure, and only
        // the callers' own cleanup discipline prevented it from
        // being used. The plaintext now lands in a temp file first
        // and is renamed over the target ONLY after doFinal()
        // succeeds; on any failure the temp is deleted here, so a
        // failed decrypt can never leave plaintext (or a partial
        // file) at the target path.
        val tmpFile = File(outputFile.parentFile, outputFile.name + ".dec.tmp")
        return try {
            val key = getOrCreateKey()

            FileInputStream(encryptedFile).use { input ->
                val iv = ByteArray(IV_SIZE)
                if (input.read(iv) != IV_SIZE) {
                    deleteQuietly(tmpFile)
                    return false
                }

                val cipher = Cipher.getInstance(TRANSFORMATION)
                val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
                cipher.init(Cipher.DECRYPT_MODE, key, spec)

                streamDecryptToFile(input, tmpFile, cipher)
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tmpFile.renameTo(outputFile)) {
                tmpFile.delete()
                return false
            }
            true
        } catch (e: Exception) {
            deleteQuietly(tmpFile)
            false
        }
    }

    // ------------------------------------------------------------------
    // Phase-2 hardening (Nov 2026): in-memory byte helpers, same format
    // as encryptFile/decryptFile (12-byte IV prepended, AES/GCM/NoPadding,
    // 128-bit tag, same Android Keystore key). Used by the sections_cache
    // store (data/SectionCacheCrypto), which verifies plaintext BEFORE
    // saving and therefore encrypts bytes it already holds instead of
    // round-tripping a plaintext file on disk.
    // ------------------------------------------------------------------

    /** Encrypts [plain] and writes IV+ciphertext to [out] atomically
     * (temp file in the same directory + checked rename). */
    fun encryptBytesToFile(plain: ByteArray, out: File): Boolean {
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val tmp = File(out.parentFile, out.name + ".enc.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(cipher.iv)
                output.write(cipher.doFinal(plain))
            }
            if (out.exists()) out.delete()
            if (!tmp.renameTo(out)) {
                tmp.delete()
                return false
            }
            true
        } catch (e: Exception) {
            // Audit fix (SEC-S9): no printStackTrace in release paths.
            false
        }
    }

    /** Decrypts a file written by [encryptBytesToFile] / [encryptFile].
     * Returns null on ANY failure — including a legacy plaintext file,
     * whose bytes fail the GCM tag check; callers use that signal for
     * one-time plaintext migration (see SectionCacheCrypto). */
    fun decryptFileToBytes(encryptedFile: File): ByteArray? {
        val result = try {
            if (!encryptedFile.exists() || encryptedFile.length() <= IV_SIZE) {
                null
            } else {
                decryptBytesFromFile(encryptedFile)
            }
        } catch (e: Exception) {
            null
        }
        return result
    }

    fun encryptTextToFile(text: String, out: File): Boolean =
        encryptBytesToFile(text.toByteArray(Charsets.UTF_8), out)

    fun decryptFileToText(encryptedFile: File): String? =
        decryptFileToBytes(encryptedFile)?.let { String(it, Charsets.UTF_8) }

    fun getEncryptedDir(context: Context): File {
        val dir = File(context.filesDir, "encrypted_content")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }
}
/** N3: the chunk-copy + progress loop of [encryptFile], extracted
 * verbatim (same buffer, same 1 MB progress cadence, same doFinal
 * tail). Temp-file management and the SEC-C5 rename stay in the
 * caller. */
private fun copyWithProgress(
    input: FileInputStream,
    output: FileOutputStream,
    cipher: Cipher,
    total: Long,
    onProgress: ((Float) -> Unit)?
) {
    val buffer = ByteArray(BUFFER_SIZE_BYTES)
    var processed = 0L
    var lastReported = 0L
    var bytesRead: Int
    while (input.read(buffer).also { bytesRead = it } != -1) {
        val encrypted = cipher.update(buffer, 0, bytesRead)
        if (encrypted != null) {
            output.write(encrypted)
        }
        processed += bytesRead
        if (processed - lastReported >= PROGRESS_REPORT_INTERVAL_BYTES) {
            lastReported = processed
            onProgress?.invoke((processed.toFloat() / total).coerceIn(0f, 1f))
        }
    }
    val finalBytes = cipher.doFinal()
    if (finalBytes != null) {
        output.write(finalBytes)
    }
}

/** Best-effort delete that never throws (audit fix-loop,
 * 21 Nov 2026 — also keeps decryptFile's nesting flat). */
private fun deleteQuietly(file: File) {
    try {
        file.delete()
    } catch (_: Exception) {
    }
}

/** Reads [encryptedFile] (12-byte IV header + GCM ciphertext)
 * and decrypts it in memory — the body of decryptFileToBytes,
 * extracted verbatim (same key, same IV read, same doFinal) so
 * the caller's nesting stays flat. Any failure throws to the
 * caller's catch, which maps it to null. */
private fun decryptBytesFromFile(encryptedFile: File): ByteArray? {
    val key = getOrCreateKey()
    return FileInputStream(encryptedFile).use { input ->
        val iv = ByteArray(IV_SIZE)
        if (input.read(iv) != IV_SIZE) {
            null
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            val rest = input.readBytes()
            cipher.doFinal(rest)
        }
    }
}

/** Streams [input] through [cipher] into [tmpFile]; the GCM tag
 * is verified by doFinal() before this returns, so a tampered
 * ciphertext throws here and the caller deletes the temp.
 * Extracted from decryptFile (audit fix-loop, 21 Nov 2026) so
 * the decrypt flow itself stays flat and auditable. */
private fun streamDecryptToFile(input: FileInputStream, tmpFile: File, cipher: Cipher) {
    FileOutputStream(tmpFile).use { output ->
        val buffer = ByteArray(BUFFER_SIZE_BYTES)
        var bytesRead: Int
        while (input.read(buffer).also { bytesRead = it } != -1) {
            val decrypted = cipher.update(buffer, 0, bytesRead)
            if (decrypted != null) {
                output.write(decrypted)
            }
        }
        val finalBytes = cipher.doFinal()
        if (finalBytes != null) {
            output.write(finalBytes)
        }
    }
}

