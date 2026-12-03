package sy.medpro.watani.data

import java.io.File

/** Batch 5.1 detekt cure, extraction child of
 * migratePlainHlsTreeFile2: the encryption loop over the plain
 * tree's files. Returns the failure verdict, or null when every
 * file encrypted. */
internal fun WataniRepository.migratePlainHlsTreeFiles(
    plainFiles: List<File>,
    tmpDir: File,
    meta: MutableMap<String, Long>,
    failMigration: () -> Boolean
): Boolean? {
    var result: Boolean? = null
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
    return result
}

/** Batch 5.1 detekt cure, extraction child of
 * migratePlainHlsTreeFile2: the SRT encryption, the meta write
 * and the temp tree's rename into place. Returns the failure
 * verdict, or null when the pass completed. */
internal fun WataniRepository.migratePlainHlsTreeFinish(
    tmpDir: File,
    encDir: File,
    plainSrt: File,
    meta: MutableMap<String, Long>,
    failMigration: () -> Boolean
): Boolean? {
    var result: Boolean? = null
    if (result == null && plainSrt.exists()) {
        val srtTarget = File(tmpDir, plainSrt.name)
        if (!sy.medpro.watani.security.ContentEncryption
                .encryptFile(context, plainSrt, srtTarget)
        ) result = failMigration()
    }
    if (result == null && !writeHlsMeta(tmpDir, meta)) result = failMigration()
    if (result == null && encDir.exists()) encDir.deleteRecursively()
    if (result == null && !tmpDir.renameTo(encDir)) result = failMigration()
    return result
}
