package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Layer 2 — the free-national-month window (build 1.2.79, pure
 * logic): the national bank's 27 subjects open to every
 * signed-in student while the window is active, and only them.
 * The path table mirrors the worker gateway's own test table
 * (watani-api/free_national.test.mjs), so the app and the
 * gateway cannot drift apart silently.
 */
class FreeNationalWindowTest {

    private companion object {
        /** Fixed reference "now" so window tests never depend on the clock. */
        const val REFERENCE_NOW_MS = 1_800_000_000_000L
        const val ONE_HOUR_MS = 3_600_000L
    }

    private val nowMs = REFERENCE_NOW_MS

    @Test
    fun windowIsActiveOnlyWhileTheEndIsSetAndInTheFuture() {
        assertTrue(FreeNationalWindow.isActive(nowMs + 1L, nowMs))
        assertTrue(FreeNationalWindow.isActive(nowMs + ONE_HOUR_MS, nowMs))
        assertFalse("unset window", FreeNationalWindow.isActive(0L, nowMs))
        assertFalse("ended window", FreeNationalWindow.isActive(nowMs - 1L, nowMs))
        assertFalse("the end instant itself is closed", FreeNationalWindow.isActive(nowMs, nowMs))
    }

    @Test
    fun nationalSetIsExactlyTheTwentySevenManifestSubjects() {
        assertEquals(27, FreeNationalWindow.NATIONAL_SUBJECTS.size)
        assertTrue("الأذنية" in FreeNationalWindow.NATIONAL_SUBJECTS)
        assertTrue("الأطفال 1" in FreeNationalWindow.NATIONAL_SUBJECTS)
        assertTrue("جراحة القلب" in FreeNationalWindow.NATIONAL_SUBJECTS)
    }

    @Test
    fun nationalBankPathsAreNationalInBothLanguages() {
        for (subject in FreeNationalWindow.NATIONAL_SUBJECTS) {
            assertTrue("questions/$subject", FreeNationalWindow.isNationalBankPath("questions/$subject.json"))
            assertTrue("questions_en/$subject", FreeNationalWindow.isNationalBankPath("questions_en/$subject.json"))
            assertTrue("explanations/$subject", FreeNationalWindow.isNationalBankPath("explanations/$subject.json"))
        }
        assertTrue("layer index", FreeNationalWindow.isNationalBankPath("explanations/index.json"))
        assertTrue("dawra session", FreeNationalWindow.isNationalBankPath("dawrat_sessions/شباط 2019.json"))
        assertTrue("dawra index", FreeNationalWindow.isNationalBankPath("dawrat_sessions.json"))
    }

    @Test
    fun everythingElseIsNotNational() {
        val notNational = listOf(
            // University banks (same subject names, different head).
            "dawrat_jami3at/damascus/الجراحة العامة.json",
            "dawrat_jami3at/damascus_years/القلبية.json",
            // University-only names, even under the national head.
            "questions/باطنة قلبية.json",
            "questions/جراحة القلب والصدر.json",
            // Whole families that stay locked in full.
            "uworld/2025.json",
            "library.json",
            "books/كتاب القلب.pdf",
            "dawrat/القلبية.json",
            "cases.json",
            // Shape violations: too deep, too shallow, wrong extension.
            "questions/القلبية/extra.json",
            "questions/القلبية.pdf",
            "explanations/القلبية.pdf"
        )
        for (path in notNational) {
            assertFalse("expected not national: $path", FreeNationalWindow.isNationalBankPath(path))
        }
    }
}
