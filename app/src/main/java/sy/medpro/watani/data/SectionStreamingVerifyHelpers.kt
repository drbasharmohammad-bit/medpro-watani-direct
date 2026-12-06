package sy.medpro.watani.data

// Per-family count checks for [SectionStreamingVerify], split
// out of SectionStreamingVerify.kt (1.2.75 detekt cure):
// that file already holds 11 functions — detekt's
// TooManyFunctions cap per file — so the branches the
// dispatchers shed live here instead of beside them, as
// internal helpers in the same package. Every check below
// is moved verbatim (same messages, same `check` order,
// same declared-vs-actual rule); only the file changed.

/** The CASES family: the envelope must declare a count,
 * and the `cases` array must match it exactly. */
internal fun verifyCasesFileCount(scan: SectionScan): Int {
    val declared = scan.declaredCount
    val actual = scan.arraySizes[STREAM_CASES_FIELD] ?: 0
    check(scan.topIsObject && declared != null) {
        "خطأ في تطابق عدد الحالات الداخلي (المتوقع $declared والفعلي $actual)"
    }
    check(actual == declared) {
        "خطأ في تطابق عدد الحالات الداخلي (المتوقع $declared والفعلي $actual)"
    }
    return actual
}

/** The GUIDE family: an object with a non-empty `groups`
 * array; the count is the group count. */
internal fun verifyGuideFileCount(scan: SectionScan): Int {
    if (!scan.topIsObject) error("ملف الدليل غير صالح — أعد التحميل.")
    val actual = scan.arraySizes[STREAM_GROUPS_FIELD] ?: 0
    check(actual > 0) { "ملف الدليل بلا مجموعات — أعد التحميل." }
    return actual
}

/** The ECG family: an object with patterns and/or strips;
 * the count is the strip count when there is one, else the
 * pattern count. */
internal fun verifyEcgFileCount(scan: SectionScan): Int {
    if (!scan.topIsObject) error("ملف كورس تخطيط القلب غير صالح — أعد التحميل.")
    val patternCount = scan.arraySizes[STREAM_PATTERNS_FIELD] ?: 0
    val stripCount = scan.arraySizes[STREAM_STRIPS_FIELD] ?: 0
    check(patternCount > 0 || stripCount > 0) {
        "ملف كورس تخطيط القلب بلا أنماط أو شرائط — أعد التحميل."
    }
    return if (stripCount > 0) stripCount else patternCount
}

/** The bare top-level-array families (dawra sessions): the
 * file must be a non-empty array; the count is its length. */
internal fun verifyTopArrayFileCount(scan: SectionScan, emptyMessage: String): Int {
    check(scan.topIsArray && scan.topArrayCount > 0) { emptyMessage }
    return scan.topArrayCount
}

/** The YEARS family: the honest count is the questions
 * summed inside the `years` groups, matched against the
 * declared count when one is declared. */
internal fun verifyYearsFileCount(scan: SectionScan): Int {
    val declared = scan.declaredCount ?: 0
    val actual = scan.nestedArraySums[nestedKey(STREAM_YEARS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
    check(actual > 0) {
        "خطأ في تطابق عدد أسئلة السنوات الداخلي (المتوقع $declared والفعلي $actual)"
    }
    check(declared <= 0 || actual == declared) {
        "خطأ في تطابق عدد أسئلة السنوات الداخلي (المتوقع $declared والفعلي $actual)"
    }
    return actual
}

/** The SUBJECT family: the honest count is the questions
 * summed inside the `topics` groups (or the `sessions`
 * groups when there are no topics), matched against the
 * declared count when one is declared. */
internal fun verifySubjectFileCount(scan: SectionScan): Int {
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
    return actual
}

/** The named First Aid paths (1.2.75 detekt cure — one half
 * of `verifyFirstAidFileCount`, split by path group): the
 * Step 1/2 index, the integration links, the Step 2 banks,
 * and the Step 2 bank links. Null when [path] is none of
 * these; the caller then tries the Step 1 bank / unit paths. */
internal fun verifyFirstAidNamedFileCount(path: String, scan: SectionScan): Int? = when {
    path.endsWith("index_step1.json") || path.endsWith("index_step2.json") ->
        verifyDeclaredAgainstArray(
            scan, STREAM_UNITS_FIELD,
            "خطأ في تطابق عدد وحدات فهرس First Aid الداخلي", true
        )
    path == "firstaid/integration.json" -> verifyDeclaredAgainstArray(
        scan, STREAM_LINKS_FIELD,
        "خطأ في تطابق عدد روابط تكامل First Aid الداخلي", true
    )
    path == "firstaid/banks_step2.json" -> verifyFirstAidBanksStep2FileCount(scan)
    path == "firstaid/step2bank_links.json" -> verifyLinksMapFileCount(
        scan, "ملف روابط أسئلة Step 2 بلا روابط — أعد التحميل."
    )
    else -> null
}

/** The `firstaid/banks_step2.json` path: the honest count
 * is the questions summed inside the `tests` groups,
 * matched against the declared count when one is declared. */
internal fun verifyFirstAidBanksStep2FileCount(scan: SectionScan): Int {
    val declared = scan.declaredCount ?: 0
    val actual = scan.nestedArraySums[nestedKey(STREAM_TESTS_FIELD, STREAM_QUESTIONS_FIELD)] ?: 0
    check(scan.topIsObject && actual > 0) {
        "خطأ في تطابق عدد أسئلة بنوك First Aid الداخلي (المتوقع $declared والفعلي $actual)"
    }
    check(declared <= 0 || actual == declared) {
        "خطأ في تطابق عدد أسئلة بنوك First Aid الداخلي (المتوقع $declared والفعلي $actual)"
    }
    return actual
}

/** The remaining First Aid paths (1.2.75 detekt cure — the
 * other half of `verifyFirstAidFileCount`, split by path
 * group): a Step 1 bank path, else a unit pack whose
 * `quiz` array is the honest count. */
internal fun verifyFirstAidUnitFileCount(path: String, scan: SectionScan): Int {
    return verifyStep1BankFileCount(path, scan) ?: run {
        val actual = scan.arraySizes[STREAM_QUIZ_FIELD] ?: 0
        check(scan.topIsObject && actual > 0) {
            "حزمة وحدة First Aid بلا أسئلة تدريب — أعد التحميل."
        }
        actual
    }
}
