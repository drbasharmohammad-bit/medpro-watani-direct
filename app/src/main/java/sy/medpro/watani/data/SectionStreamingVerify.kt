package sy.medpro.watani.data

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
    fun verifySectionCountFile(path: String, file: File): Int {
        val scan = try {
            scanSectionFile(file)
        } catch (e: IOException) {
            throw IllegalStateException("ملف القسم غير صالح — أعد التحميل.", e)
        } catch (e: RuntimeException) {
            throw IllegalStateException("ملف القسم غير صالح — أعد التحميل.", e)
        }
        val family = SectionVerification.familyOf(path)
        return rootPackFileCountA(family, scan)
            ?: rootPackFileCountB(family, path, scan)
            ?: bankFamilyFileCount(family, path, scan)
    }
}

/** Dispatch half A of [SectionStreamingVerify.verifySectionCountFile]:
 * the first root-pack families. Null when [family] is not one. */
private fun rootPackFileCountA(family: SectionFamily, scan: SectionScan): Int? = when (family) {
    SectionFamily.CASES -> {
        val declared = scan.declaredCount
        val actual = scan.arraySizes[STREAM_CASES_FIELD] ?: 0
        check(scan.topIsObject && declared != null) {
            "خطأ في تطابق عدد الحالات الداخلي (المتوقع $declared والفعلي $actual)"
        }
        check(actual == declared) {
            "خطأ في تطابق عدد الحالات الداخلي (المتوقع $declared والفعلي $actual)"
        }
        actual
    }
    SectionFamily.GUIDE -> {
        if (!scan.topIsObject) error("ملف الدليل غير صالح — أعد التحميل.")
        val actual = scan.arraySizes[STREAM_GROUPS_FIELD] ?: 0
        check(actual > 0) { "ملف الدليل بلا مجموعات — أعد التحميل." }
        actual
    }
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
    SectionFamily.ECG -> {
        if (!scan.topIsObject) error("ملف كورس تخطيط القلب غير صالح — أعد التحميل.")
        val patternCount = scan.arraySizes[STREAM_PATTERNS_FIELD] ?: 0
        val stripCount = scan.arraySizes[STREAM_STRIPS_FIELD] ?: 0
        check(patternCount > 0 || stripCount > 0) {
            "ملف كورس تخطيط القلب بلا أنماط أو شرائط — أعد التحميل."
        }
        if (stripCount > 0) stripCount else patternCount
    }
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
    else -> null
}

/** The bank-shaped families of [SectionStreamingVerify
 * .verifySectionCountFile]; any other family reaching here is
 * UNKNOWN and is rejected with the distinct message. */
private fun bankFamilyFileCount(family: SectionFamily, path: String, scan: SectionScan): Int = when (family) {
    SectionFamily.FIRST_AID -> verifyFirstAidFileCount(path, scan)
    SectionFamily.UWORLD_ENRICH -> verifyRecordsMapFileCount(
        scan, "خطأ في تطابق عدد سجلات إثراء الأسئلة الداخلي"
    )
    SectionFamily.UWORLD_ENGLISH -> verifyRecordsMapFileCount(
        scan, "خطأ في تطابق عدد سجلات إنجليزية الأسئلة الداخلي"
    )
    SectionFamily.DAWRA_SESSIONS -> {
        check(scan.topIsArray && scan.topArrayCount > 0) {
            "ملف الدورة المستقل بلا أسئلة — أعد التحميل."
        }
        scan.topArrayCount
    }
    SectionFamily.YEARS -> {
        val declared = scan.declaredCount ?: 0
        val actual = scan.nestedArraySums[nestedKey(STREAM_YEARS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
        check(actual > 0) {
            "خطأ في تطابق عدد أسئلة السنوات الداخلي (المتوقع $declared والفعلي $actual)"
        }
        check(declared <= 0 || actual == declared) {
            "خطأ في تطابق عدد أسئلة السنوات الداخلي (المتوقع $declared والفعلي $actual)"
        }
        actual
    }
    SectionFamily.SUBJECT -> {
        val declared = scan.declaredCount ?: 0
        val topicsCount = scan.nestedArraySums[nestedKey(STREAM_TOPICS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
        val sessionsCount = scan.nestedArraySums[nestedKey(STREAM_SESSIONS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
        val actual = if (topicsCount > 0) topicsCount else sessionsCount
        check(scan.topIsObject && actual > 0) {
            "خطأ في تطابق عدد أسئلة القسم الداخلي (المتوقع $declared والفعلي $actual)"
        }
        check(declared <= 0 || actual == declared) {
            "خطأ في تطابق عدد أسئلة القسم الداخلي (المتوقع $declared والفعلي $actual)"
        }
        actual
    }
    else -> error("عائلة ملف غير معروفة لهذا القسم — أعد التحميل.")
}

/** The First Aid family of [SectionStreamingVerify
 * .verifySectionCountFile], by path shape (same branches as
 * [SectionBankCounts.verifyFirstAidCount]). */
private fun verifyFirstAidFileCount(path: String, scan: SectionScan): Int = when {
    path.endsWith("index_step1.json") || path.endsWith("index_step2.json") ->
        verifyDeclaredAgainstArray(
            scan, STREAM_UNITS_FIELD,
            "خطأ في تطابق عدد وحدات فهرس First Aid الداخلي", true
        )
    path == "firstaid/integration.json" -> verifyDeclaredAgainstArray(
        scan, STREAM_LINKS_FIELD,
        "خطأ في تطابق عدد روابط تكامل First Aid الداخلي", true
    )
    path == "firstaid/banks_step2.json" -> {
        val declared = scan.declaredCount ?: 0
        val actual = scan.nestedArraySums[nestedKey(STREAM_TESTS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
        check(scan.topIsObject && actual > 0) {
            "خطأ في تطابق عدد أسئلة بنوك First Aid الداخلي (المتوقع $declared والفعلي $actual)"
        }
        check(declared <= 0 || actual == declared) {
            "خطأ في تطابق عدد أسئلة بنوك First Aid الداخلي (المتوقع $declared والفعلي $actual)"
        }
        actual
    }
    path == "firstaid/step2bank_links.json" -> verifyLinksMapFileCount(
        scan, "ملف روابط أسئلة Step 2 بلا روابط — أعد التحميل."
    )
    else -> verifyStep1BankFileCount(path, scan) ?: run {
        val actual = scan.arraySizes[STREAM_QUIZ_FIELD] ?: 0
        check(scan.topIsObject && actual > 0) {
            "حزمة وحدة First Aid بلا أسئلة تدريب — أعد التحميل."
        }
        actual
    }
}

/** The Step 1 bank paths of [verifyFirstAidFileCount]. Null when
 * [path] is not a Step 1 bank path. */
private fun verifyStep1BankFileCount(path: String, scan: SectionScan): Int? = when {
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
private fun verifyDeclaredAgainstArray(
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
private fun verifyLinksMapFileCount(scan: SectionScan, emptyMessage: String): Int {
    val actual = (scan.mapArraySums[STREAM_UNITS_FIELD] ?: 0) +
        (scan.mapArraySums[STREAM_SECTIONS_FIELD] ?: 0)
    check(scan.topIsObject && actual > 0) { emptyMessage }
    return actual
}

/** The scan-map key for a nested field inside the top-level
 * [field] array (`topics.questions`, `subjects.count`, …). */
private fun nestedKey(field: String, inner: String): String = "$field.$inner"
