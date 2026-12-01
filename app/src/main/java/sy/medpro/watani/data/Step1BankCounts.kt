package sy.medpro.watani.data

import com.squareup.moshi.Moshi

/**
 * Count checks for the First Aid Step 1 practice-bank files and
 * the Step 2 unit-links file (build 1.2.64), dispatched from
 * [SectionBankCounts.verifyFirstAidCount]. Split out of
 * SectionBankCounts for the same reason SectionCountChecks and
 * SectionBankCounts are separate files: one helper per shape,
 * each honestly parsing its own DTO. Same contract as the other
 * count checks: real parse, real count, no coercion; failures are
 * raised with check() — IllegalStateException carrying the
 * user-facing message.
 *
 * The 1.2.63 defect these branches fix: the step1bank files and
 * step2bank_links.json had no branch at all, fell into the First
 * Aid UNIT check, counted 0 (no unit quiz) and failed their
 * download — so the bank index stayed null on device and the
 * «بنك الأسئلة الأصلي» entry card never appeared.
 */
object Step1BankCounts {

    /** `firstaid/step1bank/index.json`: the declared total must
     * equal the sum of the per-subject declared counts, and the
     * returned count is that real sum. */
    fun verifyIndexCount(jsonString: String, moshi: Moshi): Int {
        val idx = moshi.adapter(Step1BankIndexDto::class.java).fromJson(jsonString)
        val declaredCount = idx?.total ?: 0
        val actualCount = idx?.subjects?.sumOf { it.count ?: 0 } ?: 0
        check(idx != null && actualCount > 0) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        check(declaredCount <= 0 || actualCount == declaredCount) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        return actualCount
    }

    /** `firstaid/step1bank/<CODE>.json`: the real question-list
     * size against the file's own declared count. */
    fun verifySubjectCount(jsonString: String, moshi: Moshi): Int {
        val subj = moshi.adapter(Step1BankSubjectDto::class.java).fromJson(jsonString)
        val declaredCount = subj?.count ?: 0
        val actualCount = subj?.questions?.size ?: 0
        check(subj != null && actualCount > 0) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        check(declaredCount <= 0 || actualCount == declaredCount) {
            "خطأ في تطابق عدد أسئلة بنك الأسئلة الأصلي الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        return actualCount
    }

    /** `firstaid/step1bank/links.json`: the links DTO carries no
     * declared count — the honest count is the total number of
     * question references across the unit and section maps, and
     * an empty links file is a failed download. */
    fun verifyLinksCount(jsonString: String, moshi: Moshi): Int {
        val links = moshi.adapter(Step1BankLinksDto::class.java).fromJson(jsonString)
        val actualCount = (links?.units?.values?.sumOf { it.size } ?: 0) +
            (links?.sections?.values?.sumOf { it.size } ?: 0)
        check(links != null && actualCount > 0) {
            "ملف روابط بنك الأسئلة الأصلي بلا روابط — أعد التحميل."
        }
        return actualCount
    }

    /** `firstaid/step2bank_links.json`: same honest shape as the
     * Step 1 links file, over the Step 2 links DTO whose values
     * are question references. */
    fun verifyStep2LinksCount(jsonString: String, moshi: Moshi): Int {
        val links = moshi.adapter(Step2BankLinksDto::class.java).fromJson(jsonString)
        val actualCount = (links?.units?.values?.sumOf { it.size } ?: 0) +
            (links?.sections?.values?.sumOf { it.size } ?: 0)
        check(links != null && actualCount > 0) {
            "ملف روابط أسئلة Step 2 بلا روابط — أعد التحميل."
        }
        return actualCount
    }
}
