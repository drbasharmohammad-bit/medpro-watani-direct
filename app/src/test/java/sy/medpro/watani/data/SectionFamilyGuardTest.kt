@file:Suppress("LongMethod") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sy.medpro.watani.integration.IntegrationTestSupport

/**
 * Guard against the «عائلة بلا فرع تحقق» defect class (cache audit
 * 23 Nov 2026, build 1.2.45): [SectionVerification.verifySectionCount]
 * used to send every envelope shape WITHOUT its own branch into the
 * subject check, which counted 0 and made the file UN-downloadable —
 * three documented times (1.2.1 auscultation / OSCE / German cases;
 * 1.2.44 the Damascus years files, the doctor's device report).
 *
 * The fix is structural: [SectionVerification.familyOf] classifies
 * every downloadable path into a [SectionFamily], the verifier
 * dispatches on it with an exhaustive `when` (a new family without
 * a branch is a COMPILE error), the subject family is defined
 * POSITIVELY (the bank prefixes whose files really are subject
 * envelopes), and anything else is UNKNOWN — rejected with the
 * distinct «عائلة ملف غير معروفة» message instead of a silent 0.
 *
 * This suite pins the classification of every family the LIVE
 * manifest carries today, proves a minimal honest payload of each
 * family passes its own branch, and proves an unknown shape fails
 * loudly with the distinct message. Adding a new downloadable
 * family without a branch now breaks THIS test (and, for a new
 * enum entry, the build itself).
 */
class SectionFamilyGuardTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    // ---------- classification: every live family has a branch ----------

    @Test
    fun everyLiveManifestFamilyClassifiesToItsOwnBranch() {
        val expected = mapOf(
            // Root self-loading packs (exact file names).
            "cases.json" to SectionFamily.CASES,
            "cases_de.json" to SectionFamily.CASES,
            "guide.json" to SectionFamily.GUIDE,
            "ddx.json" to SectionFamily.DDX,
            "auscultation.json" to SectionFamily.AUSCULTATION,
            "osce.json" to SectionFamily.OSCE,
            "ecg.json" to SectionFamily.ECG,
            "ecg_ptbxl.json" to SectionFamily.ECG_PTBXL,
            "parallel_questions.json" to SectionFamily.PARALLEL_QUESTIONS,
            "osce_procedures.json" to SectionFamily.OSCE_PROCEDURES,
            "dosing_drills.json" to SectionFamily.DOSING_DRILLS,
            "concepts.json" to SectionFamily.CONCEPTS,
            "reverse.json" to SectionFamily.REVERSE,
            // First Aid family (prefix + per-file shapes).
            "firstaid/index_step1.json" to SectionFamily.FIRST_AID,
            "firstaid/index_step2.json" to SectionFamily.FIRST_AID,
            "firstaid/integration.json" to SectionFamily.FIRST_AID,
            "firstaid/banks_step2.json" to SectionFamily.FIRST_AID,
            "firstaid/units1/FA1-U1.json" to SectionFamily.FIRST_AID,
            "firstaid/units2/FA2-U1.json" to SectionFamily.FIRST_AID,
            // First Aid Step 1 practice bank — all fifteen paths
            // (index + thirteen subjects + links) plus the Step 2
            // links file (build 1.2.64: in 1.2.63 these classified
            // FIRST_AID but had no count branch and never
            // downloaded).
            "firstaid/step1bank/index.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/ANAT.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/BEHAV.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/BIOCH.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/BIOSTAT.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/EMBRYO.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/GENE.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/HISTO.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/IMMUNE.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/MICRO.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/PATHO.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/PATHOPHYS.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/PHARM.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/PHYSIO.json" to SectionFamily.FIRST_AID,
            "firstaid/step1bank/links.json" to SectionFamily.FIRST_AID,
            "firstaid/step2bank_links.json" to SectionFamily.FIRST_AID,
            // UWorld enrichment family (build 1.2.64: in 1.2.63
            // these classified UNKNOWN and were rejected loudly,
            // so no statistics or figures ever downloaded).
            "uwenrich/قلبية.json" to SectionFamily.UWORLD_ENRICH,
            "uwenrich/الأطفال.json" to SectionFamily.UWORLD_ENRICH,
            // UWorld English sidecar family (build 1.2.65: without
            // its own family these would classify UNKNOWN and the
            // English layer could never download).
            "uworlden/قلبية.json" to SectionFamily.UWORLD_ENGLISH,
            "uworlden/النسائية والتوليد.json" to SectionFamily.UWORLD_ENGLISH,
            // Standalone dawra files.
            "dawrat_sessions/آذار 2023.json" to SectionFamily.DAWRA_SESSIONS,
            // «حسب السنوات» twins (the 1.2.44 device defect).
            "dawrat_jami3at/damascus_years/أذنية.json" to SectionFamily.YEARS,
            "dawrat_jami3at/lattakia_years/قلبية.json" to SectionFamily.YEARS,
            // Subject envelopes — the ONLY deliberate fall-through.
            "questions/قلبية.json" to SectionFamily.SUBJECT,
            "questions_en/Cardiology.json" to SectionFamily.SUBJECT,
            "uworld/قلبية.json" to SectionFamily.SUBJECT,
            "dawrat_jami3at/damascus/أذنية.json" to SectionFamily.SUBJECT,
            "dawrat_jami3at/hama/قلبية.json" to SectionFamily.SUBJECT,
            // The explanation layer (1.2.67, Damascus readiness):
            // registered before it ever rides a section manifest,
            // so its files verify instead of dying as UNKNOWN.
            "explanations/index.json" to SectionFamily.EXPLANATIONS,
            "explanations/أذنية.json" to SectionFamily.EXPLANATIONS
        )
        for ((path, family) in expected) {
            assertEquals("path=$path", family, SectionVerification.familyOf(path))
        }
    }

    @Test
    fun unknownShapeIsClassifiedUnknownNotSubject() {
        assertEquals(
            SectionFamily.UNKNOWN,
            SectionVerification.familyOf("brand_new_pack.json")
        )
        assertEquals(
            SectionFamily.UNKNOWN,
            SectionVerification.familyOf("newfamily/thing.json")
        )
    }

    // ---------- the distinct loud failure for unknown families ----------

    @Test
    fun unknownFamilyFailsWithTheDistinctMessage() {
        try {
            SectionVerification.verifySectionCount(
                "brand_new_pack.json",
                """{"version":"1","count":1,"topics":[]}""",
                moshi
            )
            fail("an envelope family without a branch must never verify")
        } catch (e: IllegalStateException) {
            assertTrue(
                "the failure must be the distinct unknown-family message, was: ${e.message}",
                e.message!!.contains("عائلة ملف غير معروفة")
            )
        }
    }

    // ---------- a minimal honest payload passes each family's own branch ----------

    @Test
    fun minimalPayloadOfEachFamilyVerifiesWithItsRealCount() {
        val q = """{"id":"1","text":"t","options":["a","b"],"correct":0}"""
        val cases = listOf(
            Triple("cases.json", """{"version":"1","count":1,"cases":[{"id":"c1"}]}""", 1),
            Triple("cases_de.json", """{"version":"1","count":1,"cases":[{"id":"c1"}]}""", 1),
            Triple("guide.json", """{"version":"1","groups":[{"title":"g","items":["a"]}]}""", 1),
            Triple("ddx.json", """{"version":"1","count":1,"cases":[{"id":"d1"}]}""", 1),
            Triple("auscultation.json", """{"count":1,"clips":[{"id":"a1"}]}""", 1),
            Triple("osce.json", """{"version":"1","count":1,"stations":[{"id":"s1"}]}""", 1),
            Triple("ecg.json", """{"patterns":[{"id":"p1"}],"strips":[]}""", 1),
            Triple(
                "ecg_ptbxl.json",
                """{"version":1,"count":1,"diagnoses":[{"code":"NORM"}],
                    "strips":[{"id":"ptbxl-00001","code":"NORM"}]}""",
                1
            ),
            Triple(
                "parallel_questions.json",
                """{"version":1,"count":1,"questions":[{"id":"PAR-1","subject":"القلبية",
                    "topic":"قصور القلب","stem":"سؤال","options":["أ","ب"],"correct":0,
                    "explanation":"شرح"}]}""",
                1
            ),
            Triple("osce_procedures.json", """[{"id":"pr1"}]""", 1),
            Triple("dosing_drills.json", """[{"id":"dr1"}]""", 1),
            Triple("concepts.json", """{"units":[{"id":"u1"}]}""", 1),
            Triple("reverse.json", """{"version":"1","count":1,"rounds":[{"id":"r1"}]}""", 1),
            Triple(
                "firstaid/index_step1.json",
                """{"version":"1","count":1,"units":[{"id":"u1"}]}""",
                1
            ),
            Triple(
                "firstaid/integration.json",
                """{"version":"1","count":1,"links":[{}]}""",
                1
            ),
            Triple(
                "firstaid/banks_step2.json",
                """{"version":"1","count":2,"tests":[{"questions":[{},{}]}]}""",
                2
            ),
            Triple(
                "firstaid/units1/FA1-U1.json",
                """{"unit":{"id":"FA1-U1"},"quiz":[{}]}""",
                1
            ),
            Triple("dawrat_sessions/آذار 2023.json", """[{"id":"q1"}]""", 1),
            Triple(
                IntegrationTestSupport.UNI_YEARS_PATH,
                IntegrationTestSupport.universityYearsJson(),
                5
            ),
            Triple(
                "questions/a.json",
                """{"version":"1","count":1,"topics":[{"id":"t","name":"x","questions":[$q]}],"sessions":[]}""",
                1
            )
        )
        for ((path, json, count) in cases + newBranchPayloadCases()) {
            assertEquals(
                "path=$path",
                count,
                SectionVerification.verifySectionCount(path, json, moshi)
            )
        }
    }

    /** Minimal honest payloads for the branches 1.2.64 added
     * (kept out of the suite above so that method stays within
     * the detekt LongMethod limit). */
    private fun newBranchPayloadCases(): List<Triple<String, String, Int>> = listOf(
        Triple(
            "uwenrich/قلبية.json",
            """{"version":"1","subject":"قلبية","count":2,"records":{"UW-1":{},"UW-2":{}}}""",
            2
        ),
        Triple(
            "uworlden/قلبية.json",
            """{"version":"1","subject":"قلبية","count":2,"records":{"UW-1":{},"UW-2":{}}}""",
            2
        ),
        Triple(
            "firstaid/step1bank/index.json",
            """{"version":"1","total":3,"subjects":[{"code":"ANAT","count":1},{"code":"PHARM","count":2}]}""",
            3
        ),
        Triple(
            "firstaid/step1bank/ANAT.json",
            """{"version":"1","code":"ANAT","count":2,"questions":[{},{}]}""",
            2
        ),
        Triple(
            "firstaid/step1bank/links.json",
            """{"version":"1","units":{"u1":["a","b"]},"sections":{"s1":["c"]}}""",
            3
        ),
        Triple(
            "firstaid/step2bank_links.json",
            """{"version":"1","units":{"u1":[{"id":"q1"}]},"sections":{"s1":[{"id":"q2"},{"id":"q3"}]}}""",
            3
        ),
        // Explanation layer (1.2.67): a shard is a record array
        // (count = its size); the index sums its files' counts.
        Triple(
            "explanations/أذنية.json",
            """[{"qid":322594,"explanation":{"summary":"s","why_correct":"w",""" +
                """"why_wrong":{"A":"x"}}},{"qid":322663,"explanation":{"summary":"s2",""" +
                """"why_correct":"w2","why_wrong":{"B":"y"}}}]""",
            2
        ),
        Triple(
            "explanations/index.json",
            """{"version":"1","files":{"أذنية.json":{"count":2},"قلبية.json":{"count":3}},""" +
                """"qid_index":{"322594":"أذنية.json"}}""",
            5
        )
    )

    // ---------- the 1.2.63 new paths, each through its own branch (1.2.64) ----------

    @Test
    fun everyStep1BankSubjectPathVerifiesThroughItsOwnBranch() {
        // The thirteen subject files of the fifteen step1bank
        // paths (index + links are covered by the minimal-payload
        // suite above): each must parse as a Step 1 bank subject
        // and return its real question count — in 1.2.63 every one
        // of them fell into the unit check, counted 0 and failed.
        val codes = listOf(
            "ANAT", "BEHAV", "BIOCH", "BIOSTAT", "EMBRYO", "GENE",
            "HISTO", "IMMUNE", "MICRO", "PATHO", "PATHOPHYS",
            "PHARM", "PHYSIO"
        )
        for (code in codes) {
            assertEquals(
                "code=$code",
                1,
                SectionVerification.verifySectionCount(
                    "firstaid/step1bank/$code.json",
                    """{"version":"1","code":"$code","count":1,"questions":[{}]}""",
                    moshi
                )
            )
        }
    }

    @Test
    fun newBranchesRejectLyingOrEmptyPayloads() {
        val bad = listOf(
            // Enrichment: declared 5 records, the file holds 1.
            "uwenrich/قلبية.json" to
                """{"version":"1","count":5,"records":{"UW-1":{}}}""",
            // English sidecar: declared 5 records, the file holds 1.
            "uworlden/قلبية.json" to
                """{"version":"1","count":5,"records":{"UW-1":{}}}""",
            // English sidecar: structurally valid but empty.
            "uworlden/قلبية.json" to
                """{"version":"1","count":0,"records":{}}""",
            // Bank index: total 9, the subjects sum to 1.
            "firstaid/step1bank/index.json" to
                """{"version":"1","total":9,"subjects":[{"code":"ANAT","count":1}]}""",
            // Bank subject: declared 4 questions, the file holds 1.
            "firstaid/step1bank/ANAT.json" to
                """{"version":"1","code":"ANAT","count":4,"questions":[{}]}""",
            // Links files: structurally valid but reference nothing.
            "firstaid/step1bank/links.json" to
                """{"version":"1","units":{},"sections":{}}""",
            "firstaid/step2bank_links.json" to
                """{"version":"1","units":{},"sections":{}}"""
        )
        for ((path, json) in bad) {
            try {
                SectionVerification.verifySectionCount(path, json, moshi)
                fail("path=$path must fail verification")
            } catch (_: IllegalStateException) {
            }
        }
    }

    // ---------- F4 gate core: a pair verifies BOTH files before either installs ----------

    @Test
    fun pairGateVerifiesBothFilesAndRejectsACorruptTwin() {
        // The subject half verifies on its own…
        assertEquals(
            2,
            SectionVerification.verifySectionCount(
                IntegrationTestSupport.UNI_SUBJECT_PATH,
                IntegrationTestSupport.universitySubjectJson(),
                moshi
            )
        )
        // …the years twin verifies on its own…
        assertEquals(
            5,
            SectionVerification.verifySectionCount(
                IntegrationTestSupport.UNI_YEARS_PATH,
                IntegrationTestSupport.universityYearsJson(),
                moshi
            )
        )
        // …and a twin whose declared count lies (7 vs the real 5)
        // fails verification — so downloadSectionPair aborts BEFORE
        // installing either file and the working pair stays intact.
        val lyingTwin = IntegrationTestSupport.universityYearsJson()
            .replace("\"count\":5", "\"count\":7")
        try {
            SectionVerification.verifySectionCount(
                IntegrationTestSupport.UNI_YEARS_PATH,
                lyingTwin,
                moshi
            )
            fail("a twin with a lying declared count must fail the pair gate")
        } catch (_: IllegalStateException) {
        }
    }
}
