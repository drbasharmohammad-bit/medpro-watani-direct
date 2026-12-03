package sy.medpro.watani.data

import java.io.File

/**
 * C4/C6/C12 (Wave-5 Cluster-2): the single shared "is this local copy
 * complete?" predicate — the same condition previously written out in
 * three places (FirstAidBooklets, FirstAidRepository, WataniRepository).
 * A local file counts as complete when it exists, is non-empty, and —
 * when an expected size is known (expected > 0) — matches it exactly.
 */
fun isCompleteLocalFile(file: File, expectedSize: Long): Boolean =
    file.exists() && file.length() > 0 &&
        (expectedSize <= 0 || file.length() == expectedSize)
