@file:Suppress("TooManyFunctions") // 1.2.109 medboss family
package sy.medpro.watani.data

import com.squareup.moshi.JsonDataException
import java.io.File
import java.io.IOException

/**
 * Crash fix 1.2.75 (Bug 3 — OutOfMemoryError in
 * `WataniRepository.stageSectionDownload`): the streaming twin of
 * [SectionVerification.verifySectionCount] (same families, same
 * honesty rules, same user-facing messages — only the input
 * differs: a staged FILE streamed by [scanSectionFile] instead of
 * a whole-file String). [stageSectionDownload] calls this; the
 * String version stays for the existing unit tests and any
 * in-memory caller. Failures are IllegalStateException with the
 * same messages as always, so the download path's existing
 * `catch (e: IllegalStateException)` deletes the bad temp exactly
 * as before.
 */
internal object SectionStreamingVerify {

    /** The staged file's ACTUAL parsed count, streamed — the file
     * is never loaded whole into memory. */
    fun verifySectionCountFile(path: String, file: File): Int =
        verifySectionFile(path, file).first

    /** Count + lightweight subject index from the SAME streaming
     * pass, so install persists the index and first opening
     * never needs a full parse. Index is null for non-subject
     * families. */
    fun verifySectionFile(path: String, file: File): Pair<Int, SubjectIndexEntry?> {
        val scan = try {
            scanSectionFile(file)
        } catch (e: IOException) {
            // Malformed JSON surfaces here too: Moshi's
            // JsonEncodingException extends IOException, and
            // a missing/unreadable staged file is an
            // IOException as well (FileNotFoundException).
            throw IllegalStateException("ملف القسم غير صالح — أعد التحميل.", e)
        } catch (e: JsonDataException) {
            // Moshi's type-mismatch failure (a field of the
            // wrong JSON type, a value where an object/array
            // was expected): the only other failure a
            // structurally well-formed scan can throw on a
            // corrupt file. The scan's JsonReader use is
            // peek-guarded and begin/end-balanced, so no
            // other runtime failure is reachable from it.
            throw IllegalStateException("ملف القسم غير صالح — أعد التحميل.", e)
        }
        val family = SectionVerification.familyOf(path)
        val count = rootPackFileCountA(family, scan)
            ?: rootPackFileCountB(family, path, scan)
            ?: bankFamilyFileCount(family, path, scan)
        val index = if (scan.indexTopics.isNotEmpty() || scan.indexSessions.isNotEmpty()) {
            SubjectIndexEntry(scan.subjectName, scan.indexTopics.toList(), scan.indexSessions.toList())
        } else {
            null
        }
        return count to index
    }
}

/** Dispatch half A of [SectionStreamingVerify.verifySectionCountFile]:
 * the first root-pack families. Null when [family] is not one.
 * The per-family checks live in SectionStreamingVerifyHelpers
 * (1.2.75 detekt cure) so this dispatch stays shallow. */
private fun rootPackFileCountA(family: SectionFamily, scan: SectionScan): Int? = when (family) {
    SectionFamily.CASES -> verifyCasesFileCount(scan)
    SectionFamily.GUIDE -> verifyGuideFileCount(scan)
    SectionFamily.DDX -> verifyDeclaredAgainstArray(
        scan, STREAM_CASES_FIELD,
        "خطأ في تطابق عدد حالات التشخيص التفريقي الداخلي", false
    )
    SectionFamily.AUSCULTATION -> verifyDeclaredAgainstArray(
        scan, STREAM_CLIPS_FIELD,
        "خطأ في تطابق عدد مقاطع الإصغاء الداخلي", true
    )
    SectionFamily.OSCE -> verifyDeclaredAgainstArray(
        scan, STREAM_STATIONS_FIELD,
        "خطأ في تطابق عدد محطات الأوسكي الداخلي", true
    )
    SectionFamily.ECG -> verifyEcgFileCount(scan)
    SectionFamily.ECG_PTBXL -> verifyDeclaredAgainstArray(
        scan, STREAM_STRIPS_FIELD,
        "خطأ في تطابق عدد شرائط التخطيط الحقيقية الداخلي", true
    )
    // «الأسئلة الداعمة» pack: this branch was missing, so the
    // fully-downloaded pack fell through to the unknown-family
    // rejection on the owner's phone (1.2.93) after reaching
    // 100% on every retry. The String verifier always had it;
    // the streaming dispatch must mirror it family for family.
    SectionFamily.PARALLEL_QUESTIONS -> verifyDeclaredAgainstArray(
        scan, STREAM_QUESTIONS_FIELD,
        "خطأ في تطابق عدد الأسئلة الداعمة الداخلي", true
    )
    else -> null
}

/** Dispatch half B of [SectionStreamingVerify.verifySectionCountFile]:
 * the remaining root-pack families. Null when [family] is not one. */
private fun rootPackFileCountB(family: SectionFamily, path: String, scan: SectionScan): Int? = when (family) {
    SectionFamily.OSCE_PROCEDURES -> {
        check(scan.topIsArray && scan.topArrayCount > 0) {
            "ملف إجراءات الأوسكي بلا إجراءات — أعد التحميل."
        }
        scan.topArrayCount
    }
    SectionFamily.DOSING_DRILLS -> {
        check(scan.topIsArray && scan.topArrayCount > 0) {
            "ملف تدريبات الجرعات بلا تدريبات — أعد التحميل."
        }
        scan.topArrayCount
    }
    SectionFamily.CONCEPTS -> {
        val actual = scan.arraySizes[STREAM_UNITS_FIELD] ?: 0
        check(scan.topIsObject && actual > 0) {
            "ملف مفاهيم «ادرس مع ميد برو» بلا وحدات — أعد التحميل."
        }
        actual
    }
    SectionFamily.REVERSE -> verifyDeclaredAgainstArray(
        scan, STREAM_ROUNDS_FIELD,
        "خطأ في تطابق عدد جولات اقلبها الداخلي", false
    )
    SectionFamily.EXPLANATIONS -> verifyExplanationsFileCount(path, scan)
    SectionFamily.MEDBOSS -> verifyMedBossFileCount(path, scan)
    else -> null
}

/** The bank-shaped families of [SectionStreamingVerify
 * .verifySectionCountFile]; any other family reaching here is
 * UNKNOWN and is rejected with the distinct message. The
 * per-family checks live in SectionStreamingVerifyHelpers
 * (1.2.75 detekt cure) so this dispatch stays shallow. */
private fun bankFamilyFileCount(family: SectionFamily, path: String, scan: SectionScan): Int = when (family) {
    SectionFamily.FIRST_AID -> verifyFirstAidFileCount(path, scan)
    SectionFamily.UWORLD_ENRICH -> verifyRecordsMapFileCount(
        scan, "خطأ في تطابق عدد سجلات إثراء الأسئلة الداخلي"
    )
    SectionFamily.UWORLD_ENGLISH -> verifyRecordsMapFileCount(
        scan, "خطأ في تطابق عدد سجلات إنجليزية الأسئلة الداخلي"
    )
    SectionFamily.DAWRA_SESSIONS -> verifyTopArrayFileCount(
        scan, "ملف الدورة المستقل بلا أسئلة — أعد التحميل."
    )
    SectionFamily.YEARS -> verifyYearsFileCount(scan)
    SectionFamily.SUBJECT -> verifySubjectFileCount(scan)
    else -> error("عائلة ملف غير معروفة لهذا القسم — أعد التحميل.")
}

/** The First Aid family of [SectionStreamingVerify
 * .verifySectionCountFile], by path shape (same branches as
 * [SectionBankCounts.verifyFirstAidCount]). The two path
 * groups live in SectionStreamingVerifyHelpers (1.2.75
 * detekt cure): the named paths (index / integration /
 * Step 2 banks / links) and the Step 1 bank / unit paths. */
private fun verifyFirstAidFileCount(path: String, scan: SectionScan): Int =
    verifyFirstAidNamedFileCount(path, scan) ?: verifyFirstAidUnitFileCount(path, scan)

/** The Step 1 bank paths of [verifyFirstAidFileCount]. Null when
 * [path] is not a Step 1 bank path. */
internal fun verifyStep1BankFileCount(path: String, scan: SectionScan): Int? = when {
    path == "firstaid/step1bank/index.json" -> {
        val declared = scan.declaredTotal ?: 0
        val actual = scan.nestedIntSums[nestedKey(STREAM_SUBJECTS_FIELD, STREAM_COUNT_FIELD)] ?: 0
        check(scan.topIsObject && actual > 0) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declared والفعلي $actual)"
        }
        check(declared <= 0 || actual == declared) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declared والفعلي $actual)"
        }
        actual
    }
    path == "firstaid/step1bank/links.json" -> verifyLinksMapFileCount(
        scan, "ملف روابط بنك الأسئلة الأصلي بلا روابط — أعد التحميل."
    )
    path.startsWith("firstaid/step1bank/") -> verifyDeclaredAgainstArray(
        scan, STREAM_QUESTIONS_FIELD,
        "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي", true
    )
    else -> null
}

/** The explanation layer (build 1.2.67): the INDEX is an object
 * whose `files` map declares each shard's record count (the count
 * is their sum); a SHARD is a JSON array of record objects. */
private fun verifyExplanationsFileCount(path: String, scan: SectionScan): Int {
    return if (path.endsWith("index.json")) {
        if (!scan.topIsObject || STREAM_FILES_FIELD !in scan.mapEntryCounts) {
            error("ملف فهرس الشروحات غير صالح — أعد التحميل.")
        }
        val total = scan.mapIntSums[STREAM_FILES_FIELD] ?: 0
        check(total > 0) { "فهرس الشروحات بلا سجلات — أعد التحميل." }
        total
    } else {
        if (!scan.topIsArray) error("ملف شروحات غير صالح — أعد التحميل.")
        check(scan.topArrayCount > 0) { "ملف شروحات فارغ — أعد التحميل." }
        check(scan.topArrayAllObjects) { "ملف شروحات غير صالح — أعد التحميل." }
        scan.topArrayCount
    }
}

/** The shared declared-vs-actual check for the envelope families
 * whose count is one top-level array's size (DDx, auscultation,
 * OSCE, reverse, the First Aid index/integration/Step 1 subject
 * files): the envelope must parse, and a declared count of zero
 * or less means "no declared count to match". [requireNonEmpty]
 * is true exactly where the String version also demands a
 * non-empty array (auscultation, OSCE, the First Aid index /
 * integration / Step 1 subject files). [label] is the message
 * stem; the expected/actual numbers are appended, exactly like
 * the String version. */
internal fun verifyDeclaredAgainstArray(
    scan: SectionScan,
    field: String,
    label: String,
    requireNonEmpty: Boolean
): Int {
    val declared = scan.declaredCount ?: 0
    val actual = scan.arraySizes[field] ?: 0
    check(scan.topIsObject && (!requireNonEmpty || actual > 0)) {
        "$label (المتوقع $declared والفعلي $actual)"
    }
    check(declared <= 0 || actual == declared) {
        "$label (المتوقع $declared والفعلي $actual)"
    }
    return actual
}

/** The UWorld map families: the `records` map's entry count
 * against the file's own declared count. */
private fun verifyRecordsMapFileCount(scan: SectionScan, label: String): Int {
    val declared = scan.declaredCount ?: 0
    val actual = scan.mapEntryCounts[STREAM_RECORDS_FIELD] ?: 0
    check(scan.topIsObject && actual > 0) {
        "$label (المتوقع $declared والفعلي $actual)"
    }
    check(declared <= 0 || actual == declared) {
        "$label (المتوقع $declared والفعلي $actual)"
    }
    return actual
}

/** The Step 1/2 links maps: the honest count is the total number
 * of question references across the unit and section maps. */
internal fun verifyLinksMapFileCount(scan: SectionScan, emptyMessage: String): Int {
    val actual = (scan.mapArraySums[STREAM_UNITS_FIELD] ?: 0) +
        (scan.mapArraySums[STREAM_SECTIONS_FIELD] ?: 0)
    check(scan.topIsObject && actual > 0) { emptyMessage }
    return actual
}

/** The scan-map key for a nested field inside the top-level
 * [field] array (`topics.questions`, `subjects.count`, …). */
internal fun nestedKey(field: String, inner: String): String = "$field.$inner"

/** «ادرس مع MEDBOSS» streaming count mirror of [medBossFileCount]:
 * index = books across both series, book = topics, board =
 * questions. */
private fun verifyMedBossFileCount(path: String, scan: SectionScan): Int {
    val actual = when {
        path == MedBossPack.INDEX_PATH ->
            scan.nestedArraySums[nestedKey("series", "books")] ?: 0
        path.startsWith("medboss/board/") -> scan.arraySizes[STREAM_QUESTIONS_FIELD] ?: 0
        else -> scan.arraySizes[STREAM_TOPICS_FIELD] ?: 0
    }
    check(scan.topIsObject && actual > 0) {
        "ملف قسم MEDBOSS فارغ أو غير صالح — أعد التحميل."
    }
    return actual
}
