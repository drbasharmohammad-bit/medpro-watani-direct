package sy.medpro.watani.data

import com.squareup.moshi.Moshi

/**
 * The downloadable file families [SectionVerification] knows how to
 * verify. Every path that flows through downloadSection classifies
 * into exactly one family via [SectionVerification.familyOf], and
 * the verifier dispatches on this enum with an EXHAUSTIVE `when` —
 * adding a family here without adding its verification branch is a
 * compile error, and a path in no known family is [UNKNOWN],
 * rejected loudly (see the guard note on [SectionVerification]).
 */
enum class SectionFamily {
    CASES,
    GUIDE,
    DDX,
    AUSCULTATION,
    OSCE,
    ECG,
    ECG_PTBXL,
    PARALLEL_QUESTIONS,
    OSCE_PROCEDURES,
    DOSING_DRILLS,
    CONCEPTS,
    REVERSE,
    FIRST_AID,
    UWORLD_ENRICH,
    UWORLD_ENGLISH,
    DAWRA_SESSIONS,
    YEARS,
    SUBJECT,
    EXPLANATIONS,
    MEDBOSS,
    UNKNOWN
}

/**
 * Pure verification core for section downloads (F-01/F-02/F-03/F-04),
 * extracted from WataniRepository.downloadSection so the EXACT logic
 * the app runs is unit-testable off-device. No Android imports.
 *
 * Contract:
 * - [manifestMismatch] returns a user-facing Arabic reason when the
 *   downloaded bytes disagree with the manifest entry (size first,
 *   then the family hash), or null when they agree / nothing is
 *   declared to check.
 * - [verifySectionCount] returns the file's ACTUAL parsed count, or
 *   throws IllegalStateException with the user-facing reason when
 *   the content fails its own declared-count/structure checks. There
 *   is NO coerced count anywhere: zero parsed questions for a subject
 *   envelope is a failure, guide.json is really parsed, and the cases
 *   comparison is the honest declared-vs-actual check for any value.
 *
 * Family guard (build 1.2.45, cache audit): dispatch is by
 * [familyOf] over [SectionFamily], never by fall-through. The
 * defect this prevents — three documented occurrences (1.2.1:
 * auscultation, German cases and OSCE; 1.2.44: the university years
 * files) — was an envelope shape with NO branch silently landing in
 * the subject check, counting 0 and becoming un-downloadable
 * forever. Now the subject family is defined POSITIVELY (only the
 * bank prefixes whose files really are subject envelopes), and any
 * other unclassified path is [SectionFamily.UNKNOWN], rejected with
 * the distinct «عائلة ملف غير معروفة» message instead of a silent
 * zero count. SectionFamilyGuardTest pins the classification of
 * every family the live manifest carries.
 */
@Suppress("TooManyFunctions") // one verifier entry per section family
object SectionVerification {
    // Wave5-C4: named constants (values byte-identical).
    private const val SHA256_HEX_PREFIX_LENGTH = 16
    private const val STREAM_BUFFER_BYTES = 64 * 1024


    /**
     * The manifest hash of [bytes] for [path]'s family: blake2b-8 for
     * any path starting with "questions" (shards + the root index),
     * sha256 truncated to 16 hex chars for every other family — the
     * algorithms the publishing pipeline built the manifest with.
     */
    fun manifestHashHex(path: String, bytes: ByteArray): String {
        return if (path.startsWith("questions")) {
            Blake2b.hashHex(bytes, digestSize = 8)
        } else {
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            digest.joinToString("") { "%02x".format(it) }.take(SHA256_HEX_PREFIX_LENGTH)
        }
    }

    /**
     * Streaming family hash of a staged FILE (1.2.70 D5): the file
     * is read in 64 KB chunks — Blake2b incrementally for the
     * questions family, SHA-256 via MessageDigest for the rest —
     * and never held whole in memory. Identical outputs to the
     * ByteArray overload by construction (same digest code paths).
     */
    fun manifestHashHex(path: String, file: java.io.File): String {
        // N15: the caller only picks the algorithm family by prefix;
        // each streaming branch lives in its own function.
        return if (path.startsWith("questions")) blakeStream(file) else shaStream(file)
    }

    /** N15: Blake2b-64 streaming branch of [manifestHashHex]. */
    private fun blakeStream(file: java.io.File): String {
        val digest = Blake2b.Digest(digestSize = 8)
        file.inputStream().use { input ->
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digestHex()
    }

    /** N15: SHA-256 streaming branch of [manifestHashHex]. */
    private fun shaStream(file: java.io.File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(SHA256_HEX_PREFIX_LENGTH)
    }

    /** F-01 over a staged FILE (1.2.70 D5): size from the file's
     * length, hash streamed — no whole-file ByteArray anywhere. */
    fun manifestMismatch(
        path: String,
        file: java.io.File,
        declaredSize: Long?,
        declaredHash: String?
    ): String? {
        val hash = declaredHash?.trim().orEmpty()
        return when {
            declaredSize != null && file.length() != declaredSize ->
                "حجم ملف القسم غير مطابق للفهرس (المتوقع $declaredSize والفعلي ${file.length()}) — أعد التحميل."
            hash.isNotEmpty() && !manifestHashHex(path, file).equals(hash, ignoreCase = true) ->
                "بصمة ملف القسم غير مطابقة للفهرس — أعد التحميل."
            else -> null
        }
    }

    /**
     * Accept/reject for a staged file vs the manifest: matching
     * the seeded entry accepts; mismatching it accepts ONLY when
     * a freshly fetched manifest entry matches the file (the
     * seeded entry was stale). A file matching NEITHER is rejected
     * — accepting it and registering its own computed hash made a
     * stale cached copy look like a successful update forever.
     */
    fun manifestAcceptsStagedFile(
        originalMismatch: Boolean,
        freshMismatch: Boolean?
    ): Boolean = !originalMismatch || freshMismatch == false

    /** F-01: size + hash agreement with the manifest entry. */
    fun manifestMismatch(path: String, bytes: ByteArray, declaredSize: Long?, declaredHash: String?): String? {
        val hash = declaredHash?.trim().orEmpty()
        return when {
            declaredSize != null && bytes.size.toLong() != declaredSize ->
                "حجم ملف القسم غير مطابق للفهرس (المتوقع $declaredSize والفعلي ${bytes.size}) — أعد التحميل."
            hash.isNotEmpty() && !manifestHashHex(path, bytes).equals(hash, ignoreCase = true) ->
                "بصمة ملف القسم غير مطابقة للفهرس — أعد التحميل."
            else -> null
        }
    }

    /**
     * Classifies a downloadable [path] into its [SectionFamily].
     * The check order mirrors the historical branch order of
     * [verifySectionCount] (the cases contains-check first), and the
     * SUBJECT family is POSITIVE: only the bank prefixes whose files
     * really are subject envelopes (questions/, questions_en/,
     * uworld/, and the non-years files of dawrat_jami3at/). Anything
     * else is UNKNOWN — never a silent subject fall-through.
     */
    fun familyOf(path: String): SectionFamily =
        rootPackFamily(path) ?: familyByPrefix(path)

    /** The root self-loading packs, by exact file name (plus the
     * cases contains-check the historical branch order starts
     * with). Null when [path] is not one of them. */
    private fun rootPackFamily(path: String): SectionFamily? =
        rootPackFamilyA(path) ?: rootPackFamilyB(path)

    /** The prefix families: First Aid, the UWorld enrichment
     * files (build 1.2.64 — the 1.2.63 files classified UNKNOWN
     * here and could never download), the standalone dawrat, the
     * years twins, and — positively — the subject banks; anything
     * else is UNKNOWN. */
    private fun familyByPrefix(path: String): SectionFamily = when {
        path.startsWith("firstaid/") -> SectionFamily.FIRST_AID
        path.startsWith("uwenrich/") -> SectionFamily.UWORLD_ENRICH
        path.startsWith("uworlden/") -> SectionFamily.UWORLD_ENGLISH
        // The explanation layer (build 1.2.67, Damascus readiness):
        // registered BEFORE it can ever ride a section manifest, so
        // a layer file classified here verifies through its own
        // branch instead of dying as UNKNOWN — the exact 1.2.64
        // defect. (Today the layer is fetched by ExplanationRepository
        // through the gateway; this registration is what makes any
        // future manifest-carried arrival work with no APK change.)
        path.startsWith("explanations/") -> SectionFamily.EXPLANATIONS
        // «ادرس مع MEDBOSS» (1.2.109): server-only section files.
        path.startsWith("medboss/") -> SectionFamily.MEDBOSS
        path.startsWith("dawrat_sessions/") -> SectionFamily.DAWRA_SESSIONS
        isYearsFilePath(path) -> SectionFamily.YEARS
        path.startsWith("questions/") || path.startsWith("questions_en/") ||
            path.startsWith("uworld/") || path.startsWith("dawrat_jami3at/") ->
            SectionFamily.SUBJECT
        else -> SectionFamily.UNKNOWN
    }

    /** F-02/F-03/F-04: parse + declared-count verification. The
     * per-family checks live in [SectionCountChecks] (root packs)
     * and [SectionBankCounts] (bank-shaped families); the dispatch
     * halves live at file level below so no single `when` carries
     * all eighteen branches. */
    fun verifySectionCount(path: String, jsonString: String, moshi: Moshi): Int {
        val family = familyOf(path)
        return rootPackCountA(family, jsonString, moshi)
            ?: rootPackCountB(family, path, jsonString, moshi)
            ?: bankFamilyCount(family, path, jsonString, moshi)
    }
}

/** Segment count of `dawrat_jami3at/<uni>_years/<file>.json`. */
private const val YEARS_PATH_SEGMENT_COUNT = 3

/**
 * The «حسب السنوات» twin path shape, mirror of yearsPathFor's
 * output: `dawrat_jami3at/<university>_years/<subject>.json`
 * (exactly three segments, the university segment carrying the
 * `_years` suffix). Pure path check — no parsing.
 */
private fun isYearsFilePath(path: String): Boolean {
    val parts = path.split("/")
    return parts.size == YEARS_PATH_SEGMENT_COUNT &&
        parts[0] == "dawrat_jami3at" &&
        parts[1].endsWith("_years") &&
        parts[2].endsWith(".json")
}

/** Dispatch half A of [SectionVerification.verifySectionCount]:
 * the first root-pack families. Null when [family] is not one. */
private fun rootPackCountA(
    family: SectionFamily,
    jsonString: String,
    moshi: Moshi
): Int? = when (family) {
    SectionFamily.CASES -> SectionCountChecks.verifyCasesCount(jsonString, moshi)
    SectionFamily.GUIDE -> SectionCountChecks.verifyGuideCount(jsonString, moshi)
    SectionFamily.DDX -> SectionCountChecks.verifyDdxCount(jsonString, moshi)
    SectionFamily.AUSCULTATION -> SectionCountChecks.verifyAuscultationCount(jsonString, moshi)
    SectionFamily.OSCE -> SectionCountChecks.verifyOsceCount(jsonString, moshi)
    SectionFamily.ECG -> SectionCountChecks.verifyEcgCount(jsonString, moshi)
    SectionFamily.ECG_PTBXL -> SectionCountChecks.verifyPtbxlCount(jsonString, moshi)
    SectionFamily.PARALLEL_QUESTIONS -> SectionCountChecks.verifyParallelCount(jsonString, moshi)
    else -> null
}

/** Dispatch half B of [SectionVerification.verifySectionCount]:
 * the remaining root-pack families. Null when [family] is not one. */
private fun rootPackCountB(
    family: SectionFamily,
    path: String,
    jsonString: String,
    moshi: Moshi
): Int? = when (family) {
    SectionFamily.OSCE_PROCEDURES -> SectionCountChecks.verifyProceduresCount(jsonString, moshi)
    SectionFamily.DOSING_DRILLS -> SectionCountChecks.verifyDosingDrillsCount(jsonString, moshi)
    SectionFamily.CONCEPTS -> SectionCountExtraChecks.verifyConceptsCount(jsonString, moshi)
    SectionFamily.REVERSE -> SectionCountExtraChecks.verifyReverseCount(jsonString, moshi)
    SectionFamily.EXPLANATIONS -> SectionCountExtraChecks.verifyExplanationsCount(path, jsonString, moshi)
    SectionFamily.MEDBOSS -> medBossFileCount(path, jsonString)
    else -> null
}

/** The bank-shaped families of [SectionVerification
 * .verifySectionCount]; any other family reaching here is
 * UNKNOWN and is rejected with the distinct message. */
private fun bankFamilyCount(
    family: SectionFamily,
    path: String,
    jsonString: String,
    moshi: Moshi
): Int = when (family) {
    SectionFamily.FIRST_AID -> SectionBankCounts.verifyFirstAidCount(path, jsonString, moshi)
    SectionFamily.UWORLD_ENRICH -> SectionBankCounts.verifyUworldEnrichCount(jsonString, moshi)
    SectionFamily.UWORLD_ENGLISH -> SectionBankCounts.verifyUworldEnglishCount(jsonString, moshi)
    SectionFamily.DAWRA_SESSIONS -> SectionBankCounts.verifyDawraSessionsCount(jsonString, moshi)
    SectionFamily.YEARS -> SectionBankCounts.verifyYearsCount(jsonString, moshi)
    SectionFamily.SUBJECT -> SectionBankCounts.verifySubjectCount(jsonString, moshi)
    else -> error(
        "عائلة ملف غير معروفة لهذا القسم — أعد التحميل."
    )
}

/** Root-pack classification halves (file level, like the count
 * dispatch halves, so the object stays under its function budget). */
private fun rootPackFamilyA(path: String): SectionFamily? = when {
    path.contains("cases.json") || path == "cases_de.json" -> SectionFamily.CASES
    path == "guide.json" -> SectionFamily.GUIDE
    path == "ddx.json" -> SectionFamily.DDX
    path == "auscultation.json" -> SectionFamily.AUSCULTATION
    path == "osce.json" -> SectionFamily.OSCE
    path == "ecg.json" -> SectionFamily.ECG
    else -> null
}

private fun rootPackFamilyB(path: String): SectionFamily? = when {
    path == "ecg_ptbxl.json" -> SectionFamily.ECG_PTBXL
    path == "parallel_questions.json" -> SectionFamily.PARALLEL_QUESTIONS
    path == "osce_procedures.json" -> SectionFamily.OSCE_PROCEDURES
    path == "dosing_drills.json" -> SectionFamily.DOSING_DRILLS
    path == "concepts.json" -> SectionFamily.CONCEPTS
    path == "reverse.json" -> SectionFamily.REVERSE
    else -> null
}

