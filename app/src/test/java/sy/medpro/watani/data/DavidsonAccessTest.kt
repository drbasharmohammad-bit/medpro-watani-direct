package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.SectionSwitches.EntryDecision

/**
 * Build 1.2.56 — layer 2 for the Davidson section: the hidden
 * switch state, the owner-only visibility, the flip behaviour
 * (the usual three states for everyone once flipped), the
 * content URLs, the exit-test 60% rule, and the unit JSON
 * contract exactly as the content pipeline produces it.
 */
class DavidsonAccessTest {

    @Test
    fun davidsonDefaultsToHidden() {
        assertEquals(SwitchState.HIDDEN, SectionSwitches.DEFAULTS[SectionKey.DAVIDSON])
        assertEquals("davidson", SectionKey.DAVIDSON.configName)
        assertEquals(SectionKey.DAVIDSON, SectionKey.fromConfigName("davidson"))
        assertEquals(SwitchState.HIDDEN, SwitchState.fromConfigValue("hidden"))
        assertEquals(SwitchState.HIDDEN, SwitchState.fromConfigValue(" HIDDEN "))
    }

    @Test
    fun existingDefaultsUnchanged() {
        val d = SectionSwitches.DEFAULTS
        assertEquals(SwitchState.OPEN, d[SectionKey.BANKS])
        assertEquals(SwitchState.OPEN, d[SectionKey.CASES])
        assertEquals(SwitchState.OPEN, d[SectionKey.FIRSTAID])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.VIDEOS])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.UWORLD])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.LIBRARY])
        assertEquals(SwitchState.OPEN, d[SectionKey.TIPS])
    }

    @Test
    fun genericEntryDecisionFailsClosedOnHidden() {
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, true))
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, false))
    }

    @Test
    fun ownerMatchIsCaseInsensitiveAndTrimmed() {
        assertTrue(DavidsonAccess.isOwner("drbasharmohammad@gmail.com"))
        assertTrue(DavidsonAccess.isOwner("DrBasharMohammad@Gmail.com"))
        assertTrue(DavidsonAccess.isOwner("  drbasharmohammad@gmail.com  "))
        assertFalse(DavidsonAccess.isOwner("student@gmail.com"))
        assertFalse(DavidsonAccess.isOwner(null))
        assertFalse(DavidsonAccess.isOwner(""))
    }

    @Test
    fun hiddenVisibilityIsOwnerOnly() {
        assertTrue(DavidsonAccess.isVisible(SwitchState.HIDDEN, DavidsonAccess.OWNER_EMAIL))
        assertFalse(DavidsonAccess.isVisible(SwitchState.HIDDEN, "student@gmail.com"))
        assertFalse(DavidsonAccess.isVisible(SwitchState.HIDDEN, null))
        // Every other state: the section exists for everyone.
        for (state in listOf(SwitchState.OPEN, SwitchState.ACTIVATED, SwitchState.LOCKED)) {
            assertTrue(DavidsonAccess.isVisible(state, "student@gmail.com"))
            assertTrue(DavidsonAccess.isVisible(state, null))
        }
    }

    @Test
    fun hiddenEntryIsOwnerOnly() {
        assertEquals(
            EntryDecision.ALLOW,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, false, DavidsonAccess.OWNER_EMAIL)
        )
        assertEquals(
            EntryDecision.LOCKED,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, true, "student@gmail.com")
        )
        assertEquals(
            EntryDecision.LOCKED,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, true, null)
        )
    }

    @Test
    fun flippedStatesApplyToEveryoneOwnerIncluded() {
        // OPEN: everyone in, owner too.
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.OPEN, false, null))
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.OPEN, false, DavidsonAccess.OWNER_EMAIL))
        // ACTIVATED: activation decides — the owner is NOT exempt.
        assertEquals(
            EntryDecision.NEEDS_ACTIVATION,
            DavidsonAccess.entryDecision(SwitchState.ACTIVATED, false, DavidsonAccess.OWNER_EMAIL)
        )
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.ACTIVATED, true, DavidsonAccess.OWNER_EMAIL))
        // LOCKED: closed for everyone, owner included.
        assertEquals(EntryDecision.LOCKED, DavidsonAccess.entryDecision(SwitchState.LOCKED, true, DavidsonAccess.OWNER_EMAIL))
    }

    @Test
    fun contentUrlsFollowTheContract() {
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/index_en.json",
            DavidsonAccess.indexUrl("en")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/index_ar.json",
            DavidsonAccess.indexUrl("ar")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/en/units/ch27-u1.json",
            DavidsonAccess.unitUrl("en", "ch27-u1")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/ar/units/ch27-u1.json",
            DavidsonAccess.unitUrl("ar", "ch27-u1")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/booklets/ch27.pdf",
            DavidsonAccess.bookletUrl(27)
        )
    }

    @Test
    fun exitPassRuleIsSixtyPercent() {
        assertTrue(DavidsonAccess.exitPassed(3, 5))
        assertTrue(DavidsonAccess.exitPassed(60, 100))
        assertFalse(DavidsonAccess.exitPassed(59, 100))
        assertFalse(DavidsonAccess.exitPassed(2, 5))
        assertFalse(DavidsonAccess.exitPassed(0, 0))
        assertEquals(60, DavidsonAccess.exitScorePercent(3, 5))
        assertEquals(0, DavidsonAccess.exitScorePercent(0, 0))
    }

    @Test
    fun gradeExitTestCountsOnlyKeyMatches() {
        val questions = listOf(
            DavidsonExitQuestionDto("s1", listOf("a", "b"), 1, "1"),
            DavidsonExitQuestionDto("s2", listOf("a", "b"), 0, "2"),
            DavidsonExitQuestionDto("s3", listOf("a", "b"), null, "3")
        )
        assertEquals(2, DavidsonAccess.gradeExitTest(questions, listOf(1, 0, 0)))
        assertEquals(1, DavidsonAccess.gradeExitTest(questions, listOf(1, null, null)))
        assertEquals(0, DavidsonAccess.gradeExitTest(questions, emptyList()))
    }
}
