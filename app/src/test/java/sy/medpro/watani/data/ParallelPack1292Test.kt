package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 1.2.92 — «الأسئلة الداعمة» pack wiring: the envelope parses and
 * filters honestly, the section verifier rejects a count mismatch
 * (no silently short pool), and the pack path is gateway-restricted
 * yet inside the free-national window for signed-in students —
 * the same status as the national bank it parallels, nothing
 * locked opened and nothing open locked.
 */
class ParallelPack1292Test {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private fun packJson(count: Int, questions: String): String =
        """{"version":1,"count":$count,"questions":[$questions]}"""

    private val good =
        """{"id":"PAR-القلبية-1-1","subject":"القلبية","topic":"قصور القلب",""" +
            """"stem":"سؤال","options":["أ","ب","ج","د","هـ"],"correct":2,"explanation":"شرح"}"""

    @Test
    fun envelopeParsesAndUsableFiltersDefectiveQuestions() {
        val defective =
            """{"id":"PAR-X","subject":"القلبية","topic":"t","stem":"س",""" +
                """"options":["أ"],"correct":0,"explanation":"شرح"}"""
        val env = moshi.adapter(ParallelEnvelope::class.java)
            .fromJson(packJson(2, "$good,$defective"))
        assertEquals(2, env?.count)
        assertEquals(1, env?.usableQuestions()?.size)
        assertEquals(2, env?.usableQuestions()?.first()?.correct)
    }

    @Test
    fun verifierAcceptsExactCountAndRejectsMismatch() {
        assertEquals(
            1,
            SectionVerification.verifySectionCount(
                ParallelEnvelope.PACK_PATH, packJson(1, good), moshi
            )
        )
        try {
            SectionVerification.verifySectionCount(
                ParallelEnvelope.PACK_PATH, packJson(5560, good), moshi
            )
            fail("a short pack must be rejected whole")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("الأسئلة الداعمة"))
        }
    }

    @Test
    fun packIsGatewayRestrictedInsideTheNationalWindow() {
        assertTrue(WorkerContentGate.isRestrictedPath("parallel_questions.json"))
        assertTrue(FreeNationalWindow.isNationalBankPath("parallel_questions.json"))
        assertFalse(FreeNationalWindow.isNationalBankPath("parallel_questions2.json"))
        assertEquals(
            SectionFamily.PARALLEL_QUESTIONS,
            SectionVerification.familyOf("parallel_questions.json")
        )
        assertEquals(5560, ParallelEnvelope.EXPECTED_COUNT)
    }
}
